package com.smartbus.server.fleet.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartbus.common.domain.Role;
import com.smartbus.server.fleet.api.dto.BusRequest;
import com.smartbus.server.fleet.api.dto.BusStopRequest;
import com.smartbus.server.fleet.api.dto.DriverRequest;
import com.smartbus.server.fleet.api.dto.RouteRequest;
import com.smartbus.server.fleet.api.dto.RouteStopRequest;
import com.smartbus.server.fleet.api.dto.ScheduleRequest;
import com.smartbus.server.fleet.api.dto.TripRequest;
import com.smartbus.server.identity.domain.AppUser;
import com.smartbus.server.identity.domain.BusOperator;
import com.smartbus.server.identity.infrastructure.AppUserRepository;
import com.smartbus.server.identity.infrastructure.BusOperatorRepository;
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

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@Testcontainers
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK)
@AutoConfigureMockMvc
@ActiveProfiles("it")
class FleetFlowIT {

    private static final String OPERATOR_PASSWORD = "OperatorPass123!";

    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>(
            DockerImageName.parse("postgis/postgis:16-3.4").asCompatibleSubstituteFor("postgres"))
            .withDatabaseName("smartbus_fleet_it")
            .withUsername("smartbus")
            .withPassword("smartbus");

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("security.jwt.secret", () -> "integration-test-secret-with-more-than-thirty-two-bytes");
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
    private PasswordEncoder passwordEncoder;

    @Test
    void operatorCreatesFleetRouteScheduleTripAndSeats() throws Exception {
        OperatorFixture operator = createOperator("fleet");
        String token = token(operator);

        String busId = createBus(token, "BUS-" + shortId(), 4);
        String firstStop = createStop(token, "STOP-A-" + shortId(), "Central", "28.6139", "77.2090");
        String lastStop = createStop(token, "STOP-B-" + shortId(), "Airport", "28.5562", "77.1000");
        String routeId = createRoute(token, firstStop, lastStop);
        String driverId = createDriver(token, "driver-" + UUID.randomUUID());
        String scheduleId = createSchedule(token, routeId, busId);

        JsonNode trip = data(mockMvc.perform(post("/api/v1/operator/trips")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new TripRequest(UUID.fromString(scheduleId), LocalDate.now().plusDays(1), UUID.fromString(driverId)))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.seatCount").value(4))
                .andExpect(jsonPath("$.data.status").value("SCHEDULED")));

        String tripId = trip.get("id").asText();
        mockMvc.perform(get("/api/v1/operator/trips/{id}/seats", tripId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(4))
                .andExpect(jsonPath("$.data[0].seatNumber").value("1"));

        mockMvc.perform(get("/api/v1/operator/routes/{id}", routeId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.stops.length()").value(2))
                .andExpect(jsonPath("$.data.stops[0].stopSequence").value(1))
                .andExpect(jsonPath("$.data.stops[1].stopSequence").value(2));

        mockMvc.perform(get("/api/v1/operator/trips")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].id").value(tripId));
    }

    @Test
    void operatorIsolationIsEnforced() throws Exception {
        OperatorFixture alpha = createOperator("alpha");
        OperatorFixture beta = createOperator("beta");
        String alphaToken = token(alpha);
        String betaToken = token(beta);

        String alphaBus = createBus(alphaToken, "ALPHA-" + shortId(), 6);
        String alphaStop = createStop(alphaToken, "ALPHA-STOP-" + shortId(), "Alpha Stop", "28.61", "77.20");
        String betaStop = createStop(betaToken, "BETA-STOP-" + shortId(), "Beta Stop", "28.70", "77.30");

        mockMvc.perform(get("/api/v1/operator/buses/{id}", alphaBus)
                        .header("Authorization", "Bearer " + betaToken))
                .andExpect(status().isNotFound());

        mockMvc.perform(put("/api/v1/operator/buses/{id}", alphaBus)
                        .header("Authorization", "Bearer " + betaToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new BusRequest("HIJACKED", "X", "AC_SEATER", 10, false, null, true))))
                .andExpect(status().isNotFound());

        RouteRequest foreignRoute = new RouteRequest(
                "FOREIGN-" + shortId(),
                "Foreign Route",
                new BigDecimal("10.0"),
                true,
                List.of(
                        new RouteStopRequest(UUID.fromString(alphaStop), BigDecimal.ZERO, 30),
                        new RouteStopRequest(UUID.fromString(betaStop), new BigDecimal("10.0"), 30)));

        mockMvc.perform(post("/api/v1/operator/routes")
                        .header("Authorization", "Bearer " + betaToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(foreignRoute)))
                .andExpect(status().isNotFound());

        mockMvc.perform(get("/api/v1/operator/buses")
                        .header("Authorization", "Bearer " + betaToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(0));

        mockMvc.perform(get("/api/v1/operator/buses")
                        .header("Authorization", "Bearer " + alphaToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].id").value(alphaBus));

        mockMvc.perform(delete("/api/v1/operator/buses/{id}", alphaBus)
                        .header("Authorization", "Bearer " + betaToken))
                .andExpect(status().isNotFound());
    }

    @Test
    void operatorDeletesDisruptionTripScheduleDriverRouteStopAndBus() throws Exception {
        OperatorFixture operator = createOperator("delete-flow");
        String token = token(operator);

        String busId = createBus(token, "DEL-" + shortId(), 4);
        String stopA = createStop(token, "DEL-A-" + shortId(), "Origin", "28.6139", "77.2090");
        String stopB = createStop(token, "DEL-B-" + shortId(), "Dest", "28.5562", "77.1000");
        String routeId = createRoute(token, stopA, stopB);
        String driverId = createDriver(token, "del-driver-" + UUID.randomUUID());
        String scheduleId = createSchedule(token, routeId, busId);

        JsonNode trip = data(mockMvc.perform(post("/api/v1/operator/trips")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new TripRequest(UUID.fromString(scheduleId), LocalDate.now().plusDays(2), UUID.fromString(driverId)))))
                .andExpect(status().isCreated()));
        String tripId = trip.get("id").asText();

        JsonNode disruption = data(mockMvc.perform(post("/api/v1/operator/disruptions")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "tripId", tripId,
                                "type", "DELAY",
                                "severity", "MEDIUM",
                                "description", "Traffic delay"))))
                .andExpect(status().isCreated()));
        String disruptionId = disruption.get("id").asText();

        mockMvc.perform(delete("/api/v1/operator/disruptions/{id}", disruptionId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
        mockMvc.perform(delete("/api/v1/operator/trips/{id}", tripId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
        mockMvc.perform(delete("/api/v1/operator/schedules/{id}", scheduleId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
        mockMvc.perform(delete("/api/v1/operator/drivers/{id}", driverId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
        mockMvc.perform(delete("/api/v1/operator/routes/{id}", routeId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
        mockMvc.perform(delete("/api/v1/operator/stops/{id}", stopA)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
        mockMvc.perform(delete("/api/v1/operator/buses/{id}", busId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/operator/disruptions").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(0));
        mockMvc.perform(get("/api/v1/operator/trips").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(0));
        mockMvc.perform(get("/api/v1/operator/schedules").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(0));
        mockMvc.perform(get("/api/v1/operator/drivers").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(0));
        mockMvc.perform(get("/api/v1/operator/routes").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(0));
        mockMvc.perform(get("/api/v1/operator/stops").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1));
        mockMvc.perform(get("/api/v1/operator/buses").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(0));
    }

    private OperatorFixture createOperator(String prefix) {
        String email = prefix + "-" + UUID.randomUUID() + "@example.com";
        Instant now = Instant.now();

        AppUser user = new AppUser();
        user.setEmail(email);
        user.setPasswordHash(passwordEncoder.encode(OPERATOR_PASSWORD));
        user.setFullName(prefix + " Operator");
        user.setRole(Role.OPERATOR);
        user.setStatus("ACTIVE");
        user.setEmailVerified(true);
        user.setCreatedAt(now);
        user.setUpdatedAt(now);
        AppUser savedUser = appUserRepository.saveAndFlush(user);

        BusOperator operator = new BusOperator();
        operator.setUserId(savedUser.getId());
        operator.setCompanyName(prefix + " Lines");
        operator.setRegistrationNumber("REG-" + UUID.randomUUID());
        operator.setStatus("VERIFIED");
        operator.setVerifiedAt(now);
        operator.setCreatedAt(now);
        operator.setUpdatedAt(now);
        busOperatorRepository.saveAndFlush(operator);

        return new OperatorFixture(savedUser.getId(), email);
    }

    private String token(OperatorFixture operator) throws Exception {
        JsonNode login = data(mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                Map.of("email", operator.email(), "password", OPERATOR_PASSWORD))))
                .andExpect(status().isOk()));
        return login.get("accessToken").asText();
    }

    private String createBus(String token, String registrationNumber, int capacity) throws Exception {
        JsonNode bus = data(mockMvc.perform(post("/api/v1/operator/buses")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new BusRequest(
                                registrationNumber, "Test Coach", "AC_SEATER", capacity, true, null, true))))
                .andExpect(status().isCreated()));
        return bus.get("id").asText();
    }

    private String createStop(String token, String code, String name, String latitude, String longitude)
            throws Exception {
        JsonNode stop = data(mockMvc.perform(post("/api/v1/operator/stops")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new BusStopRequest(
                                code, name, "Test address", new BigDecimal(latitude), new BigDecimal(longitude), true))))
                .andExpect(status().isCreated()));
        return stop.get("id").asText();
    }

    private String createRoute(String token, String firstStop, String lastStop) throws Exception {
        JsonNode route = data(mockMvc.perform(post("/api/v1/operator/routes")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RouteRequest(
                                "ROUTE-" + shortId(),
                                "Central to Airport",
                                new BigDecimal("12.5"),
                                true,
                                List.of(
                                        new RouteStopRequest(UUID.fromString(firstStop), BigDecimal.ZERO, 30),
                                        new RouteStopRequest(UUID.fromString(lastStop), new BigDecimal("12.5"), 30))))))
                .andExpect(status().isCreated()));
        return route.get("id").asText();
    }

    private String createDriver(String token, String emailPrefix) throws Exception {
        JsonNode driver = data(mockMvc.perform(post("/api/v1/operator/drivers")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new DriverRequest(
                                emailPrefix + "@example.com",
                                "DriverPass123!",
                                "Test Driver",
                                "+15550000001",
                                "LIC-" + UUID.randomUUID(),
                                LocalDate.now().minusYears(25),
                                LocalDate.now()))))
                .andExpect(status().isCreated()));
        return driver.get("id").asText();
    }

    private String createSchedule(String token, String routeId, String busId) throws Exception {
        JsonNode schedule = data(mockMvc.perform(post("/api/v1/operator/schedules")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ScheduleRequest(
                                UUID.fromString(routeId),
                                UUID.fromString(busId),
                                LocalTime.of(8, 30),
                                90,
                                List.of(0, 1, 2, 3, 4, 5, 6),
                                new BigDecimal("25.00"),
                                "INR",
                                "STANDARD",
                                true))))
                .andExpect(status().isCreated()));
        return schedule.get("id").asText();
    }

    private String shortId() {
        return UUID.randomUUID().toString().substring(0, 8);
    }

    private JsonNode data(ResultActions result) throws Exception {
        JsonNode root = objectMapper.readTree(result.andReturn().getResponse().getContentAsString());
        return root.get("data");
    }

    private record OperatorFixture(UUID userId, String email) {
    }
}
