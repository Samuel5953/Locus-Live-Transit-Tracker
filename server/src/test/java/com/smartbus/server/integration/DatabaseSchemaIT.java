package com.smartbus.server.integration;

import com.smartbus.common.domain.Role;
import com.smartbus.server.fleet.domain.BusStop;
import com.smartbus.server.fleet.infrastructure.BusStopRepository;
import com.smartbus.server.identity.domain.AppUser;
import com.smartbus.server.identity.domain.BusOperator;
import com.smartbus.server.identity.infrastructure.AppUserRepository;
import com.smartbus.server.identity.infrastructure.BusOperatorRepository;
import java.math.BigDecimal;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.utility.DockerImageName;
import org.testcontainers.junit.jupiter.Testcontainers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@Testcontainers
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK)
@ActiveProfiles("it")
@Transactional
class DatabaseSchemaIT {

    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>(
            DockerImageName.parse("postgis/postgis:16-3.4").asCompatibleSubstituteFor("postgres"))
            .withDatabaseName("smartbus_it")
            .withUsername("smartbus")
            .withPassword("smartbus");

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Autowired
    private AppUserRepository appUserRepository;

    @Autowired
    private BusOperatorRepository busOperatorRepository;

    @Autowired
    private BusStopRepository busStopRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void migrationsRunAndEmailIsCaseInsensitivelyUnique() {
        AppUser user = newUser("commuter@example.com");
        appUserRepository.saveAndFlush(user);

        assertThat(appUserRepository.findByEmailIgnoreCase("COMMUTER@example.com")).isPresent();

        AppUser duplicate = newUser("COMMUTER@example.com");
        assertThatThrownBy(() -> appUserRepository.saveAndFlush(duplicate))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void stopCoordinatesProduceAQueryablePostgisPoint() {
        AppUser owner = newUser("operator@example.com");
        appUserRepository.saveAndFlush(owner);

        BusOperator operator = new BusOperator();
        operator.setUserId(owner.getId());
        operator.setCompanyName("Metro Lines");
        operator.setRegistrationNumber("OP-1001");
        operator.setStatus("VERIFIED");
        operator.setCreatedAt(Instant.now());
        operator.setUpdatedAt(Instant.now());
        busOperatorRepository.saveAndFlush(operator);

        BusStop stop = new BusStop();
        stop.setOperatorId(operator.getId());
        stop.setCode("STOP-1");
        stop.setName("Central Station");
        stop.setLatitude(new BigDecimal("28.6139000"));
        stop.setLongitude(new BigDecimal("77.2090000"));
        stop.setCreatedAt(Instant.now());
        stop.setUpdatedAt(Instant.now());
        busStopRepository.saveAndFlush(stop);

        Double latitude = jdbcTemplate.queryForObject(
                "select ST_Y(location::geometry) from bus_stop where id = ?", Double.class, stop.getId());
        Double distance = jdbcTemplate.queryForObject(
                "select ST_Distance(location, ST_SetSRID(ST_MakePoint(77.209, 28.6139), 4326)::geography) "
                        + "from bus_stop where id = ?", Double.class, stop.getId());

        assertThat(latitude).isCloseTo(28.6139, org.assertj.core.data.Offset.offset(0.0001));
        assertThat(distance).isCloseTo(0.0, org.assertj.core.data.Offset.offset(0.5));
    }

    private AppUser newUser(String email) {
        AppUser user = new AppUser();
        user.setEmail(email);
        user.setPasswordHash("$2a$10$notavalidhashbutsufficientlylongforcolumn");
        user.setFullName("Test User");
        user.setRole(Role.OPERATOR);
        user.setCreatedAt(Instant.now());
        user.setUpdatedAt(Instant.now());
        return user;
    }
}
