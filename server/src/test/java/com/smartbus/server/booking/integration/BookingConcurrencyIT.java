package com.smartbus.server.booking.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartbus.common.domain.Role;
import com.smartbus.server.booking.api.dto.BookingRequest;
import com.smartbus.server.booking.infrastructure.BookingRepository;
import com.smartbus.server.fleet.domain.Bus;
import com.smartbus.server.fleet.domain.BusStop;
import com.smartbus.server.fleet.domain.Route;
import com.smartbus.server.fleet.domain.RouteStop;
import com.smartbus.server.fleet.domain.Schedule;
import com.smartbus.server.fleet.infrastructure.BusRepository;
import com.smartbus.server.fleet.infrastructure.BusStopRepository;
import com.smartbus.server.fleet.infrastructure.RouteRepository;
import com.smartbus.server.fleet.infrastructure.RouteStopRepository;
import com.smartbus.server.fleet.infrastructure.ScheduleRepository;
import com.smartbus.server.identity.domain.AppUser;
import com.smartbus.server.identity.domain.BusOperator;
import com.smartbus.server.identity.domain.Driver;
import com.smartbus.server.identity.infrastructure.AppUserRepository;
import com.smartbus.server.identity.infrastructure.BusOperatorRepository;
import com.smartbus.server.identity.infrastructure.DriverRepository;
import com.smartbus.server.trips.domain.SeatInventory;
import com.smartbus.server.trips.domain.Trip;
import com.smartbus.server.trips.infrastructure.SeatInventoryRepository;
import com.smartbus.server.trips.infrastructure.TripRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@Testcontainers
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK)
@AutoConfigureMockMvc
@ActiveProfiles("it")
class BookingConcurrencyIT {

    private static final String PASSENGER_PASSWORD = "PassengerPass123!";
    private static final String DRIVER_PASSWORD = "DriverPass123!";

    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>(
            DockerImageName.parse("postgis/postgis:16-3.4").asCompatibleSubstituteFor("postgres"))
            .withDatabaseName("smartbus_booking_it")
            .withUsername("smartbus")
            .withPassword("smartbus");

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("security.jwt.secret", () -> "integration-test-secret-with-more-than-thirty-two-bytes");
        registry.add("tracking.stale-check-ms", () -> "3600000");
        registry.add("tracking.demo-interval-ms", () -> "3600000");
        registry.add("booking.lock-sweep-ms", () -> "3600000");
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private AppUserRepository appUserRepository;

    @Autowired
    private BusOperatorRepository busOperatorRepository;

    @Autowired
    private BusRepository busRepository;

    @Autowired
    private BusStopRepository busStopRepository;

    @Autowired
    private RouteRepository routeRepository;

    @Autowired
    private RouteStopRepository routeStopRepository;

    @Autowired
    private ScheduleRepository scheduleRepository;

    @Autowired
    private TripRepository tripRepository;

    @Autowired
    private SeatInventoryRepository seatInventoryRepository;

    @Autowired
    private BookingRepository bookingRepository;

    @Autowired
    private DriverRepository driverRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Test
    void onlyOneConcurrentBookingWinsTheSameSeat() throws Exception {
        Fixture fixture = createFixture();
        String token = token(fixture.passengerEmail(), PASSENGER_PASSWORD);
        BookingRequest body = new BookingRequest(
                fixture.tripId(), fixture.originStopId(), fixture.destinationStopId(), 1, List.of("1"));
        String payload = objectMapper.writeValueAsString(body);

        CyclicBarrier barrier = new CyclicBarrier(2);
        Callable<MvcResult> attempt = () -> {
            barrier.await(10, TimeUnit.SECONDS);
            return mockMvc.perform(post("/api/v1/passenger/bookings")
                            .header("Authorization", "Bearer " + token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(payload))
                    .andReturn();
        };

        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<MvcResult> first = pool.submit(attempt);
            Future<MvcResult> second = pool.submit(attempt);
            MvcResult one = first.get(30, TimeUnit.SECONDS);
            MvcResult two = second.get(30, TimeUnit.SECONDS);

            List<Integer> statuses = List.of(one.getResponse().getStatus(), two.getResponse().getStatus());
            assertThat(statuses).containsExactlyInAnyOrder(201, 400);

            MvcResult loser = one.getResponse().getStatus() == 400 ? one : two;
            assertThat(loser.getResponse().getContentAsString()).contains("unavailable");
        } finally {
            pool.shutdownNow();
        }

        assertThat(bookingRepository.findAllByUserIdOrderByCreatedAtDesc(fixture.passengerId())).hasSize(1);
        SeatInventory seat = seatInventoryRepository.findAllByTripIdOrderBySeatNumber(fixture.tripId())
                .stream()
                .filter(candidate -> candidate.getSeatNumber().equals("1"))
                .findFirst()
                .orElseThrow();
        assertThat(seat.getStatus()).isEqualTo("BLOCKED");
    }

    @Test
    void confirmedBookingIssuesQrTicketThatDriverVerifiesOnce() throws Exception {
        Fixture fixture = createFixture();
        String passengerToken = token(fixture.passengerEmail(), PASSENGER_PASSWORD);

        JsonNode booking = data(mockMvc.perform(post("/api/v1/passenger/bookings")
                        .header("Authorization", "Bearer " + passengerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new BookingRequest(
                                fixture.tripId(), fixture.originStopId(), fixture.destinationStopId(),
                                1, List.of("1")))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("PENDING_PAYMENT")));

        String bookingId = booking.get("bookingId").asText();
        JsonNode confirmed = data(mockMvc.perform(
                        post("/api/v1/passenger/bookings/{id}/confirm", bookingId)
                                .header("Authorization", "Bearer " + passengerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.data.tickets.length()").value(1)));
        String qrCode = confirmed.get("tickets").get(0).get("qrCode").asText();
        assertThat(qrCode).contains(".");

        String driverToken = token(fixture.driverEmail(), DRIVER_PASSWORD);
        JsonNode verified = data(mockMvc.perform(post("/api/v1/driver/tickets/verify")
                        .header("Authorization", "Bearer " + driverToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "qrCode", qrCode,
                                "tripId", fixture.tripId().toString(),
                                "deviceId", "driver-phone"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.result").value("ACCEPTED")));
        assertThat(verified.get("ticketId").asText()).isEqualTo(confirmed.get("tickets").get(0).get("ticketId").asText());

        mockMvc.perform(post("/api/v1/driver/tickets/verify")
                        .header("Authorization", "Bearer " + driverToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "qrCode", qrCode,
                                "tripId", fixture.tripId().toString()))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.result").value("REJECTED"))
                .andExpect(jsonPath("$.data.message").value("Ticket has already been used"));

        mockMvc.perform(get("/api/v1/driver/tickets/public-key")
                        .header("Authorization", "Bearer " + driverToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.algorithm").value("Ed25519"))
                .andExpect(jsonPath("$.data.publicKey").isNotEmpty());
    }

    private Fixture createFixture() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        Instant now = Instant.now();

        AppUser operatorUser = createUser("booking-operator-" + suffix + "@example.com",
                "Booking Operator", Role.OPERATOR, "OperatorPass123!");
        BusOperator operator = new BusOperator();
        operator.setUserId(operatorUser.getId());
        operator.setCompanyName("Booking Transit " + suffix);
        operator.setRegistrationNumber("BREG-" + suffix);
        operator.setStatus("VERIFIED");
        operator.setVerifiedAt(now);
        operator.setCreatedAt(now);
        operator.setUpdatedAt(now);
        operator = busOperatorRepository.saveAndFlush(operator);

        Bus bus = new Bus();
        bus.setOperatorId(operator.getId());
        bus.setRegistrationNumber("BBUS-" + suffix);
        bus.setModel("Reserved Coach");
        bus.setBusType("AC_SEATER");
        bus.setCapacity(20);
        bus.setHasReservedSeats(true);
        bus.setActive(true);
        bus.setCreatedAt(now);
        bus.setUpdatedAt(now);
        bus = busRepository.saveAndFlush(bus);

        BusStop origin = createStop(operator.getId(), "BA-" + suffix, "Booking Alpha",
                "28.6000000", "77.2000000", now);
        BusStop destination = createStop(operator.getId(), "BB-" + suffix, "Booking Gamma",
                "28.6400000", "77.2400000", now);

        Route route = new Route();
        route.setOperatorId(operator.getId());
        route.setCode("BR-" + suffix);
        route.setName("Booking Alpha to Gamma");
        route.setOriginStopId(origin.getId());
        route.setDestinationStopId(destination.getId());
        route.setDistanceKm(new BigDecimal("10.000"));
        route.setActive(true);
        route.setCreatedAt(now);
        route.setUpdatedAt(now);
        route = routeRepository.saveAndFlush(route);

        createRouteStop(route.getId(), origin.getId(), 1, "0.000");
        createRouteStop(route.getId(), destination.getId(), 2, "10.000");

        Schedule schedule = new Schedule();
        schedule.setOperatorId(operator.getId());
        schedule.setRouteId(route.getId());
        schedule.setBusId(bus.getId());
        schedule.setDepartureTime(LocalTime.of(9, 0));
        schedule.setDurationMinutes(60);
        schedule.setDaysOfWeek(new Integer[]{0, 1, 2, 3, 4, 5, 6});
        schedule.setFareAmount(new BigDecimal("25.00"));
        schedule.setCurrency("INR");
        schedule.setSeatLayoutCode("STANDARD");
        schedule.setActive(true);
        schedule.setCreatedAt(now);
        schedule.setUpdatedAt(now);
        schedule = scheduleRepository.saveAndFlush(schedule);

        AppUser driverUser = createUser("booking-driver-" + suffix + "@example.com",
                "Booking Driver", Role.DRIVER, DRIVER_PASSWORD);
        Driver driver = new Driver();
        driver.setUserId(driverUser.getId());
        driver.setOperatorId(operator.getId());
        driver.setLicenseNumber("BLIC-" + suffix);
        driver.setStatus("ACTIVE");
        driver.setCreatedAt(now);
        driver.setUpdatedAt(now);
        driver = driverRepository.saveAndFlush(driver);

        Trip trip = new Trip();
        trip.setScheduleId(schedule.getId());
        trip.setRouteId(route.getId());
        trip.setBusId(bus.getId());
        trip.setDriverId(driver.getId());
        trip.setOperatorId(operator.getId());
        trip.setServiceDate(LocalDate.now());
        trip.setPlannedDeparture(now.plusSeconds(3600));
        trip.setPlannedArrival(now.plusSeconds(7200));
        trip.setStatus("SCHEDULED");
        trip.setGpsStatus("NO_SIGNAL");
        trip.setCreatedAt(now);
        trip.setUpdatedAt(now);
        trip = tripRepository.saveAndFlush(trip);

        createSeat(trip.getId(), "1", "AVAILABLE");
        createSeat(trip.getId(), "2", "AVAILABLE");

        String passengerEmail = "booking-passenger-" + suffix + "@example.com";
        AppUser passenger = createUser(passengerEmail, "Booking Passenger", Role.PASSENGER, PASSENGER_PASSWORD);

        return new Fixture(passenger.getId(), passengerEmail, driverUser.getEmail(),
                origin.getId(), destination.getId(), trip.getId());
    }

    private void createRouteStop(UUID routeId, UUID stopId, int sequence, String distance) {
        RouteStop routeStop = new RouteStop();
        routeStop.setRouteId(routeId);
        routeStop.setStopId(stopId);
        routeStop.setStopSequence(sequence);
        routeStop.setDistanceFromOriginKm(new BigDecimal(distance));
        routeStop.setDwellSeconds(30);
        routeStopRepository.saveAndFlush(routeStop);
    }

    private void createSeat(UUID tripId, String seatNumber, String status) {
        SeatInventory seat = new SeatInventory();
        seat.setTripId(tripId);
        seat.setSeatNumber(seatNumber);
        seat.setSeatType("SEATER");
        seat.setStatus(status);
        seatInventoryRepository.saveAndFlush(seat);
    }

    private AppUser createUser(String email, String fullName, Role role, String password) {
        Instant now = Instant.now();
        AppUser user = new AppUser();
        user.setEmail(email);
        user.setPasswordHash(passwordEncoder.encode(password));
        user.setFullName(fullName);
        user.setRole(role);
        user.setStatus("ACTIVE");
        user.setEmailVerified(true);
        user.setCreatedAt(now);
        user.setUpdatedAt(now);
        return appUserRepository.saveAndFlush(user);
    }

    private BusStop createStop(
            UUID operatorId,
            String code,
            String name,
            String latitude,
            String longitude,
            Instant now) {
        BusStop stop = new BusStop();
        stop.setOperatorId(operatorId);
        stop.setCode(code);
        stop.setName(name);
        stop.setAddress("Test address");
        stop.setLatitude(new BigDecimal(latitude));
        stop.setLongitude(new BigDecimal(longitude));
        stop.setActive(true);
        stop.setCreatedAt(now);
        stop.setUpdatedAt(now);
        return busStopRepository.saveAndFlush(stop);
    }

    private String token(String email, String password) throws Exception {
        JsonNode login = data(mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("email", email, "password", password))))
                .andExpect(status().isOk()));
        return login.get("accessToken").asText();
    }

    private JsonNode data(ResultActions result) throws Exception {
        JsonNode root = objectMapper.readTree(result.andReturn().getResponse().getContentAsString());
        return root.get("data");
    }

    private record Fixture(
            UUID passengerId,
            String passengerEmail,
            String driverEmail,
            UUID originStopId,
            UUID destinationStopId,
            UUID tripId) {
    }
}
