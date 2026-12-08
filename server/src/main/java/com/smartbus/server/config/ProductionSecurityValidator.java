package com.smartbus.server.config;

import org.springframework.beans.factory.InitializingBean;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("prod")
public class ProductionSecurityValidator implements InitializingBean {

    private final String jwtSecret;
    private final String adminPassword;

    public ProductionSecurityValidator(
            @Value("${security.jwt.secret}") String jwtSecret,
            @Value("${bootstrap.admin.password:}") String adminPassword) {
        this.jwtSecret = jwtSecret;
        this.adminPassword = adminPassword;
    }

    @Override
    public void afterPropertiesSet() {
        if (jwtSecret == null
                || jwtSecret.length() < 32
                || jwtSecret.contains("change-this")
                || jwtSecret.contains("replace-with")) {
            throw new IllegalStateException(
                    "Set a strong JWT_SECRET of at least 32 bytes before running the prod profile");
        }
        if (adminPassword != null && !adminPassword.isBlank() && adminPassword.length() < 10) {
            throw new IllegalStateException(
                    "BOOTSTRAP_ADMIN_PASSWORD must be at least 10 characters");
        }
    }
}
