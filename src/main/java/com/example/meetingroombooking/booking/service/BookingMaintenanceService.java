package com.example.meetingroombooking.booking.service;

import com.example.meetingroombooking.booking.entity.Booking;
import com.example.meetingroombooking.booking.entity.BookingStatus;
import com.example.meetingroombooking.booking.event.BookingStatusChangedEvent;
import com.example.meetingroombooking.booking.repository.BookingRepository;
import com.example.meetingroombooking.booking.repository.BookingSeriesRepository;
import com.example.meetingroombooking.common.job.JobLock;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

/** The status changes nobody has to do by hand. Every method handles one batch and says how many it changed. */
@Service
@RequiredArgsConstructor
public class BookingMaintenanceService {

    public static final String COMPLETED_REASON = "Completed automatically";
    public static final String EXPIRED_REASON = "Expired without approval";

    private final BookingRepository bookingRepository;
    private final BookingSeriesRepository seriesRepository;
    private final BookingLifecycleService lifecycleService;
    private final JobLock jobLock;
    private final ApplicationEventPublisher events;

    /** CONFIRMED bookings whose end time has passed become COMPLETED. */
    @Transactional
    public int completeFinishedBookings(int batchSize) {
        if (!jobLock.tryLock(JobLock.COMPLETE_BOOKINGS)) {
            return 0;
        }
        List<Booking> batch = bookingRepository.lockEnded(
                BookingStatus.CONFIRMED, Instant.now(), PageRequest.of(0, batchSize));
        for (Booking booking : batch) {
            lifecycleService.transition(booking, BookingStatus.COMPLETED, null, COMPLETED_REASON);
        }
        return batch.size();
    }

    /** PENDING bookings that reached their start time without being approved are cancelled. */
    @Transactional
    public int expireUnapprovedBookings(int batchSize) {
        if (!jobLock.tryLock(JobLock.EXPIRE_BOOKINGS)) {
            return 0;
        }
        List<Booking> batch = bookingRepository.lockStarted(
                BookingStatus.PENDING, Instant.now(), PageRequest.of(0, batchSize));
        for (Booking booking : batch) {
            lifecycleService.transition(booking, BookingStatus.CANCELLED, null, EXPIRED_REASON);
            if (booking.getBookingSeries() != null) {
                // like any occurrence that is cancelled on its own, it has left the pattern of its series
                booking.setSeriesException(true);
            }
            events.publishEvent(new BookingStatusChangedEvent(
                    booking.getId(), null, BookingStatus.PENDING, BookingStatus.CANCELLED, EXPIRED_REASON));
        }
        return batch.size();
    }

    /** A series with no open occurrence left is finished: COMPLETED, or CANCELLED if nothing ever took place. */
    @Transactional
    public int refreshSeriesStatuses() {
        if (!jobLock.tryLock(JobLock.SERIES_STATUS)) {
            return 0;
        }
        Instant now = Instant.now();
        int completed = seriesRepository.markFinished(
                BookingStatus.COMPLETED, BookingStatus.OCCUPYING, BookingStatus.HAPPENED, now);
        int abandoned = seriesRepository.markAbandoned(
                BookingStatus.CANCELLED, BookingStatus.OCCUPYING, BookingStatus.HAPPENED, now);
        return completed + abandoned;
    }
}