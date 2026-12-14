package com.smartbus.server.identity.application;

import com.smartbus.common.domain.Role;
import com.smartbus.server.identity.domain.AppUser;
import com.smartbus.server.identity.domain.BusOperator;
import com.smartbus.server.identity.infrastructure.BusOperatorRepository;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AccountAccessServiceTest {

    @Mock private BusOperatorRepository busOperatorRepository;
    @InjectMocks private AccountAccessService accountAccessService;

    @Test
    void allowsActiveAccountsAndPendingOrRejectedOperators() {
        AppUser activePassenger = user(Role.PASSENGER, "ACTIVE");
        assertThat(accountAccessService.canSignIn(activePassenger)).isTrue();

        AppUser pendingOpUser = user(Role.OPERATOR, "INACTIVE");
        BusOperator pendingOp = operator(pendingOpUser.getId(), "PENDING");
        when(busOperatorRepository.findByUserId(pendingOpUser.getId())).thenReturn(Optional.of(pendingOp));
        assertThat(accountAccessService.canSignIn(pendingOpUser)).isTrue();

        AppUser rejectedOpUser = user(Role.OPERATOR, "SUSPENDED");
        BusOperator rejectedOp = operator(rejectedOpUser.getId(), "REJECTED");
        when(busOperatorRepository.findByUserId(rejectedOpUser.getId())).thenReturn(Optional.of(rejectedOp));
        assertThat(accountAccessService.canSignIn(rejectedOpUser)).isTrue();
    }

    @Test
    void blocksSuspendedOperatorsAndInactiveNonOperators() {
        AppUser suspendedPassenger = user(Role.PASSENGER, "SUSPENDED");
        assertThat(accountAccessService.canSignIn(suspendedPassenger)).isFalse();

        AppUser suspendedOpUser = user(Role.OPERATOR, "SUSPENDED");
        BusOperator suspendedOp = operator(suspendedOpUser.getId(), "SUSPENDED");
        when(busOperatorRepository.findByUserId(suspendedOpUser.getId())).thenReturn(Optional.of(suspendedOp));
        assertThat(accountAccessService.canSignIn(suspendedOpUser)).isFalse();
    }

    private AppUser user(Role role, String status) {
        AppUser user = new AppUser();
        user.setId(UUID.randomUUID());
        user.setRole(role);
        user.setStatus(status);
        return user;
    }

    private BusOperator operator(UUID userId, String status) {
        BusOperator operator = new BusOperator();
        operator.setId(UUID.randomUUID());
        operator.setUserId(userId);
        operator.setStatus(status);
        return operator;
    }
}
