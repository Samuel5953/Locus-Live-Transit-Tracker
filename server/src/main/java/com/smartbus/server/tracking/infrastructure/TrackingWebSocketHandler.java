package com.smartbus.server.tracking.infrastructure;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartbus.common.domain.Role;
import com.smartbus.server.identity.infrastructure.BusOperatorRepository;
import com.smartbus.server.identity.infrastructure.DriverRepository;
import com.smartbus.server.tracking.api.dto.LiveTripResponse;
import java.io.IOException;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

@Component
public class TrackingWebSocketHandler extends TextWebSocketHandler {

    private static final Logger log = LoggerFactory.getLogger(TrackingWebSocketHandler.class);

    private final Set<WebSocketSession> sessions = ConcurrentHashMap.newKeySet();
    private final ObjectMapper objectMapper;
    private final BusOperatorRepository busOperatorRepository;
    private final DriverRepository driverRepository;

    public TrackingWebSocketHandler(
            ObjectMapper objectMapper,
            BusOperatorRepository busOperatorRepository,
            DriverRepository driverRepository) {
        this.objectMapper = objectMapper;
        this.busOperatorRepository = busOperatorRepository;
        this.driverRepository = driverRepository;
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession session) {
        sessions.add(session);
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        sessions.remove(session);
    }

    public void broadcast(LiveTripResponse update) {
        String payload;
        try {
            payload = objectMapper.writeValueAsString(Map.of("type", "tracking.update", "data", update));
        } catch (JsonProcessingException exception) {
            log.error("Could not serialize tracking update", exception);
            return;
        }

        for (WebSocketSession session : sessions) {
            if (!session.isOpen()) {
                sessions.remove(session);
                continue;
            }
            if (!canSee(session, update)) {
                continue;
            }
            try {
                synchronized (session) {
                    session.sendMessage(new TextMessage(payload));
                }
            } catch (IOException exception) {
                sessions.remove(session);
                log.debug("Removed failed tracking session", exception);
            }
        }
    }

    private boolean canSee(WebSocketSession session, LiveTripResponse update) {
        Object roleValue = session.getAttributes().get("role");
        Object userValue = session.getAttributes().get("userId");
        if (!(roleValue instanceof Role role) || !(userValue instanceof UUID userId)) {
            return false;
        }
        if (role == Role.OPERATOR) {
            return busOperatorRepository.findByUserId(userId)
                    .filter(operator -> "VERIFIED".equals(operator.getStatus()))
                    .map(operator -> operator.getId().equals(update.operatorId()))
                    .orElse(false);
        }
        if (role == Role.DRIVER) {
            return driverRepository.findByUserId(userId)
                    .map(driver -> driver.getId().equals(update.driverId()))
                    .orElse(false);
        }
        return true;
    }
}
