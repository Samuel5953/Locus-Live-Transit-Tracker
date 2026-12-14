package com.smartbus.server.identity.application;

import com.smartbus.common.domain.Role;
import com.smartbus.common.error.BusinessException;
import com.smartbus.common.error.ErrorCode;
import com.smartbus.server.identity.api.dto.AuthResponse;
import com.smartbus.server.identity.api.dto.ChangePasswordRequest;
import com.smartbus.server.identity.api.dto.LoginRequest;
import com.smartbus.server.identity.api.dto.RefreshRequest;
import com.smartbus.server.identity.api.dto.RegisterRequest;
import com.smartbus.server.identity.api.dto.UpdateProfileRequest;
import com.smartbus.server.identity.api.dto.UserResponse;
import com.smartbus.server.identity.api.dto.VerifyPasswordRequest;
import com.smartbus.server.identity.application.TokenService.TokenPair;
import com.smartbus.server.identity.domain.AppUser;
import com.smartbus.server.identity.domain.BusOperator;
import com.smartbus.server.identity.infrastructure.AppUserRepository;
import com.smartbus.server.identity.infrastructure.BusOperatorRepository;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    private static final int MAX_FAILED_ATTEMPTS = 5;
    private static final Duration LOCK_DURATION = Duration.ofMinutes(15);

    private final AppUserRepository appUserRepository;
    private final BusOperatorRepository busOperatorRepository;
    private final PasswordEncoder passwordEncoder;
    private final TokenService tokenService;
    private final AuditService auditService;
    private final AccountAccessService accountAccessService;

    public AuthService(
            AppUserRepository appUserRepository,
            BusOperatorRepository busOperatorRepository,
            PasswordEncoder passwordEncoder,
            TokenService tokenService,
            AuditService auditService,
            AccountAccessService accountAccessService) {
        this.appUserRepository = appUserRepository;
        this.busOperatorRepository = busOperatorRepository;
        this.passwordEncoder = passwordEncoder;
        this.tokenService = tokenService;
        this.auditService = auditService;
        this.accountAccessService = accountAccessService;
    }

    @Transactional
    public UserResponse register(RegisterRequest request, String ipAddress) {
        Role role = request.role() == null ? Role.PASSENGER : request.role();
        if (role == Role.ADMIN) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "Admin accounts cannot self-register");
        }

        if (role == Role.OPERATOR
                && (request.companyName() == null || request.companyName().isBlank()
                || request.registrationNumber() == null || request.registrationNumber().isBlank())) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED,
                    "Operator registration requires companyName and registrationNumber");
        }

        String email = normalize(request.email());
        if (appUserRepository.existsByEmailIgnoreCase(email)) {
            throw new BusinessException(ErrorCode.CONFLICT, "Email is already registered");
        }

        Instant now = Instant.now();
        AppUser user = new AppUser();
        user.setEmail(email);
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        user.setFullName(request.fullName().trim());
        user.setPhone(request.phone());
        user.setRole(role);
        user.setStatus(role == Role.OPERATOR ? "INACTIVE" : "ACTIVE");
        user.setEmailVerified(false);
        user.setFailedLoginAttempts(0);
        user.setCreatedAt(now);
        user.setUpdatedAt(now);
        AppUser savedUser = appUserRepository.saveAndFlush(user);

        if (role == Role.OPERATOR) {
            BusOperator operator = new BusOperator();
            operator.setUserId(savedUser.getId());
            operator.setCompanyName(request.companyName().trim());
            operator.setRegistrationNumber(request.registrationNumber().trim());
            operator.setStatus("PENDING");
            operator.setCreatedAt(now);
            operator.setUpdatedAt(now);
            busOperatorRepository.saveAndFlush(operator);
        }

        auditService.record(
                savedUser.getId(),
                "USER_REGISTERED",
                "APP_USER",
                savedUser.getId(),
                Map.of("role", role.name()),
                ipAddress);

        return toUserResponse(savedUser);
    }

    @Transactional
    public AuthResponse login(LoginRequest request, String ipAddress) {
        String email = normalize(request.email());
        AppUser user = appUserRepository.findByEmailIgnoreCase(email)
                .orElseThrow(() -> invalidCredentials());

        if (user.getLockedUntil() != null && user.getLockedUntil().isAfter(Instant.now())) {
            throw new BusinessException(ErrorCode.UNAUTHENTICATED, "Account is temporarily locked");
        }

        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            int attempts = user.getFailedLoginAttempts() + 1;
            user.setFailedLoginAttempts(attempts);
            if (attempts >= MAX_FAILED_ATTEMPTS) {
                user.setLockedUntil(Instant.now().plus(LOCK_DURATION));
            }
            user.setUpdatedAt(Instant.now());
            appUserRepository.save(user);
            auditService.record(user.getId(), "LOGIN_FAILED", "APP_USER", user.getId(), Map.of(), ipAddress);
            throw invalidCredentials();
        }

        if (!accountAccessService.canSignIn(user)) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "Account is inactive or suspended");
        }

        user.setFailedLoginAttempts(0);
        user.setLockedUntil(null);
        user.setLastLoginAt(Instant.now());
        user.setUpdatedAt(Instant.now());
        appUserRepository.save(user);

        TokenPair pair = tokenService.issue(user);
        auditService.record(user.getId(), "LOGIN_SUCCESS", "APP_USER", user.getId(), Map.of(), ipAddress);

        return toAuthResponse(user, pair);
    }

    @Transactional
    public AuthResponse refresh(RefreshRequest request) {
        TokenPair pair = tokenService.rotate(request.refreshToken());
        AppUser user = appUserRepository.findById(pair.userId())
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHENTICATED, "Invalid refresh token"));
        return toAuthResponse(user, pair);
    }

    @Transactional
    public void logout(RefreshRequest request) {
        tokenService.revokeFamily(request.refreshToken());
    }

    public UserResponse me(UUID userId) {
        AppUser user = appUserRepository.findById(userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHENTICATED, "User not found"));
        return toUserResponse(user);
    }

    @Transactional
    public UserResponse updateProfile(UUID userId, UpdateProfileRequest request, String ipAddress) {
        AppUser user = appUserRepository.findById(userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHENTICATED, "User not found"));
        if (user.getRole() == Role.ADMIN) {
            throw new BusinessException(
                    ErrorCode.FORBIDDEN,
                    "Administrator accounts cannot be modified from the user account page");
        }

        String trimmedName = request.fullName().trim();
        String trimmedPhone = request.phone() == null || request.phone().isBlank()
                ? null
                : request.phone().trim();

        user.setFullName(trimmedName);
        user.setPhone(trimmedPhone);
        user.setUpdatedAt(Instant.now());
        AppUser saved = appUserRepository.saveAndFlush(user);

        auditService.record(
                saved.getId(),
                "PROFILE_UPDATED",
                "APP_USER",
                saved.getId(),
                Map.of(),
                ipAddress);

        return toUserResponse(saved);
    }

    @Transactional(readOnly = true)
    public void verifyPassword(UUID userId, VerifyPasswordRequest request) {
        AppUser user = appUserRepository.findById(userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHENTICATED, "User not found"));
        if (user.getRole() == Role.ADMIN) {
            throw new BusinessException(
                    ErrorCode.FORBIDDEN,
                    "Administrator passwords cannot be verified from the user account page");
        }
        if (!passwordEncoder.matches(request.currentPassword(), user.getPasswordHash())) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "Current password is incorrect");
        }
    }

    @Transactional
    public void changePassword(UUID userId, ChangePasswordRequest request, String ipAddress) {
        AppUser user = appUserRepository.findById(userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHENTICATED, "User not found"));
        if (user.getRole() == Role.ADMIN) {
            throw new BusinessException(
                    ErrorCode.FORBIDDEN,
                    "Administrator passwords cannot be changed from the user account page");
        }

        if (!passwordEncoder.matches(request.currentPassword(), user.getPasswordHash())) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "Current password is incorrect");
        }

        if (passwordEncoder.matches(request.newPassword(), user.getPasswordHash())) {
            throw new BusinessException(
                    ErrorCode.VALIDATION_FAILED,
                    "New password must be different from your current password");
        }

        user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        user.setUpdatedAt(Instant.now());
        appUserRepository.saveAndFlush(user);

        auditService.record(
                user.getId(),
                "PASSWORD_CHANGED",
                "APP_USER",
                user.getId(),
                Map.of(),
                ipAddress);
    }

    private BusinessException invalidCredentials() {
        return new BusinessException(ErrorCode.UNAUTHENTICATED, "Invalid email or password");
    }

    private String normalize(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    private UserResponse toUserResponse(AppUser user) {
        return new UserResponse(
                user.getId(),
                user.getEmail(),
                user.getFullName(),
                user.getPhone(),
                user.getRole(),
                user.getStatus(),
                user.isEmailVerified());
    }

    private AuthResponse toAuthResponse(AppUser user, TokenPair pair) {
        return new AuthResponse(
                user.getId(),
                user.getEmail(),
                user.getRole(),
                user.getStatus(),
                pair.accessToken(),
                pair.refreshToken(),
                "Bearer",
                pair.expiresIn(),
                pair.refreshExpiresIn());
    }
}
