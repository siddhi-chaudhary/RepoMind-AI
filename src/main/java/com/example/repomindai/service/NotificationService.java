package com.example.repomindai.service;

import com.example.repomindai.entity.Notification;
import com.example.repomindai.repository.NotificationRepository;
import org.springframework.stereotype.Service;

@Service
public class NotificationService {
    private final NotificationRepository notifications;

    public NotificationService(NotificationRepository notifications) {
        this.notifications = notifications;
    }

    public void add(long userId, String message, String link) {
        Notification n = new Notification();
        n.setUserId(userId);
        n.setMessage(message.length() > 500 ? message.substring(0, 500) : message);
        n.setLink(link);
        notifications.save(n);
    }
}
