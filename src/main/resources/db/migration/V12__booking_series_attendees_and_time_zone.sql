ALTER TABLE booking_series
    ADD COLUMN attendee_count INTEGER     NOT NULL DEFAULT 1,
    ADD COLUMN time_zone      VARCHAR(60) NOT NULL DEFAULT 'UTC';

ALTER TABLE booking_series
    ADD CONSTRAINT ck_series_attendee CHECK (attendee_count >= 1);