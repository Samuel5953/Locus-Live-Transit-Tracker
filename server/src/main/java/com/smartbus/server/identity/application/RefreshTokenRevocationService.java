package com.smartbus.server.identity.application;

import com.smartbus.server.identity.domain.RefreshToken;
import com.smartbus.server.identity.infrastructure.RefreshTokenRepository;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RefreshTokenRevocationService {

    private final RefreshTokenRepository refreshTokenRepository;
    private final AuditService auditService;

    public RefreshTokenRevocationService(
            RefreshTokenRepository refreshTokenRepository,
            AuditService auditService) {
        this.refreshTokenRepository = refreshTokenRepository;
        this.auditService = auditService;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void revokeFamilyAfterReuse(UUID familyId, UUID userId, UUID tokenId) {
        if (familyId != null) {
            List<RefreshToken> tokens = refreshTokenRepository.findAllByFamilyId(familyId);
            for (RefreshToken token : tokens) {
                if (token.getRevokedAt() == null) {
                    token.setRevokedAt(Instant.now());
                }
            }
            refreshTokenRepository.saveAll(tokens);
        }
        auditService.record(
                userId,
                "REFRESH_TOKEN_REUSE",
                "REFRESH_TOKEN",
                tokenId,
                Map.of("familyId", String.valueOf(familyId)),
                null);
    }
}
