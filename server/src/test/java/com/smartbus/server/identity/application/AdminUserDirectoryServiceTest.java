package com.smartbus.server.identity.application;

import com.smartbus.common.domain.Role;
import com.smartbus.server.booking.infrastructure.BookingRepository;
import com.smartbus.server.fleet.domain.Bus;
import com.smartbus.server.fleet.infrastructure.BusRepository;
import com.smartbus.server.identity.api.dto.AdminUsersOverviewResponse;
import com.smartbus.server.identity.domain.AppUser;
import com.smartbus.server.identity.domain.BusOperator;
import com.smartbus.server.identity.infrastructure.AppUserRepository;
import com.smartbus.server.identity.infrastructure.BusOperatorRepository;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdminUserDirectoryServiceTest {

    @Mock private AppUserRepository appUserRepository;
    @Mock private BusOperatorRepository busOperatorRepository;
    @Mock private BookingRepository bookingRepository;
    @Mock private BusRepository busRepository;

    @InjectMocks private AdminUserDirectoryService directoryService;

    @Test
    void excludesDeclinedOperatorsFromMainOperatorCountAndIncludesAvailableBuses() {
        UUID customerId = UUID.randomUUID();
        UUID verifiedOpUserId = UUID.randomUUID();
        UUID rejectedOpUserId = UUID.randomUUID();
        UUID verifiedOpId = UUID.randomUUID();
        UUID rejectedOpId = UUID.randomUUID();

        AppUser customer = new AppUser();
        customer.setId(customerId);
        customer.setEmail("maya@example.com");
        customer.setFullName("Maya Patel");
        customer.setPhone("+15550100");
        customer.setRole(Role.PASSENGER);
        customer.setStatus("ACTIVE");
        customer.setCreatedAt(Instant.now());

        AppUser verifiedUser = new AppUser();
        verifiedUser.setId(verifiedOpUserId);
        verifiedUser.setEmail("fleet@metro.test");
        verifiedUser.setFullName("Samira Khan");
        verifiedUser.setRole(Role.OPERATOR);
        verifiedUser.setStatus("ACTIVE");
        verifiedUser.setCreatedAt(Instant.now());

        AppUser rejectedUser = new AppUser();
        rejectedUser.setId(rejectedOpUserId);
        rejectedUser.setEmail("bad@declined.test");
        rejectedUser.setFullName("Declined Applicant");
        rejectedUser.setRole(Role.OPERATOR);
        rejectedUser.setStatus("SUSPENDED");
        rejectedUser.setCreatedAt(Instant.now());

        BusOperator verifiedOperator = new BusOperator();
        verifiedOperator.setId(verifiedOpId);
        verifiedOperator.setUserId(verifiedOpUserId);
        verifiedOperator.setCompanyName("Metro Transit");
        verifiedOperator.setRegistrationNumber("REG-100");
        verifiedOperator.setStatus("VERIFIED");

        BusOperator rejectedOperator = new BusOperator();
        rejectedOperator.setId(rejectedOpId);
        rejectedOperator.setUserId(rejectedOpUserId);
        rejectedOperator.setCompanyName("Declined Co");
        rejectedOperator.setRegistrationNumber("REG-999");
        rejectedOperator.setStatus("REJECTED");
        rejectedOperator.setRejectionReason("Missing permit");

        Bus bus1 = new Bus();
        bus1.setId(UUID.randomUUID());
        bus1.setOperatorId(verifiedOpId);
        bus1.setRegistrationNumber("KA-01-1234");
        bus1.setModel("Volvo 9400");
        bus1.setBusType("AC_SEATER");
        bus1.setCapacity(40);
        bus1.setHasReservedSeats(true);
        bus1.setActive(true);

        Bus bus2 = new Bus();
        bus2.setId(UUID.randomUUID());
        bus2.setOperatorId(verifiedOpId);
        bus2.setRegistrationNumber("KA-01-5678");
        bus2.setBusType("NON_AC_SEATER");
        bus2.setCapacity(36);
        bus2.setActive(false);

        when(appUserRepository.findAllByRoleInOrderByCreatedAtDesc(anyCollection()))
                .thenReturn(List.of(customer, verifiedUser, rejectedUser));
        when(busOperatorRepository.findAllByUserIdIn(anyCollection()))
                .thenReturn(List.of(verifiedOperator, rejectedOperator));
        when(bookingRepository.countBookingsByUserIds(anyCollection()))
                .thenReturn(List.<Object[]>of(new Object[] { customerId, 3L }));
        when(busRepository.findAllByOperatorIdIn(anyCollection()))
                .thenReturn(List.of(bus1, bus2));

        AdminUsersOverviewResponse result = directoryService.directory();

        assertThat(result.totalUsers()).isEqualTo(2);
        assertThat(result.totalCustomers()).isEqualTo(1);
        assertThat(result.totalOperators()).isEqualTo(1);
        assertThat(result.verifiedOperators()).isEqualTo(1);
        assertThat(result.rejectedOperators()).isEqualTo(1);
        assertThat(result.totalBuses()).isEqualTo(2);
        assertThat(result.availableBuses()).isEqualTo(1);
        assertThat(result.users()).extracting("fullName").containsExactly("Maya Patel", "Samira Khan");
        assertThat(result.declinedOperators()).extracting("companyName").containsExactly("Declined Co");
        assertThat(result.buses()).hasSize(2);
    }
}
