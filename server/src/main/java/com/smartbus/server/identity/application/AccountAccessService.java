package com.smartbus.server.identity.application;

import com.smartbus.common.domain.Role;
import com.smartbus.server.identity.domain.AppUser;
import com.smartbus.server.identity.infrastructure.BusOperatorRepository;
import java.util.Set;
import org.springframework.stereotype.Service;

@Service
public class AccountAccessService {

    private static final Set<String> SIGNABLE_UNVERIFIED_OPERATOR_STATUSES = Set.of("PENDING", "REJECTED");

    private final BusOperatorRepository busOperatorRepository;

    public AccountAccessService(BusOperatorRepository busOperatorRepository) {
        this.busOperatorRepository = busOperatorRepository;
    }

    /**
     * Allows active accounts and unapproved (pending or declined) bus operators to sign in
     * so operators can view their application status and any decline reason.
     */
    public boolean canSignIn(AppUser user) {
        if ("ACTIVE".equals(user.getStatus())) {
            return true;
        }
        if (user.getRole() == Role.OPERATOR) {
            return busOperatorRepository.findByUserId(user.getId())
                    .map(operator -> SIGNABLE_UNVERIFIED_OPERATOR_STATUSES.contains(operator.getStatus()))
                    .orElse(false);
        }
        return false;
    }
}
