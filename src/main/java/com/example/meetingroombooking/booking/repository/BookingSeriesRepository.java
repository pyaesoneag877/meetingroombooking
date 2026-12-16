package com.example.meetingroombooking.booking.repository;

import com.example.meetingroombooking.booking.entity.BookingSeries;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface BookingSeriesRepository extends JpaRepository<BookingSeries, UUID> {

    Optional<BookingSeries> findByIdAndMeetingRoomBranchOrganizationId(UUID id, UUID organizationId);
}