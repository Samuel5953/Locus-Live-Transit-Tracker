package com.smartbus.server.identity.application;

import com.smartbus.common.domain.Role;
import com.smartbus.common.error.BusinessException;
import com.smartbus.common.error.ErrorCode;
import com.smartbus.server.fleet.domain.Bus;
import com.smartbus.server.fleet.infrastructure.BusRepository;
import com.smartbus.server.identity.domain.AppUser;
import com.smartbus.server.identity.domain.BusOperator;
import com.smartbus.server.identity.infrastructure.AppUserRepository;
import com.smartbus.server.identity.infrastructure.BusOperatorRepository;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdminRemovalServiceTest {

    @Mock private AppUserRepository appUserRepository;
    @Mock private BusOperatorRepository busOperatorRepository;
    @Mock private BusRepository busRepository;
    @Mock private JdbcTemplate jdbcTemplate;
    @Mock private AuditService auditService;

    @InjectMocks private AdminRemovalService removalService;

    @Test
    void rejectsRemovingAdminAccount() {
        UUID adminId = UUID.randomUUID();
        AppUser admin = new AppUser();
        admin.setId(adminId);
        admin.setRole(Role.ADMIN);
        when(appUserRepository.findById(adminId)).thenReturn(Optional.of(admin));

        assertThatThrownBy(() -> removalService.removeUser(adminId, UUID.randomUUID(), "127.0.0.1"))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> org.assertj.core.api.Assertions.assertThat(((BusinessException) ex).code())
                        .isEqualTo(ErrorCode.FORBIDDEN));
    }

    @Test
    void removesCustomerAndRecordsAudit() {
        UUID userId = UUID.randomUUID();
        UUID adminId = UUID.randomUUID();
        AppUser user = new AppUser();
        user.setId(userId);
        user.setEmail("maya@example.com");
        user.setRole(Role.PASSENGER);
        when(appUserRepository.findById(userId)).thenReturn(Optional.of(user));

        removalService.removeUser(userId, adminId, "127.0.0.1");

        verify(jdbcTemplate).update("DELETE FROM app_user WHERE id = ?", userId);
        verify(auditService).record(eq(adminId), eq("USER_REMOVED"), eq("APP_USER"), eq(userId), any(), eq("127.0.0.1"));
    }

    @Test
    void removesBusAndRecordsAudit() {
        UUID busId = UUID.randomUUID();
        UUID adminId = UUID.randomUUID();
        Bus bus = new Bus();
        bus.setId(busId);
        bus.setRegistrationNumber("KA-01-1234");
        when(busRepository.findById(busId)).thenReturn(Optional.of(bus));

        removalService.removeBus(busId, adminId, "127.0.0.1");

        verify(jdbcTemplate).update("DELETE FROM bus WHERE id = ?", busId);
        verify(auditService).record(eq(adminId), eq("BUS_REMOVED"), eq("BUS"), eq(busId), any(), eq("127.0.0.1"));
    }

    @Test
    void removesOperatorAndRecordsAudit() {
        UUID operatorId = UUID.randomUUID();
        UUID operatorUserId = UUID.randomUUID();
        UUID adminId = UUID.randomUUID();
        BusOperator operator = new BusOperator();
        operator.setId(operatorId);
        operator.setUserId(operatorUserId);
        operator.setCompanyName("Metro Transit");
        when(busOperatorRepository.findById(operatorId)).thenReturn(Optional.of(operator));
        when(appUserRepository.findById(operatorUserId)).thenReturn(Optional.empty());

        removalService.removeOperator(operatorId, adminId, "127.0.0.1");

        verify(jdbcTemplate).update("DELETE FROM bus_operator WHERE id = ?", operatorId);
        verify(auditService).record(
                eq(adminId),
                eq("OPERATOR_REMOVED"),
                eq("BUS_OPERATOR"),
                eq(operatorId),
                any(),
                eq("127.0.0.1"));
    }
}
