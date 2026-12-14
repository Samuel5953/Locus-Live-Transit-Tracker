package com.smartbus.server.identity.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartbus.common.domain.Role;
import com.smartbus.server.identity.api.dto.OperatorDecisionRequest;
import com.smartbus.server.identity.api.dto.RegisterRequest;
import com.smartbus.server.identity.domain.AppUser;
import com.smartbus.server.identity.infrastructure.AppUserRepository;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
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
class AuthFlowIT {

    private static final String ADMIN_EMAIL = "admin@smartbus.test";
    private static final String ADMIN_PASSWORD = "AdminPass123!";

    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>(
            DockerImageName.parse("postgis/postgis:16-3.4").asCompatibleSubstituteFor("postgres"))
            .withDatabaseName("smartbus_auth_it")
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
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void createAdmin() {
        if (appUserRepository.findByEmailIgnoreCase(ADMIN_EMAIL).isPresent()) {
            return;
        }

        Instant now = Instant.now();
        AppUser admin = new AppUser();
        admin.setEmail(ADMIN_EMAIL);
        admin.setPasswordHash(passwordEncoder.encode(ADMIN_PASSWORD));
        admin.setFullName("Test Administrator");
        admin.setRole(Role.ADMIN);
        admin.setStatus("ACTIVE");
        admin.setEmailVerified(true);
        admin.setCreatedAt(now);
        admin.setUpdatedAt(now);
        appUserRepository.saveAndFlush(admin);
    }

    @Test
    void registerLoginRefreshRotateAndRevokeOnReuse() throws Exception {
        String email = uniqueEmail("commuter");
        register(email, Role.PASSENGER, null, null)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.email").value(email))
                .andExpect(jsonPath("$.data.role").value("PASSENGER"));

        JsonNode login = data(login(email, "Passenger123!"));
        String accessToken = login.get("accessToken").asText();
        String refreshToken = login.get("refreshToken").asText();

        mockMvc.perform(get("/api/v1/auth/me")
                        .header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.email").value(email));

        JsonNode rotated = data(refresh(refreshToken));
        String rotatedAccess = rotated.get("accessToken").asText();
        String rotatedRefresh = rotated.get("refreshToken").asText();

        assertThat(rotatedAccess).isNotEqualTo(accessToken);
        assertThat(rotatedRefresh).isNotEqualTo(refreshToken);

        refresh(refreshToken).andExpect(status().isUnauthorized());

        UUID familyId = jdbcTemplate.queryForObject(
                "select family_id from refresh_token where user_id = ? order by created_at desc limit 1",
                UUID.class,
                UUID.fromString(login.get("userId").asText()));
        Long activeTokens = jdbcTemplate.queryForObject(
                "select count(*) from refresh_token where family_id = ? and revoked_at is null",
                Long.class,
                familyId);

        assertThat(activeTokens).isZero();
        refresh(rotatedRefresh).andExpect(status().isUnauthorized());
    }

    @Test
    void crossRoleAccessIsForbiddenAndApprovalEnablesOperatorRoutes() throws Exception {
        String passengerEmail = uniqueEmail("passenger");
        register(passengerEmail, Role.PASSENGER, null, null).andExpect(status().isCreated());
        JsonNode passengerLogin = data(login(passengerEmail, "Passenger123!"));
        String passengerAccess = passengerLogin.get("accessToken").asText();

        mockMvc.perform(get("/api/v1/operator/profile")
                        .header("Authorization", "Bearer " + passengerAccess))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/passenger/profile")
                        .header("Authorization", "Bearer " + passengerAccess))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.email").value(passengerEmail));

        String operatorEmail = uniqueEmail("operator");
        String company = "Metro Lines " + UUID.randomUUID();
        String registration = "REG-" + UUID.randomUUID();
        register(operatorEmail, Role.OPERATOR, company, registration).andExpect(status().isCreated());

        JsonNode pendingLogin = data(login(operatorEmail, "Passenger123!"));
        String pendingAccess = pendingLogin.get("accessToken").asText();
        mockMvc.perform(get("/api/v1/operator/profile")
                        .header("Authorization", "Bearer " + pendingAccess))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PENDING"));
        mockMvc.perform(get("/api/v1/operator/buses")
                        .header("Authorization", "Bearer " + pendingAccess))
                .andExpect(status().isForbidden());

        JsonNode adminLogin = data(login(ADMIN_EMAIL, ADMIN_PASSWORD));
        String adminAccess = adminLogin.get("accessToken").asText();

        ResultActions pending = mockMvc.perform(get("/api/v1/admin/operators/pending")
                        .header("Authorization", "Bearer " + adminAccess))
                .andExpect(status().isOk());

        JsonNode operator = findOperator(data(pending), operatorEmail);
        assertThat(operator).isNotNull();

        mockMvc.perform(post("/api/v1/admin/operators/{id}/approve", operator.get("id").asText())
                        .header("Authorization", "Bearer " + adminAccess))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("VERIFIED"));

        JsonNode operatorLogin = data(login(operatorEmail, "Passenger123!"));
        String verifiedAccess = operatorLogin.get("accessToken").asText();
        mockMvc.perform(get("/api/v1/operator/profile")
                        .header("Authorization", "Bearer " + verifiedAccess))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.companyName").value(company))
                .andExpect(jsonPath("$.data.status").value("VERIFIED"));
        mockMvc.perform(get("/api/v1/operator/buses")
                        .header("Authorization", "Bearer " + verifiedAccess))
                .andExpect(status().isOk());

        String declinedEmail = uniqueEmail("declined-operator");
        String declinedCompany = "Declined Lines " + UUID.randomUUID();
        String declinedReg = "REG-" + UUID.randomUUID();
        register(declinedEmail, Role.OPERATOR, declinedCompany, declinedReg).andExpect(status().isCreated());

        JsonNode pendingAfter = data(mockMvc.perform(get("/api/v1/admin/operators/pending")
                        .header("Authorization", "Bearer " + adminAccess))
                .andExpect(status().isOk()));
        JsonNode declinedOperator = findOperator(pendingAfter, declinedEmail);
        assertThat(declinedOperator).isNotNull();

        mockMvc.perform(post("/api/v1/admin/operators/{id}/reject", declinedOperator.get("id").asText())
                        .header("Authorization", "Bearer " + adminAccess)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new OperatorDecisionRequest("Missing commercial transit permit"))))
                .andExpect(status().isOk());

        JsonNode declinedLogin = data(login(declinedEmail, "Passenger123!"));
        String declinedAccess = declinedLogin.get("accessToken").asText();
        mockMvc.perform(get("/api/v1/operator/profile")
                        .header("Authorization", "Bearer " + declinedAccess))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("REJECTED"))
                .andExpect(jsonPath("$.data.rejectionReason").value("Missing commercial transit permit"));
        mockMvc.perform(get("/api/v1/operator/buses")
                        .header("Authorization", "Bearer " + declinedAccess))
                .andExpect(status().isForbidden());
    }

    @Test
    void logoutRevokesRefreshFamily() throws Exception {
        String email = uniqueEmail("logout");
        register(email, Role.PASSENGER, null, null).andExpect(status().isCreated());
        JsonNode login = data(login(email, "Passenger123!"));
        String refreshToken = login.get("refreshToken").asText();

        Map<String, String> body = Map.of("refreshToken", refreshToken);
        mockMvc.perform(post("/api/v1/auth/logout")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isOk());

        refresh(refreshToken).andExpect(status().isUnauthorized());
    }

    private ResultActions register(String email, Role role, String companyName, String registrationNumber)
            throws Exception {
        RegisterRequest request = new RegisterRequest(
                email,
                "Passenger123!",
                "Test User",
                "+15550000000",
                role,
                companyName,
                registrationNumber);
        return mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)));
    }

    private ResultActions login(String email, String password) throws Exception {
        Map<String, String> body = Map.of("email", email, "password", password);
        return mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)));
    }

    private ResultActions refresh(String refreshToken) throws Exception {
        Map<String, String> body = Map.of("refreshToken", refreshToken);
        return mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)));
    }

    private JsonNode data(ResultActions result) throws Exception {
        JsonNode root = objectMapper.readTree(result.andReturn().getResponse().getContentAsString());
        return root.get("data");
    }

    private JsonNode findOperator(JsonNode pending, String email) {
        for (JsonNode operator : pending) {
            if (email.equals(operator.get("email").asText())) {
                return operator;
            }
        }
        return null;
    }

    private String uniqueEmail(String prefix) {
        return prefix + "-" + UUID.randomUUID() + "@example.com";
    }
}
