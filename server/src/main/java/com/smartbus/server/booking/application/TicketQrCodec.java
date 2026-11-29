package com.smartbus.server.booking.application;

import com.smartbus.common.error.BusinessException;
import com.smartbus.common.error.ErrorCode;
import java.nio.charset.StandardCharsets;
import java.time.DateTimeException;
import java.time.Instant;
import java.util.Base64;
import java.util.UUID;
import org.springframework.stereotype.Component;

@Component
public class TicketQrCodec {

    private static final int FIELD_COUNT = 9;

    public String encode(TicketQrData data, String signature) {
        String payload = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(data.canonical().getBytes(StandardCharsets.UTF_8));
        return payload + "." + signature;
    }

    public DecodedTicket decode(String qrCode) {
        if (qrCode == null || qrCode.isBlank()) {
            throw invalid("Ticket code is required");
        }
        int separator = qrCode.indexOf('.');
        if (separator <= 0 || separator == qrCode.length() - 1) {
            throw invalid("Ticket code is malformed");
        }
        try {
            String canonical = new String(
                    Base64.getUrlDecoder().decode(qrCode.substring(0, separator)),
                    StandardCharsets.UTF_8);
            String signature = qrCode.substring(separator + 1);
            String[] fields = canonical.split("\\|", -1);
            if (fields.length != FIELD_COUNT) {
                throw invalid("Ticket code is malformed");
            }
            TicketQrData data = new TicketQrData(
                    UUID.fromString(fields[0]),
                    UUID.fromString(fields[1]),
                    UUID.fromString(fields[2]),
                    fields[3].isEmpty() ? null : fields[3],
                    UUID.fromString(fields[4]),
                    UUID.fromString(fields[5]),
                    fields[6],
                    Instant.ofEpochSecond(Long.parseLong(fields[7])),
                    Instant.ofEpochSecond(Long.parseLong(fields[8])));
            return new DecodedTicket(data, signature);
        } catch (IllegalArgumentException | DateTimeException exception) {
            throw invalid("Ticket code is malformed");
        }
    }

    private BusinessException invalid(String message) {
        return new BusinessException(ErrorCode.TICKET_INVALID, message);
    }

    public record DecodedTicket(TicketQrData data, String signature) {
    }
}
