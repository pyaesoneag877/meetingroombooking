package com.example.meetingroombooking.booking.service;

import com.example.meetingroombooking.booking.dto.BookingHistoryResponse;
import com.example.meetingroombooking.booking.entity.Booking;
import com.example.meetingroombooking.booking.entity.BookingStatus;
import com.example.meetingroombooking.booking.entity.BookingStatusHistory;
import com.example.meetingroombooking.booking.repository.BookingStatusHistoryRepository;
import com.example.meetingroombooking.user.entity.User;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class BookingStatusHistoryService {

    private final BookingStatusHistoryRepository repository;

    /** Must run inside the transaction that changes the status, so the two are saved or lost together. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void record(Booking booking, BookingStatus from, BookingStatus to, User changedBy, String reason) {
        BookingStatusHistory entry = new BookingStatusHistory();
        entry.setBooking(booking);
        entry.setFromStatus(from);
        entry.setToStatus(to);
        entry.setChangedBy(changedBy);
        entry.setReason(reason);
        repository.save(entry);
    }

    @Transactional(readOnly = true)
    public List<BookingHistoryResponse> list(UUID bookingId) {
        return repository.findByBookingIdOrderByCreatedAtAsc(bookingId).stream()
                .map(entry -> new BookingHistoryResponse(
                        entry.getFromStatus(),
                        entry.getToStatus(),
                        entry.getChangedBy() != null ? entry.getChangedBy().getId() : null,
                        entry.getChangedBy() != null ? entry.getChangedBy().getName() : null,
                        entry.getReason(),
                        entry.getCreatedAt()))
                .toList();
    }
}