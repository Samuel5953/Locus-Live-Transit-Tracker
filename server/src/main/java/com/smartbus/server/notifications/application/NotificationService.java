package com.smartbus.server.notifications.application;

import com.smartbus.common.error.BusinessException;
import com.smartbus.common.error.ErrorCode;
import com.smartbus.server.notifications.api.dto.NotificationResponse;
import com.smartbus.server.notifications.domain.Notification;
import com.smartbus.server.notifications.infrastructure.NotificationRepository;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class NotificationService {

    private final NotificationRepository notificationRepository;

    public NotificationService(NotificationRepository notificationRepository) {
        this.notificationRepository = notificationRepository;
    }

    @Transactional
    public NotificationResponse create(
            UUID userId,
            UUID tripId,
            String type,
            String title,
            String body,
            Map<String, Object> data) {
        Notification notification = new Notification();
        notification.setUserId(userId);
        notification.setTripId(tripId);
        notification.setType(type);
        notification.setTitle(title);
        notification.setBody(body);
        notification.setData(data == null ? Map.of() : data);
        notification.setChannel("IN_APP");
        notification.setCreatedAt(Instant.now());
        return toResponse(notificationRepository.save(notification));
    }

    @Transactional(readOnly = true)
    public List<NotificationResponse> list(UUID userId, boolean unreadOnly) {
        List<Notification> notifications = unreadOnly
                ? notificationRepository.findAllByUserIdAndReadAtIsNullOrderByCreatedAtDesc(userId)
                : notificationRepository.findAllByUserIdOrderByCreatedAtDesc(userId);
        return notifications.stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public long unreadCount(UUID userId) {
        return notificationRepository.countByUserIdAndReadAtIsNull(userId);
    }

    @Transactional
    public NotificationResponse markRead(UUID userId, UUID notificationId) {
        Notification notification = notificationRepository.findByIdAndUserId(notificationId, userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Notification not found"));
        if (notification.getReadAt() == null) {
            notification.setReadAt(Instant.now());
            notificationRepository.save(notification);
        }
        return toResponse(notification);
    }

    @Transactional
    public int markAllRead(UUID userId) {
        List<Notification> unread = notificationRepository
                .findAllByUserIdAndReadAtIsNullOrderByCreatedAtDesc(userId);
        Instant now = Instant.now();
        unread.forEach(notification -> notification.setReadAt(now));
        notificationRepository.saveAll(unread);
        return unread.size();
    }

    private NotificationResponse toResponse(Notification notification) {
        return new NotificationResponse(
                notification.getId(),
                notification.getTripId(),
                notification.getType(),
                notification.getTitle(),
                notification.getBody(),
                notification.getData(),
                notification.getChannel(),
                notification.getReadAt(),
                notification.getCreatedAt());
    }
}
