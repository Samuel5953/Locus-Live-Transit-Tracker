package com.smartbus.server.identity.application;

import com.smartbus.server.identity.domain.AuditLog;
import com.smartbus.server.identity.infrastructure.AuditLogRepository;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuditService {

    private final AuditLogRepository auditLogRepository;

    public AuditService(AuditLogRepository auditLogRepository) {
        this.auditLogRepository = auditLogRepository;
    }

    @Transactional
    public void record(
            UUID userId,
            String action,
            String entityType,
            UUID entityId,
            Map<String, Object> metadata,
            String ipAddress) {
        AuditLog log = new AuditLog();
        log.setUserId(userId);
        log.setAction(action);
        log.setEntityType(entityType);
        log.setEntityId(entityId);
        log.setMetadata(metadata == null ? Map.of() : new HashMap<>(metadata));
        log.setIpAddress(ipAddress);
        log.setCreatedAt(Instant.now());
        auditLogRepository.save(log);
    }
}
