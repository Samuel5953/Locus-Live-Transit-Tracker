package com.smartbus.server.payments.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartbus.common.domain.Role;
import com.smartbus.server.booking.api.dto.BookingRequest;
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
import com.smartbus.server.payments.application.WebhookSignature;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@Testcontainers
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK)
@AutoConfigureMockMvc
@ActiveProfiles("it")
class PaymentFlowIT {

    private static final String PASSENGER_PASSWORD = "PassengerPass123!";
    private static final String WEBHOOK_SECRET = "test-sandbox-webhook-secret";

    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>(
            DockerImageName.parse("postgis/postgis:16-3.4").asCompatibleSubstituteFor("postgres"))
            .withDatabaseName("smartbus_payment_it")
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
        registry.add("notifications.reminder-poll-ms", () -> "3600000");
    }

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private AppUserRepository appUserRepository;
    @Autowired private BusOperatorRepository busOperatorRepository;
    @Autowired private BusRepository busRepository;
    @Autowired private BusStopRepository busStopRepository;
    @Autowired private RouteRepository routeRepository;
    @Autowired private RouteStopRepository routeStopRepository;
    @Autowired private ScheduleRepository scheduleRepository;
    @Autowired private TripRepository tripRepository;
    @Autowired private SeatInventoryRepository seatInventoryRepository;
    @Autowired private PasswordEncoder passwordEncoder;

    @Test
    void sandboxCheckoutConfirmsBookingAndRefundCancelsIt() throws Exception {
        Fixture fixture = createFixture();
        String token = token(fixture.passengerEmail());

        String bookingId = createBooking(fixture, token, "1");

        JsonNode checkout = data(mockMvc.perform(post("/api/v1/passenger/bookings/{id}/checkout", bookingId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("PENDING"))
                .andExpect(jsonPath("$.data.provider").value("SANDBOX")));

        String paymentId = checkout.get("paymentId").asText();
        assertThat(checkout.get("intentId").asText()).startsWith("sbx_");

        mockMvc.perform(post("/api/v1/passenger/payments/{id}/sandbox-confirm", paymentId)
                        .header("Authorization", "Bearer " + token)
                        .param("outcome", "SUCCEEDED"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("SUCCEEDED"));

        mockMvc.perform(post("/api/v1/passenger/payments/{id}/sandbox-confirm", paymentId)
                        .header("Authorization", "Bearer " + token)
                        .param("outcome", "SUCCEEDED"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("SUCCEEDED"));

        mockMvc.perform(post("/api/v1/passenger/bookings/{id}/refund", bookingId)
                        .header("Authorization", "Bearer " + token)
                        .param("reason", "Changed plans"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("REFUNDED"))
                .andExpect(jsonPath("$.data.refunds.length()").value(1));
    }

    @Test
    void signedWebhookSettlesPaymentAndRejectsBadSignatures() throws Exception {
        Fixture fixture = createFixture();
        String token = token(fixture.passengerEmail());
        String bookingId = createBooking(fixture, token, "1");
        JsonNode checkout = data(mockMvc.perform(post("/api/v1/passenger/bookings/{id}/checkout", bookingId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isCreated()));
        String intentId = checkout.get("intentId").asText();

        String payload = objectMapper.writeValueAsString(Map.of(
                "intentId", intentId,
                "status", "SUCCEEDED"));
        String signature = WebhookSignature.sign(WEBHOOK_SECRET, payload, Instant.now().getEpochSecond());

        mockMvc.perform(post("/api/v1/payments/webhook/sandbox")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-Payment-Signature", signature)
                        .content(payload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("SUCCEEDED"));

        mockMvc.perform(post("/api/v1/payments/webhook/sandbox")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-Payment-Signature", "t=1,v1=deadbeef")
                        .content(payload))
                .andExpect(status().isBadRequest());
    }

    private String createBooking(Fixture fixture, String token, String seatNumber) throws Exception {
        JsonNode booking = data(mockMvc.perform(post("/api/v1/passenger/bookings")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new BookingRequest(
                                fixture.tripId(), fixture.originStopId(), fixture.destinationStopId(),
                                1, List.of(seatNumber)))))
                .andExpect(status().isCreated()));
        return booking.get("bookingId").asText();
    }

    private Fixture createFixture() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        Instant now = Instant.now();

        AppUser operatorUser = createUser("payment-operator-" + suffix + "@example.com",
                "Payment Operator", Role.OPERATOR, "OperatorPass123!");
        BusOperator operator = new BusOperator();
        operator.setUserId(operatorUser.getId());
        operator.setCompanyName("Payment Transit " + suffix);
        operator.setRegistrationNumber("PREG-" + suffix);
        operator.setStatus("VERIFIED");
        operator.setVerifiedAt(now);
        operator.setCreatedAt(now);
        operator.setUpdatedAt(now);
        operator = busOperatorRepository.saveAndFlush(operator);

        Bus bus = new Bus();
        bus.setOperatorId(operator.getId());
        bus.setRegistrationNumber("PBUS-" + suffix);
        bus.setModel("Payment Coach");
        bus.setBusType("AC_SEATER");
        bus.setCapacity(20);
        bus.setHasReservedSeats(true);
        bus.setActive(true);
        bus.setCreatedAt(now);
        bus.setUpdatedAt(now);
        bus = busRepository.saveAndFlush(bus);

        BusStop origin = createStop(operator.getId(), "PA-" + suffix, "Payment Alpha", "28.60", "77.20", now);
        BusStop destination = createStop(operator.getId(), "PB-" + suffix, "Payment Beta", "28.64", "77.24", now);

        Route route = new Route();
        route.setOperatorId(operator.getId());
        route.setCode("PR-" + suffix);
        route.setName("Payment Alpha to Beta");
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

        createSeat(trip.getId(), "1");
        createSeat(trip.getId(), "2");

        String passengerEmail = "payment-passenger-" + suffix + "@example.com";
        createUser(passengerEmail, "Payment Passenger", Role.PASSENGER, PASSENGER_PASSWORD);
        return new Fixture(passengerEmail, origin.getId(), destination.getId(), trip.getId());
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

    private void createSeat(UUID tripId, String seatNumber) {
        SeatInventory seat = new SeatInventory();
        seat.setTripId(tripId);
        seat.setSeatNumber(seatNumber);
        seat.setSeatType("SEATER");
        seat.setStatus("AVAILABLE");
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
            UUID operatorId, String code, String name, String latitude, String longitude, Instant now) {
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

    private String token(String email) throws Exception {
        JsonNode login = data(mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("email", email, "password", PASSENGER_PASSWORD))))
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
            UUID tripId) {
    }
}
