package com.smartbus.server.identity.application;

import com.smartbus.common.error.BusinessException;
import com.smartbus.common.error.ErrorCode;
import com.smartbus.server.identity.api.dto.OperatorDecisionRequest;
import com.smartbus.server.identity.api.dto.OperatorProfileResponse;
import com.smartbus.server.identity.api.dto.PendingOperatorResponse;
import com.smartbus.server.identity.domain.AppUser;
import com.smartbus.server.identity.domain.BusOperator;
import com.smartbus.server.identity.infrastructure.AppUserRepository;
import com.smartbus.server.identity.infrastructure.BusOperatorRepository;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OperatorApprovalService {

    private final BusOperatorRepository busOperatorRepository;
    private final AppUserRepository appUserRepository;
    private final AuditService auditService;

    public OperatorApprovalService(
            BusOperatorRepository busOperatorRepository,
            AppUserRepository appUserRepository,
            AuditService auditService) {
        this.busOperatorRepository = busOperatorRepository;
        this.appUserRepository = appUserRepository;
        this.auditService = auditService;
    }

    public List<PendingOperatorResponse> listPending() {
        return busOperatorRepository.findAllByStatus("PENDING").stream()
                .map(operator -> {
                    AppUser user = appUserRepository.findById(operator.getUserId())
                            .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Operator user not found"));
                    return new PendingOperatorResponse(
                            operator.getId(),
                            user.getId(),
                            user.getEmail(),
                            user.getFullName(),
                            operator.getCompanyName(),
                            operator.getRegistrationNumber(),
                            operator.getStatus(),
                            operator.getCreatedAt());
                })
                .toList();
    }

    @Transactional
    public PendingOperatorResponse approve(UUID operatorId, UUID adminId, String ipAddress) {
        BusOperator operator = findOperator(operatorId);
        if (!"PENDING".equals(operator.getStatus())) {
            throw new BusinessException(ErrorCode.CONFLICT, "Operator is not pending approval");
        }

        Instant now = Instant.now();
        operator.setStatus("VERIFIED");
        operator.setVerifiedAt(now);
        operator.setVerifiedBy(adminId);
        operator.setUpdatedAt(now);
        busOperatorRepository.save(operator);

        AppUser user = findUser(operator.getUserId());
        user.setStatus("ACTIVE");
        user.setUpdatedAt(now);
        appUserRepository.save(user);

        auditService.record(
                adminId,
                "OPERATOR_APPROVED",
                "BUS_OPERATOR",
                operator.getId(),
                Map.of("companyName", operator.getCompanyName()),
                ipAddress);

        return new PendingOperatorResponse(
                operator.getId(),
                user.getId(),
                user.getEmail(),
                user.getFullName(),
                operator.getCompanyName(),
                operator.getRegistrationNumber(),
                operator.getStatus(),
                operator.getCreatedAt());
    }

    @Transactional
    public void reject(UUID operatorId, UUID adminId, OperatorDecisionRequest request, String ipAddress) {
        BusOperator operator = findOperator(operatorId);
        if (!"PENDING".equals(operator.getStatus())) {
            throw new BusinessException(ErrorCode.CONFLICT, "Operator is not pending approval");
        }

        Instant now = Instant.now();
        operator.setStatus("REJECTED");
        operator.setRejectionReason(request.reason());
        operator.setUpdatedAt(now);
        busOperatorRepository.save(operator);

        AppUser user = findUser(operator.getUserId());
        user.setStatus("SUSPENDED");
        user.setUpdatedAt(now);
        appUserRepository.save(user);

        auditService.record(
                adminId,
                "OPERATOR_REJECTED",
                "BUS_OPERATOR",
                operator.getId(),
                Map.of("reason", request.reason() == null ? "" : request.reason()),
                ipAddress);
    }

    public OperatorProfileResponse profile(UUID userId) {
        BusOperator operator = busOperatorRepository.findByUserId(userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Operator profile not found"));
        return new OperatorProfileResponse(
                operator.getId(),
                operator.getUserId(),
                operator.getCompanyName(),
                operator.getRegistrationNumber(),
                operator.getStatus(),
                operator.getRejectionReason(),
                operator.getVerifiedAt(),
                operator.getCreatedAt(),
                operator.getUpdatedAt());
    }

    private BusOperator findOperator(UUID operatorId) {
        return busOperatorRepository.findById(operatorId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Operator not found"));
    }

    private AppUser findUser(UUID userId) {
        return appUserRepository.findById(userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Operator user not found"));
    }
}
