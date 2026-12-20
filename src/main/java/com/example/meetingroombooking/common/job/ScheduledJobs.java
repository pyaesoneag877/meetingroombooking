package com.example.meetingroombooking.common.job;

import com.example.meetingroombooking.booking.service.BookingMaintenanceService;
import com.example.meetingroombooking.common.storage.FileDeletionService;
import com.example.meetingroombooking.notification.email.EmailDispatchService;
import com.example.meetingroombooking.notification.service.ReminderService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.function.IntSupplier;
import java.util.function.IntUnaryOperator;

/** Only triggers the jobs; the work itself lives in the services so that tests can call it directly. */
@Slf4j
@Component
@ConditionalOnProperty(name = "app.jobs.enabled", havingValue = "true", matchIfMissing = true)
@RequiredArgsConstructor
public class ScheduledJobs {

    private static final int MAX_BATCHES_PER_RUN = 50;
    private static final int FILE_RETRY_BATCH_SIZE = 20;

    private final BookingMaintenanceService bookingMaintenance;
    private final HousekeepingService housekeeping;
    private final FileDeletionService fileDeletion;
    private final EmailDispatchService emailDispatch;
    private final ReminderService reminders;

    @Value("${app.jobs.batch-size:100}")
    private int batchSize;

    @Scheduled(initialDelayString = "${app.jobs.initial-delay:PT30S}",
            fixedDelayString = "${app.jobs.booking-maintenance-interval:PT1M}")
    public void maintainBookings() {
        run("complete finished bookings", () -> drain(bookingMaintenance::completeFinishedBookings));
        run("expire unapproved bookings", () -> drain(bookingMaintenance::expireUnapprovedBookings));
        run("refresh series statuses", bookingMaintenance::refreshSeriesStatuses);
        run("send booking reminders", () -> drain(reminders::sendDueReminders));
    }

    @Scheduled(initialDelayString = "${app.jobs.initial-delay:PT30S}",
            fixedDelayString = "${app.jobs.file-retry-interval:PT10M}")
    public void retryFileDeletions() {
        run("retry file deletions", () -> fileDeletion.retryPending(FILE_RETRY_BATCH_SIZE));
    }

    @Scheduled(cron = "${app.jobs.token-cleanup-cron:0 15 3 * * *}", zone = "UTC")
    public void cleanUpTokens() {
        run("purge expired refresh tokens", housekeeping::purgeExpiredRefreshTokens);
        run("purge read notifications", housekeeping::purgeReadNotifications);
    }

    @Scheduled(initialDelayString = "${app.jobs.initial-delay:PT30S}",
            fixedDelayString = "${app.jobs.email-dispatch-interval:PT30S}")
    public void sendPendingEmails() {
        run("send pending emails", () -> emailDispatch.dispatchPending(batchSize));
    }

    // keeps asking for batches while they come back full, but never forever
    private int drain(IntUnaryOperator step) {
        int total = 0;
        for (int i = 0; i < MAX_BATCHES_PER_RUN; i++) {
            int processed = step.applyAsInt(batchSize);
            total += processed;
            if (processed < batchSize) {
                break;
            }
        }
        return total;
    }

    // one failing job must not stop the others, nor the next run of itself
    private void run(String name, IntSupplier job) {
        try {
            int processed = job.getAsInt();
            if (processed > 0) {
                log.info("Job '{}' processed {} item(s)", name, processed);
            }
        } catch (RuntimeException ex) {
            log.error("Job '{}' failed", name, ex);
        }
    }
}