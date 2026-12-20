ALTER TABLE notifications
    ADD COLUMN recipient_name VARCHAR(150),
    ADD COLUMN attempts       INTEGER NOT NULL DEFAULT 0,
    ADD COLUMN last_error     VARCHAR(500);

-- the dispatcher only ever looks at the emails that still have to be sent
CREATE INDEX idx_notifications_email_due ON notifications (created_at)
    WHERE channel = 'EMAIL' AND notification_status IN ('PENDING', 'FAILED');