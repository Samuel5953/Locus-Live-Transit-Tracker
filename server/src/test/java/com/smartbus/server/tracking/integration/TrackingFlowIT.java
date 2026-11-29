package com.smartbus.server.tracking.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartbus.common.domain.Role;
import com.smartbus.server.fleet.domain.Bus;
import com.smartbus.server.fleet.domain.BusStop;
import com.smartbus.server.fleet.domain.Route;
import com.smartbus.server.fleet.domain.Schedule;
import com.smartbus.server.fleet.infrastructure.BusRepository;
import com.smartbus.server.fleet.infrastructure.BusStopRepository;
import com.smartbus.server.fleet.infrastructure.RouteRepository;
import com.smartbus.server.fleet.infrastructure.ScheduleRepository;
import com.smartbus.server.identity.domain.AppUser;
import com.smartbus.server.identity.domain.BusOperator;
import com.smartbus.server.identity.domain.Driver;
import com.smartbus.server.identity.infrastructure.AppUserRepository;
import com.smartbus.server.identity.infrastructure.BusOperatorRepository;
import com.smartbus.server.identity.infrastructure.DriverRepository;
import com.smartbus.server.tracking.application.TrackingService;
import com.smartbus.server.trips.domain.Trip;
import com.smartbus.server.trips.infrastructure.TripRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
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
class TrackingFlowIT {

    private static final String ADMIN_EMAIL = "admin@smartbus.test";
    private static final String ADMIN_PASSWORD = "AdminPass123!";
    private static final String OPERATOR_PASSWORD = "OperatorPass123!";
    private static final String DRIVER_PASSWORD = "DriverPass123!";

    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>(
            DockerImageName.parse("postgis/postgis:16-3.4").asCompatibleSubstituteFor("postgres"))
            .withDatabaseName("smartbus_tracking_it")
            .withUsername("smartbus")
            .withPassword("smartbus");

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("security.jwt.secret", () -> "integration-test-secret-with-more-than-thirty-two-bytes");
        registry.add("tracking.demo-interval-ms", () -> "60000");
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
    private DriverRepository driverRepository;

    @Autowired
    private BusRepository busRepository;

    @Autowired
    private BusStopRepository busStopRepository;

    @Autowired
    private RouteRepository routeRepository;

    @Autowired
    private ScheduleRepository scheduleRepository;

    @Autowired
    private TripRepository tripRepository;

    @Autowired
    private TrackingService trackingService;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @BeforeEach
    void createAdmin() {
        if (appUserRepository.findByEmailIgnoreCase(ADMIN_EMAIL).isPresent()) {
            return;
        }
        Instant now = Instant.now();
        AppUser admin = new AppUser();
        admin.setEmail(ADMIN_EMAIL);
        admin.setPasswordHash(passwordEncoder.encode(ADMIN_PASSWORD));
        admin.setFullName("Tracking Administrator");
        admin.setRole(Role.ADMIN);
        admin.setStatus("ACTIVE");
        admin.setEmailVerified(true);
        admin.setCreatedAt(now);
        admin.setUpdatedAt(now);
        appUserRepository.saveAndFlush(admin);
    }

    @Test
    void driverStartsIngestsLocationAndCompletesTrip() throws Exception {
        Fixture fixture = createFixture("driver");
        String token = token(fixture.driverEmail(), DRIVER_PASSWORD);

        mockMvc.perform(get("/api/v1/driver/profile")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.email").value(fixture.driverEmail()))
                .andExpect(jsonPath("$.data.licenseNumber").value(fixture.licenseNumber()));

        mockMvc.perform(get("/api/v1/driver/trips")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].status").value("SCHEDULED"));

        mockMvc.perform(post("/api/v1/driver/trips/{id}/start", fixture.tripId())
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("IN_PROGRESS"));

        JsonNode location = data(mockMvc.perform(post("/api/v1/driver/trips/{id}/location", fixture.tripId())
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "latitude", new BigDecimal("28.6139"),
                                "longitude", new BigDecimal("77.2090"),
                                "speedKmh", new BigDecimal("24.5"),
                                "headingDeg", new BigDecimal("90"),
                                "accuracyM", new BigDecimal("5")))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.gpsStatus").value("LIVE"))
                .andExpect(jsonPath("$.data.source").value("DEVICE")));

        assertThat(location.get("latitude").decimalValue()).isEqualByComparingTo("28.6139");

        mockMvc.perform(get("/api/v1/driver/trips")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].gpsStatus").value("LIVE"))
                .andExpect(jsonPath("$.data[0].currentLatitude").value(28.6139));

        mockMvc.perform(get("/api/v1/tracking/live")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].busRegistration").value(fixture.registrationNumber()));

        mockMvc.perform(post("/api/v1/driver/trips/{id}/complete", fixture.tripId())
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("COMPLETED"));

        mockMvc.perform(get("/api/v1/tracking/live")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(0));
    }

    @Test
    void staleDetectionFlagsOldGpsAndOperatorsOnlySeeOwnTrips() throws Exception {
        Fixture alpha = createFixture("alpha");
        Fixture beta = createFixture("beta");

        Trip alphaTrip = tripRepository.findById(alpha.tripId()).orElseThrow();
        alphaTrip.setStatus("IN_PROGRESS");
        alphaTrip.setGpsStatus("LIVE");
        alphaTrip.setCurrentLatitude(new BigDecimal("28.6100"));
        alphaTrip.setCurrentLongitude(new BigDecimal("77.2000"));
        alphaTrip.setLastLocationAt(Instant.now().minusSeconds(120));
        tripRepository.saveAndFlush(alphaTrip);

        Trip betaTrip = tripRepository.findById(beta.tripId()).orElseThrow();
        betaTrip.setStatus("IN_PROGRESS");
        betaTrip.setGpsStatus("LIVE");
        betaTrip.setCurrentLatitude(new BigDecimal("28.6200"));
        betaTrip.setCurrentLongitude(new BigDecimal("77.2100"));
        betaTrip.setLastLocationAt(Instant.now());
        tripRepository.saveAndFlush(betaTrip);

        trackingService.detectStaleTrips();

        String alphaToken = token(alpha.operatorEmail(), OPERATOR_PASSWORD);
        JsonNode alphaLive = data(mockMvc.perform(get("/api/v1/tracking/live")
                        .header("Authorization", "Bearer " + alphaToken))
                .andExpect(status().isOk()));
        assertThat(alphaLive.size()).isEqualTo(1);
        assertThat(alphaLive.get(0).get("tripId").asText()).isEqualTo(alpha.tripId().toString());
        assertThat(alphaLive.get(0).get("gpsStatus").asText()).isEqualTo("STALE");

        String betaToken = token(beta.operatorEmail(), OPERATOR_PASSWORD);
        JsonNode betaLive = data(mockMvc.perform(get("/api/v1/tracking/live")
                        .header("Authorization", "Bearer " + betaToken))
                .andExpect(status().isOk()));
        assertThat(betaLive.size()).isEqualTo(1);
        assertThat(betaLive.get(0).get("tripId").asText()).isEqualTo(beta.tripId().toString());
        assertThat(betaLive.get(0).get("gpsStatus").asText()).isEqualTo("LIVE");
    }

    @Test
    void demoProfileCreatesMultipleTrackedBusesIncludingStaleOne() throws Exception {
        String adminToken = token(ADMIN_EMAIL, ADMIN_PASSWORD);

        JsonNode demo = data(mockMvc.perform(post("/api/v1/admin/demo/tracking")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.liveTrips").value(2))
                .andExpect(jsonPath("$.data.staleTrips").value(1)));

        assertThat(demo.get("tripIds").size()).isEqualTo(3);
        assertThat(demo.get("operatorEmail").asText()).isEqualTo("demo.operator@smartbus.local");

        JsonNode live = data(mockMvc.perform(get("/api/v1/tracking/live")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk()));

        assertThat(live.size()).isGreaterThanOrEqualTo(3);
        boolean hasStale = false;
        boolean hasLive = false;
        for (JsonNode trip : live) {
            hasStale = hasStale || "STALE".equals(trip.get("gpsStatus").asText());
            hasLive = hasLive || "LIVE".equals(trip.get("gpsStatus").asText());
        }
        assertThat(hasStale).isTrue();
        assertThat(hasLive).isTrue();
    }

    private Fixture createFixture(String prefix) {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        Instant now = Instant.now();

        AppUser operatorUser = createUser(prefix + "-operator-" + suffix + "@example.com",
                "Operator " + prefix, Role.OPERATOR, OPERATOR_PASSWORD);
        BusOperator operator = new BusOperator();
        operator.setUserId(operatorUser.getId());
        operator.setCompanyName(prefix + " Transit");
        operator.setRegistrationNumber("REG-" + suffix);
        operator.setStatus("VERIFIED");
        operator.setVerifiedAt(now);
        operator.setCreatedAt(now);
        operator.setUpdatedAt(now);
        operator = busOperatorRepository.saveAndFlush(operator);

        String driverEmail = prefix + "-driver-" + suffix + "@example.com";
        AppUser driverUser = createUser(driverEmail, "Driver " + prefix, Role.DRIVER, DRIVER_PASSWORD);
        String licenseNumber = "LIC-" + suffix;
        Driver driver = new Driver();
        driver.setUserId(driverUser.getId());
        driver.setOperatorId(operator.getId());
        driver.setLicenseNumber(licenseNumber);
        driver.setJoiningDate(LocalDate.now());
        driver.setStatus("ACTIVE");
        driver.setCreatedAt(now);
        driver.setUpdatedAt(now);
        driver = driverRepository.saveAndFlush(driver);

        String registrationNumber = "BUS-" + suffix;
        Bus bus = new Bus();
        bus.setOperatorId(operator.getId());
        bus.setRegistrationNumber(registrationNumber);
        bus.setModel("Test Coach");
        bus.setBusType("AC_SEATER");
        bus.setCapacity(30);
        bus.setHasReservedSeats(true);
        bus.setActive(true);
        bus.setCreatedAt(now);
        bus.setUpdatedAt(now);
        bus = busRepository.saveAndFlush(bus);

        BusStop origin = createStop(operator.getId(), "A-" + suffix, "Origin", "28.6139", "77.2090", now);
        BusStop destination = createStop(operator.getId(), "B-" + suffix, "Destination", "28.5562", "77.1000", now);

        Route route = new Route();
        route.setOperatorId(operator.getId());
        route.setCode("R-" + suffix);
        route.setName("Test Route " + prefix);
        route.setOriginStopId(origin.getId());
        route.setDestinationStopId(destination.getId());
        route.setDistanceKm(new BigDecimal("12.5"));
        route.setActive(true);
        route.setCreatedAt(now);
        route.setUpdatedAt(now);
        route = routeRepository.saveAndFlush(route);

        Schedule schedule = new Schedule();
        schedule.setOperatorId(operator.getId());
        schedule.setRouteId(route.getId());
        schedule.setBusId(bus.getId());
        schedule.setDepartureTime(LocalTime.of(8, 0));
        schedule.setDurationMinutes(90);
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
        trip.setDriverId(driver.getId());
        trip.setOperatorId(operator.getId());
        trip.setServiceDate(LocalDate.now());
        trip.setPlannedDeparture(now);
        trip.setPlannedArrival(now.plusSeconds(5400));
        trip.setStatus("SCHEDULED");
        trip.setGpsStatus("NO_SIGNAL");
        trip.setCreatedAt(now);
        trip.setUpdatedAt(now);
        trip = tripRepository.saveAndFlush(trip);

        return new Fixture(operatorUser.getEmail(), driverEmail, licenseNumber, registrationNumber, trip.getId());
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
            String operatorEmail,
            String driverEmail,
            String licenseNumber,
            String registrationNumber,
            UUID tripId) {
    }
}
