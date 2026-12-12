package com.example.meetingroombooking.room.repository;

import java.util.UUID;

public interface RoomImageProjection {

    UUID getRoomId();

    String getUrl();
}