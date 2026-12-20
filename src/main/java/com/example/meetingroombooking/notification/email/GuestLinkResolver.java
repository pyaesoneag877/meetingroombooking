package com.example.meetingroombooking.notification.email;

import com.example.meetingroombooking.notification.entity.Notification;

/** Finds the link an outside guest can use to answer an invitation; null when there is none. */
public interface GuestLinkResolver {

    String linkFor(Notification notification);
}