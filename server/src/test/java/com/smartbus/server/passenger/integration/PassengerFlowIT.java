package com.smartbus.server.passenger.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartbus.common.domain.Role;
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
import com.smartbus.server.identity.infrastructure.AppUserRepository;
import com.smartbus.server.identity.infrastructure.BusOperatorRepository;
import com.smartbus.server.trips.domain.GpsLocation;
import com.smartbus.server.trips.domain.SeatInventory;
import com.smartbus.server.trips.domain.Trip;
import com.smartbus.server.trips.infrastructure.GpsLocationRepository;
import com.smartbus.server.trips.infrastructure.SeatInventoryRepository;
import com.smartbus.server.trips.infrastructure.TripRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Map;
import java.util.UUID;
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
class PassengerFlowIT {

    private static final String PASSENGER_PASSWORD = "PassengerPass123!";

    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>(
            DockerImageName.parse("postgis/postgis:16-3.4").asCompatibleSubstituteFor("postgres"))
            .withDatabaseName("smartbus_passenger_it")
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
    private GpsLocationRepository gpsLocationRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Test
    void passengerSearchesTripsBetweenOrderedStops() throws Exception {
        Fixture fixture = createFixture();
        String token = token(fixture.passengerEmail(), PASSENGER_PASSWORD);

        mockMvc.perform(get("/api/v1/passenger/stops")
                        .header("Authorization", "Bearer " + token)
                        .param("query", fixture.originCode()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].code").value(fixture.originCode()));

        mockMvc.perform(get("/api/v1/passenger/search")
                        .header("Authorization", "Bearer " + token)
                        .param("originStopId", fixture.originStopId().toString())
                        .param("destinationStopId", fixture.destinationStopId().toString())
                        .param("date", LocalDate.now().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].tripId").value(fixture.tripId().toString()))
                .andExpect(jsonPath("$.data[0].routeCode").value(fixture.routeCode()))
                .andExpect(jsonPath("$.data[0].origin.code").value(fixture.originCode()))
                .andExpect(jsonPath("$.data[0].destination.code").value(fixture.destinationCode()))
                .andExpect(jsonPath("$.data[0].availableSeats").value(2))
                .andExpect(jsonPath("$.data[0].etaAvailable").value(false));
    }

    @Test
    void etaDiffersFromScheduleOnceVehicleIsLive() throws Exception {
        Fixture fixture = createFixture();
        String token = token(fixture.passengerEmail(), PASSENGER_PASSWORD);

        Trip trip = tripRepository.findById(fixture.tripId()).orElseThrow();
        trip.setStatus("IN_PROGRESS");
        trip.setGpsStatus("LIVE");
        trip.setActualDeparture(Instant.now().minusSeconds(120));
        trip.setCurrentLatitude(new BigDecimal("28.6200000"));
        trip.setCurrentLongitude(new BigDecimal("77.2200000"));
        trip.setLastLocationAt(Instant.now());
        tripRepository.saveAndFlush(trip);

        GpsLocation location = new GpsLocation();
        location.setTripId(trip.getId());
        location.setLatitude(new BigDecimal("28.6200000"));
        location.setLongitude(new BigDecimal("77.2200000"));
        location.setSpeedKmh(new BigDecimal("30.00"));
        location.setRecordedAt(Instant.now());
        location.setReceivedAt(Instant.now());
        location.setSource("DEVICE");
        gpsLocationRepository.saveAndFlush(location);

        JsonNode eta = data(mockMvc.perform(get("/api/v1/passenger/trips/{id}/eta", trip.getId())
                        .header("Authorization", "Bearer " + token)
                        .param("destinationStopId", fixture.destinationStopId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.etaAvailable").value(true))
                .andExpect(jsonPath("$.data.confidence").value("HIGH"))
                .andExpect(jsonPath("$.data.delaySeconds").exists()));

        assertThat(eta.get("estimatedArrival").asText())
                .isNotEqualTo(eta.get("scheduledArrival").asText());
        assertThat(eta.get("distanceRemainingKm").decimalValue()).isBetween(
                new BigDecimal("0.1"), new BigDecimal("10"));

        JsonNode search = data(mockMvc.perform(get("/api/v1/passenger/search")
                        .header("Authorization", "Bearer " + token)
                        .param("originStopId", fixture.originStopId().toString())
                        .param("destinationStopId", fixture.destinationStopId().toString())
                        .param("date", LocalDate.now().toString()))
                .andExpect(status().isOk()));
        assertThat(search.size()).isEqualTo(1);
        assertThat(search.get(0).get("etaAvailable").asBoolean()).isTrue();
        assertThat(search.get(0).get("estimatedArrivalAtDestination").asText())
                .isNotEqualTo(search.get(0).get("scheduledArrivalAtDestination").asText());
    }

    @Test
    void routeDetailReturnsOrderedStopsAndSchedules() throws Exception {
        Fixture fixture = createFixture();
        String token = token(fixture.passengerEmail(), PASSENGER_PASSWORD);

        mockMvc.perform(get("/api/v1/passenger/routes/{id}", fixture.routeId())
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.code").value(fixture.routeCode()))
                .andExpect(jsonPath("$.data.stops.length()").value(3))
                .andExpect(jsonPath("$.data.stops[0].code").value(fixture.originCode()))
                .andExpect(jsonPath("$.data.stops[2].code").value(fixture.destinationCode()))
                .andExpect(jsonPath("$.data.schedules.length()").value(1))
                .andExpect(jsonPath("$.data.schedules[0].fareAmount").value(25.0));
    }

    private Fixture createFixture() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        Instant now = Instant.now();

        AppUser operatorUser = createUser("passenger-operator-" + suffix + "@example.com",
                "Passenger Operator", Role.OPERATOR, "OperatorPass123!");
        BusOperator operator = new BusOperator();
        operator.setUserId(operatorUser.getId());
        operator.setCompanyName("Passenger Transit " + suffix);
        operator.setRegistrationNumber("PREG-" + suffix);
        operator.setStatus("VERIFIED");
        operator.setVerifiedAt(now);
        operator.setCreatedAt(now);
        operator.setUpdatedAt(now);
        operator = busOperatorRepository.saveAndFlush(operator);

        Bus bus = new Bus();
        bus.setOperatorId(operator.getId());
        bus.setRegistrationNumber("PBUS-" + suffix);
        bus.setModel("Test Coach");
        bus.setBusType("AC_SEATER");
        bus.setCapacity(20);
        bus.setHasReservedSeats(true);
        bus.setActive(true);
        bus.setCreatedAt(now);
        bus.setUpdatedAt(now);
        bus = busRepository.saveAndFlush(bus);

        BusStop origin = createStop(operator.getId(), "PA-" + suffix, "Alpha Central",
                "28.6000000", "77.2000000", now);
        BusStop middle = createStop(operator.getId(), "PB-" + suffix, "Beta Market",
                "28.6200000", "77.2200000", now);
        BusStop destination = createStop(operator.getId(), "PC-" + suffix, "Gamma Airport",
                "28.6400000", "77.2400000", now);

        Route route = new Route();
        route.setOperatorId(operator.getId());
        route.setCode("PR-" + suffix);
        route.setName("Alpha to Gamma");
        route.setOriginStopId(origin.getId());
        route.setDestinationStopId(destination.getId());
        route.setDistanceKm(new BigDecimal("10.000"));
        route.setActive(true);
        route.setCreatedAt(now);
        route.setUpdatedAt(now);
        route = routeRepository.saveAndFlush(route);

        createRouteStop(route.getId(), origin.getId(), 1, "0.000", now);
        createRouteStop(route.getId(), middle.getId(), 2, "5.000", now);
        createRouteStop(route.getId(), destination.getId(), 3, "10.000", now);

        Schedule schedule = new Schedule();
        schedule.setOperatorId(operator.getId());
        schedule.setRouteId(route.getId());
        schedule.setBusId(bus.getId());
        schedule.setDepartureTime(LocalTime.of(8, 0));
        schedule.setDurationMinutes(60);
        schedule.setDaysOfWeek(new Integer[]{0, 1, 2, 3, 4, 5, 6});
        schedule.setFareAmount(new BigDecimal("25.00"));
        schedule.setCurrency("INR");
        schedule.setSeatLayoutCode("STANDARD");
        schedule.setActive(true);
        schedule.setCreatedAt(now);
        schedule.setUpdatedAt(now);
        schedule = scheduleRepository.saveAndFlush(schedule);

        Trip trip = new Trip();
        trip.setScheduleId(schedule.getId());
        trip.setRouteId(route.getId());
        trip.setBusId(bus.getId());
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
        createSeat(trip.getId(), "3", "BOOKED");

        String passengerEmail = "passenger-" + suffix + "@example.com";
        createUser(passengerEmail, "Test Passenger", Role.PASSENGER, PASSENGER_PASSWORD);

        return new Fixture(passengerEmail, origin.getId(), destination.getId(), route.getId(),
                trip.getId(), route.getCode(), origin.getCode(), destination.getCode());
    }

    private void createRouteStop(UUID routeId, UUID stopId, int sequence, String distance, Instant now) {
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
            String passengerEmail,
            UUID originStopId,
            UUID destinationStopId,
            UUID routeId,
            UUID tripId,
            String routeCode,
            String originCode,
            String destinationCode) {
    }
}
