ALTER TABLE notifications DROP CONSTRAINT ck_notification_type;

ALTER TABLE notifications ADD CONSTRAINT ck_notification_type CHECK (notification_type IN (
                                                                                           'BOOKING_CREATED', 'BOOKING_CONFIRMED', 'BOOKING_CANCELLED',
                                                                                           'BOOKING_REMINDER', 'BOOKING_UPDATED', 'PARTICIPANT_INVITED', 'PARTICIPANT_RESPONDED'));