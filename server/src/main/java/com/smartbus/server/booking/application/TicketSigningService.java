package com.smartbus.server.booking.application;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.Signature;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class TicketSigningService {

    private static final Logger log = LoggerFactory.getLogger(TicketSigningService.class);
    private static final String ALGORITHM = "Ed25519";

    private final PrivateKey privateKey;
    private final PublicKey publicKey;

    public TicketSigningService(
            @Value("${booking.ticket.private-key:}") String privateKeyBase64,
            @Value("${booking.ticket.public-key:}") String publicKeyBase64) {
        boolean hasPrivate = privateKeyBase64 != null && !privateKeyBase64.isBlank();
        boolean hasPublic = publicKeyBase64 != null && !publicKeyBase64.isBlank();
        if (hasPrivate != hasPublic) {
            throw new IllegalStateException(
                    "booking.ticket.private-key and booking.ticket.public-key must be configured together");
        }
        if (hasPrivate) {
            this.privateKey = loadPrivateKey(privateKeyBase64);
            this.publicKey = loadPublicKey(publicKeyBase64);
        } else {
            KeyPair keyPair = generateKeyPair();
            this.privateKey = keyPair.getPrivate();
            this.publicKey = keyPair.getPublic();
            log.warn("No ticket signing key configured; using an ephemeral Ed25519 keypair. "
                    + "Tickets will not verify after a restart.");
        }
    }

    public String sign(String canonicalPayload) {
        try {
            Signature signature = Signature.getInstance(ALGORITHM);
            signature.initSign(privateKey);
            signature.update(canonicalPayload.getBytes(StandardCharsets.UTF_8));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(signature.sign());
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("Could not sign ticket", exception);
        }
    }

    public boolean verify(String canonicalPayload, String signatureBase64) {
        try {
            Signature signature = Signature.getInstance(ALGORITHM);
            signature.initVerify(publicKey);
            signature.update(canonicalPayload.getBytes(StandardCharsets.UTF_8));
            return signature.verify(Base64.getUrlDecoder().decode(signatureBase64));
        } catch (GeneralSecurityException | IllegalArgumentException exception) {
            return false;
        }
    }

    public String publicKeyBase64() {
        return Base64.getEncoder().encodeToString(publicKey.getEncoded());
    }

    public String algorithm() {
        return ALGORITHM;
    }

    private PrivateKey loadPrivateKey(String base64) {
        try {
            byte[] encoded = Base64.getDecoder().decode(base64);
            return KeyFactory.getInstance(ALGORITHM).generatePrivate(new PKCS8EncodedKeySpec(encoded));
        } catch (GeneralSecurityException | IllegalArgumentException exception) {
            throw new IllegalStateException("Invalid booking.ticket.private-key", exception);
        }
    }

    private PublicKey loadPublicKey(String base64) {
        try {
            byte[] encoded = Base64.getDecoder().decode(base64);
            return KeyFactory.getInstance(ALGORITHM).generatePublic(new X509EncodedKeySpec(encoded));
        } catch (GeneralSecurityException | IllegalArgumentException exception) {
            throw new IllegalStateException("Invalid booking.ticket.public-key", exception);
        }
    }

    private KeyPair generateKeyPair() {
        try {
            return KeyPairGenerator.getInstance(ALGORITHM).generateKeyPair();
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("Ed25519 is not available in this JVM", exception);
        }
    }
}
