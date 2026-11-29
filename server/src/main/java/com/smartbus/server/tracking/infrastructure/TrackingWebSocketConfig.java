package com.smartbus.server.tracking.infrastructure;

import java.util.Arrays;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;

@Configuration
@EnableWebSocket
public class TrackingWebSocketConfig implements WebSocketConfigurer {

    private final TrackingWebSocketHandler handler;
    private final JwtHandshakeInterceptor handshakeInterceptor;
    private final String allowedOrigins;

    public TrackingWebSocketConfig(
            TrackingWebSocketHandler handler,
            JwtHandshakeInterceptor handshakeInterceptor,
            @Value("${security.cors.allowed-origins}") String allowedOrigins) {
        this.handler = handler;
        this.handshakeInterceptor = handshakeInterceptor;
        this.allowedOrigins = allowedOrigins;
    }

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        String[] origins = Arrays.stream(allowedOrigins.split(","))
                .map(String::trim)
                .filter(origin -> !origin.isEmpty())
                .toArray(String[]::new);
        registry.addHandler(handler, "/ws/tracking")
                .addInterceptors(handshakeInterceptor)
                .setAllowedOriginPatterns(origins);
    }
}
