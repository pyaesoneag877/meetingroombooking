CREATE TABLE booking_status_history (
                                        id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
                                        booking_id  UUID        NOT NULL REFERENCES booking (id) ON DELETE CASCADE,
                                        from_status VARCHAR(20),
                                        to_status   VARCHAR(20) NOT NULL,
                                        changed_by  UUID        REFERENCES users (id),
                                        reason      TEXT,
                                        created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
                                        updated_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
                                        CONSTRAINT ck_status_history_from CHECK (from_status IS NULL OR from_status IN
                                                                                                        ('PENDING', 'NO_SHOW', 'CONFIRMED', 'CANCELLED', 'COMPLETED')),
                                        CONSTRAINT ck_status_history_to CHECK (to_status IN
                                                                               ('PENDING', 'NO_SHOW', 'CONFIRMED', 'CANCELLED', 'COMPLETED'))
);

CREATE INDEX idx_status_history_booking ON booking_status_history (booking_id, created_at);