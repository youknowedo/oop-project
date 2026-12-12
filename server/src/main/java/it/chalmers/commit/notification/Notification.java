package it.chalmers.commit.notification;

public record Notification(
    NotificationType type, String recipientUserId, String subject, String message) {}
