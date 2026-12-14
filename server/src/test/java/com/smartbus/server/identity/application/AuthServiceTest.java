package com.smartbus.server.identity.application;

import com.smartbus.common.domain.Role;
import com.smartbus.common.error.BusinessException;
import com.smartbus.common.error.ErrorCode;
import com.smartbus.server.identity.api.dto.AuthResponse;
import com.smartbus.server.identity.api.dto.ChangePasswordRequest;
import com.smartbus.server.identity.api.dto.LoginRequest;
import com.smartbus.server.identity.api.dto.UpdateProfileRequest;
import com.smartbus.server.identity.api.dto.UserResponse;
import com.smartbus.server.identity.api.dto.VerifyPasswordRequest;
import com.smartbus.server.identity.domain.AppUser;
import com.smartbus.server.identity.infrastructure.AppUserRepository;
import com.smartbus.server.identity.infrastructure.BusOperatorRepository;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock private AppUserRepository appUserRepository;
    @Mock private BusOperatorRepository busOperatorRepository;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private TokenService tokenService;
    @Mock private AuditService auditService;
    @Mock private AccountAccessService accountAccessService;

    @InjectMocks private AuthService authService;

    @Test
    void updatesProfileForNonAdminUser() {
        UUID userId = UUID.randomUUID();
        AppUser user = buildUser(userId, Role.PASSENGER);
        when(appUserRepository.findById(userId)).thenReturn(Optional.of(user));
        when(appUserRepository.saveAndFlush(any(AppUser.class))).thenAnswer(inv -> inv.getArgument(0));

        UserResponse updated = authService.updateProfile(
                userId,
                new UpdateProfileRequest("  Maya Patel  ", " +1 555 0100 "),
                "127.0.0.1");

        assertThat(updated.fullName()).isEqualTo("Maya Patel");
        assertThat(updated.phone()).isEqualTo("+1 555 0100");
    }

    @Test
    void rejectsAdminProfileUpdateAndPasswordChange() {
        UUID adminId = UUID.randomUUID();
        AppUser admin = buildUser(adminId, Role.ADMIN);
        when(appUserRepository.findById(adminId)).thenReturn(Optional.of(admin));

        assertThatThrownBy(() -> authService.updateProfile(
                adminId,
                new UpdateProfileRequest("Admin Name", null),
                "127.0.0.1"))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).code()).isEqualTo(ErrorCode.FORBIDDEN));

        assertThatThrownBy(() -> authService.changePassword(
                adminId,
                new ChangePasswordRequest("old-password-123", "new-password-456"),
                "127.0.0.1"))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).code()).isEqualTo(ErrorCode.FORBIDDEN));

        verify(appUserRepository, never()).saveAndFlush(any(AppUser.class));
    }

    @Test
    void changesPasswordWhenCurrentPasswordMatches() {
        UUID userId = UUID.randomUUID();
        AppUser user = buildUser(userId, Role.PASSENGER);
        user.setPasswordHash("encoded-old");
        when(appUserRepository.findById(userId)).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("OldPassword123!", "encoded-old")).thenReturn(true);
        when(passwordEncoder.matches("NewPassword456!", "encoded-old")).thenReturn(false);
        when(passwordEncoder.encode("NewPassword456!")).thenReturn("encoded-new");

        authService.changePassword(
                userId,
                new ChangePasswordRequest("OldPassword123!", "NewPassword456!"),
                "127.0.0.1");

        assertThat(user.getPasswordHash()).isEqualTo("encoded-new");
        verify(appUserRepository).saveAndFlush(user);
    }

    @Test
    void rejectsPasswordChangeWhenCurrentPasswordIsWrong() {
        UUID userId = UUID.randomUUID();
        AppUser user = buildUser(userId, Role.DRIVER);
        user.setPasswordHash("encoded-old");
        when(appUserRepository.findById(userId)).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("wrong-pass", "encoded-old")).thenReturn(false);

        assertThatThrownBy(() -> authService.changePassword(
                userId,
                new ChangePasswordRequest("wrong-pass", "NewPassword456!"),
                "127.0.0.1"))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).code()).isEqualTo(ErrorCode.VALIDATION_FAILED));

        verify(appUserRepository, never()).saveAndFlush(any(AppUser.class));
    }

    @Test
    void verifiesCurrentPasswordAndRejectsMismatchOrAdmin() {
        UUID userId = UUID.randomUUID();
        AppUser user = buildUser(userId, Role.PASSENGER);
        user.setPasswordHash("encoded-pass");
        when(appUserRepository.findById(userId)).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("Correct123!", "encoded-pass")).thenReturn(true);
        when(passwordEncoder.matches("Wrong123!", "encoded-pass")).thenReturn(false);

        authService.verifyPassword(userId, new VerifyPasswordRequest("Correct123!"));

        assertThatThrownBy(() -> authService.verifyPassword(userId, new VerifyPasswordRequest("Wrong123!")))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).code()).isEqualTo(ErrorCode.VALIDATION_FAILED));

        UUID adminId = UUID.randomUUID();
        AppUser admin = buildUser(adminId, Role.ADMIN);
        when(appUserRepository.findById(adminId)).thenReturn(Optional.of(admin));

        assertThatThrownBy(() -> authService.verifyPassword(adminId, new VerifyPasswordRequest("Correct123!")))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).code()).isEqualTo(ErrorCode.FORBIDDEN));
    }

    @Test
    void allowsPendingOperatorSignInAndBlocksDisabledAccounts() {
        UUID pendingId = UUID.randomUUID();
        AppUser pendingOperator = buildUser(pendingId, Role.OPERATOR);
        pendingOperator.setEmail("pending@operator.test");
        pendingOperator.setStatus("INACTIVE");
        pendingOperator.setPasswordHash("encoded-pass");

        when(appUserRepository.findByEmailIgnoreCase("pending@operator.test"))
                .thenReturn(Optional.of(pendingOperator));
        when(passwordEncoder.matches("Operator123!", "encoded-pass")).thenReturn(true);
        when(accountAccessService.canSignIn(pendingOperator)).thenReturn(true);
        when(tokenService.issue(pendingOperator)).thenReturn(
                new TokenService.TokenPair(pendingId, "access-123", "refresh-123", 900, 3600));

        AuthResponse response = authService.login(
                new LoginRequest("pending@operator.test", "Operator123!"),
                "127.0.0.1");
        assertThat(response.role()).isEqualTo(Role.OPERATOR);
        assertThat(response.status()).isEqualTo("INACTIVE");
        assertThat(response.accessToken()).isEqualTo("access-123");

        UUID blockedId = UUID.randomUUID();
        AppUser blockedPassenger = buildUser(blockedId, Role.PASSENGER);
        blockedPassenger.setEmail("blocked@example.com");
        blockedPassenger.setStatus("SUSPENDED");
        blockedPassenger.setPasswordHash("encoded-pass");

        when(appUserRepository.findByEmailIgnoreCase("blocked@example.com"))
                .thenReturn(Optional.of(blockedPassenger));
        when(accountAccessService.canSignIn(blockedPassenger)).thenReturn(false);

        assertThatThrownBy(() -> authService.login(
                new LoginRequest("blocked@example.com", "Operator123!"),
                "127.0.0.1"))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).code()).isEqualTo(ErrorCode.FORBIDDEN));
    }

    private AppUser buildUser(UUID id, Role role) {
        AppUser user = new AppUser();
        user.setId(id);
        user.setEmail("user@example.com");
        user.setFullName("Initial User");
        user.setRole(role);
        user.setStatus("ACTIVE");
        return user;
    }
}
