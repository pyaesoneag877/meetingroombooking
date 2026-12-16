-- files that could not be deleted from the image storage, retried by a scheduled job
CREATE TABLE pending_file_deletions (
                                        id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
                                        storage_key VARCHAR(255) NOT NULL,
                                        attempts    INTEGER      NOT NULL DEFAULT 0,
                                        last_error  VARCHAR(500),
                                        created_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
                                        updated_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
                                        CONSTRAINT uq_pending_file_deletions_key UNIQUE (storage_key),
                                        CONSTRAINT ck_pending_file_deletions_attempts CHECK (attempts >= 0)
);

CREATE INDEX idx_pending_file_deletions_due ON pending_file_deletions (attempts, created_at);

-- the maintenance jobs scan these two small slices of the booking table every minute
CREATE INDEX idx_booking_confirmed_end ON booking (end_time) WHERE booking_status = 'CONFIRMED';
CREATE INDEX idx_booking_pending_start ON booking (start_time) WHERE booking_status = 'PENDING';

CREATE INDEX idx_refresh_tokens_expires ON refresh_tokens (expires_at);