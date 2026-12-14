package com.smartbus.server.identity.application;

import com.smartbus.common.error.BusinessException;
import com.smartbus.common.error.ErrorCode;
import com.smartbus.server.identity.domain.AppUser;
import com.smartbus.server.identity.domain.RefreshToken;
import com.smartbus.server.identity.infrastructure.AppUserRepository;
import com.smartbus.server.identity.infrastructure.RefreshTokenRepository;
import com.smartbus.server.identity.security.JwtTokenProvider;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TokenService {

    private final RefreshTokenRepository refreshTokenRepository;
    private final AppUserRepository appUserRepository;
    private final JwtTokenProvider jwtTokenProvider;
    private final AuditService auditService;
    private final RefreshTokenRevocationService revocationService;
    private final AccountAccessService accountAccessService;
    private final Duration refreshTtl;
    private final SecureRandom secureRandom = new SecureRandom();

    public TokenService(
            RefreshTokenRepository refreshTokenRepository,
            AppUserRepository appUserRepository,
            JwtTokenProvider jwtTokenProvider,
            AuditService auditService,
            RefreshTokenRevocationService revocationService,
            AccountAccessService accountAccessService,
            @Value("${security.jwt.refresh-token-ttl}") Duration refreshTtl) {
        this.refreshTokenRepository = refreshTokenRepository;
        this.appUserRepository = appUserRepository;
        this.jwtTokenProvider = jwtTokenProvider;
        this.auditService = auditService;
        this.revocationService = revocationService;
        this.accountAccessService = accountAccessService;
        this.refreshTtl = refreshTtl;
    }

    public TokenPair issue(AppUser user) {
        return issue(user, UUID.randomUUID());
    }

    @Transactional
    public TokenPair rotate(String rawToken) {
        String hash = sha256(rawToken);
        RefreshToken current = refreshTokenRepository.findByTokenHash(hash)
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHENTICATED, "Invalid refresh token"));

        if (current.getRevokedAt() != null) {
            revocationService.revokeFamilyAfterReuse(
                    current.getFamilyId(), current.getUserId(), current.getId());
            throw new BusinessException(ErrorCode.UNAUTHENTICATED, "Refresh token has already been used");
        }

        if (current.getExpiresAt().isBefore(Instant.now())) {
            throw new BusinessException(ErrorCode.UNAUTHENTICATED, "Refresh token expired");
        }

        AppUser user = appUserRepository.findById(current.getUserId())
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHENTICATED, "Invalid refresh token"));

        if (!accountAccessService.canSignIn(user)) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "Account is not active");
        }

        IssuedRefresh issued = issueRefresh(user, current.getFamilyId());
        current.setRevokedAt(Instant.now());
        current.setReplacedBy(issued.token().getId());
        refreshTokenRepository.save(current);

        auditService.record(
                user.getId(),
                "TOKEN_REFRESHED",
                "REFRESH_TOKEN",
                issued.token().getId(),
                Map.of("familyId", String.valueOf(current.getFamilyId())),
                null);

        return toPair(user, issued.rawValue());
    }

    @Transactional
    public void revokeFamily(String rawToken) {
        String hash = sha256(rawToken);
        RefreshToken token = refreshTokenRepository.findByTokenHash(hash)
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHENTICATED, "Invalid refresh token"));
        revokeFamily(token.getFamilyId());
        auditService.record(
                token.getUserId(),
                "LOGOUT",
                "REFRESH_TOKEN",
                token.getId(),
                Map.of("familyId", String.valueOf(token.getFamilyId())),
                null);
    }

    private TokenPair issue(AppUser user, UUID familyId) {
        IssuedRefresh issued = issueRefresh(user, familyId);
        return toPair(user, issued.rawValue());
    }

    private IssuedRefresh issueRefresh(AppUser user, UUID familyId) {
        byte[] bytes = new byte[32];
        secureRandom.nextBytes(bytes);
        String rawToken = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);

        RefreshToken token = new RefreshToken();
        token.setUserId(user.getId());
        token.setTokenHash(sha256(rawToken));
        token.setFamilyId(familyId);
        token.setExpiresAt(Instant.now().plus(refreshTtl));
        token.setCreatedAt(Instant.now());
        RefreshToken saved = refreshTokenRepository.saveAndFlush(token);
        return new IssuedRefresh(saved, rawToken);
    }

    private void revokeFamily(UUID familyId) {
        if (familyId == null) {
            return;
        }
        List<RefreshToken> tokens = refreshTokenRepository.findAllByFamilyId(familyId);
        for (RefreshToken token : tokens) {
            if (token.getRevokedAt() == null) {
                token.setRevokedAt(Instant.now());
            }
        }
        refreshTokenRepository.saveAll(tokens);
    }

    private TokenPair toPair(AppUser user, String rawRefreshToken) {
        return new TokenPair(
                user.getId(),
                jwtTokenProvider.generateAccessToken(user.getId(), user.getEmail(), user.getRole()),
                rawRefreshToken,
                jwtTokenProvider.accessTtlSeconds(),
                refreshTtl.toSeconds());
    }

    private String sha256(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(value.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }

    public record TokenPair(
            UUID userId,
            String accessToken,
            String refreshToken,
            long expiresIn,
            long refreshExpiresIn) {
    }

    private record IssuedRefresh(RefreshToken token, String rawValue) {
    }
}
