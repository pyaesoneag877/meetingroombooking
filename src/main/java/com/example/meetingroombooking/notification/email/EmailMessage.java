package com.example.meetingroombooking.notification.email;

public record EmailMessage(String to, String toName, String subject, String text, String html) {
}