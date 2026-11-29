package com.smartbus.server.identity.application;

import com.smartbus.common.domain.Role;
import com.smartbus.server.identity.domain.AppUser;
import com.smartbus.server.identity.infrastructure.AppUserRepository;
import java.time.Instant;
import java.util.Locale;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "bootstrap.admin.password")
public class AdminBootstrap {

    private static final Logger log = LoggerFactory.getLogger(AdminBootstrap.class);

    private final AppUserRepository appUserRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuditService auditService;
    private final String email;
    private final String password;

    public AdminBootstrap(
            AppUserRepository appUserRepository,
            PasswordEncoder passwordEncoder,
            AuditService auditService,
            @Value("${bootstrap.admin.email}") String email,
            @Value("${bootstrap.admin.password}") String password) {
        this.appUserRepository = appUserRepository;
        this.passwordEncoder = passwordEncoder;
        this.auditService = auditService;
        this.email = email;
        this.password = password;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void createAdminIfMissing() {
        if (password.isBlank()) {
            return;
        }

        String normalizedEmail = email.trim().toLowerCase(Locale.ROOT);
        if (appUserRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            return;
        }

        Instant now = Instant.now();
        AppUser admin = new AppUser();
        admin.setEmail(normalizedEmail);
        admin.setPasswordHash(passwordEncoder.encode(password));
        admin.setFullName("Platform Administrator");
        admin.setRole(Role.ADMIN);
        admin.setStatus("ACTIVE");
        admin.setEmailVerified(true);
        admin.setCreatedAt(now);
        admin.setUpdatedAt(now);
        AppUser saved = appUserRepository.saveAndFlush(admin);

        auditService.record(
                saved.getId(),
                "ADMIN_BOOTSTRAPPED",
                "APP_USER",
                saved.getId(),
                Map.of("email", normalizedEmail),
                null);

        log.warn("Bootstrap administrator created for {}. Remove bootstrap credentials after first login.", normalizedEmail);
    }
}
