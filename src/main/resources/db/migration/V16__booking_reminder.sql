ALTER TABLE booking ADD COLUMN reminder_sent_at TIMESTAMPTZ;

-- the reminder job only looks at the confirmed bookings that have not been reminded yet
CREATE INDEX idx_booking_reminder_due ON booking (start_time)
    WHERE booking_status = 'CONFIRMED' AND reminder_sent_at IS NULL;