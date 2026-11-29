package com.smartbus.server.identity.application;

import com.smartbus.common.error.BusinessException;
import com.smartbus.common.error.ErrorCode;
import com.smartbus.server.identity.domain.BusOperator;
import com.smartbus.server.identity.infrastructure.BusOperatorRepository;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class OperatorContextService {

    private final BusOperatorRepository busOperatorRepository;

    public OperatorContextService(BusOperatorRepository busOperatorRepository) {
        this.busOperatorRepository = busOperatorRepository;
    }

    public BusOperator requireVerifiedOperator(UUID userId) {
        BusOperator operator = busOperatorRepository.findByUserId(userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.FORBIDDEN, "Operator profile not found"));
        if (!"VERIFIED".equals(operator.getStatus())) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "Operator is not verified");
        }
        return operator;
    }
}
