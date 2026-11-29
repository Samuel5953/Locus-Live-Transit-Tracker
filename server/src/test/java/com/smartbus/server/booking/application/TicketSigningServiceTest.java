package com.smartbus.server.booking.application;

import com.smartbus.common.error.BusinessException;
import com.smartbus.common.error.ErrorCode;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TicketSigningServiceTest {

    private final TicketSigningService signingService = new TicketSigningService("", "");
    private final TicketQrCodec codec = new TicketQrCodec();

    @Test
    void signsAndVerifiesCanonicalPayload() {
        TicketQrData data = sampleData("12");

        String signature = signingService.sign(data.canonical());

        assertThat(signingService.verify(data.canonical(), signature)).isTrue();
        assertThat(signingService.verify(data.canonical() + "tampered", signature)).isFalse();
        assertThat(signingService.verify(data.canonical(), signature + "x")).isFalse();
    }

    @Test
    void encodesAndDecodesTicketQrRoundTrip() {
        TicketQrData data = sampleData(null);
        String qr = codec.encode(data, signingService.sign(data.canonical()));

        TicketQrCodec.DecodedTicket decoded = codec.decode(qr);

        assertThat(decoded.data()).isEqualTo(data);
        assertThat(signingService.verify(decoded.data().canonical(), decoded.signature())).isTrue();
    }

    @Test
    void rejectsMalformedTicketCodes() {
        assertThatThrownBy(() -> codec.decode("not-a-ticket"))
                .isInstanceOfSatisfying(BusinessException.class,
                        exception -> assertThat(exception.code()).isEqualTo(ErrorCode.TICKET_INVALID));
    }

    private TicketQrData sampleData(String seatNumber) {
        return new TicketQrData(
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                seatNumber,
                UUID.randomUUID(),
                UUID.randomUUID(),
                "nonce-" + UUID.randomUUID(),
                Instant.parse("2026-11-27T08:00:00Z"),
                Instant.parse("2026-11-27T18:00:00Z"));
    }
}
