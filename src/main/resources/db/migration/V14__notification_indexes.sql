-- the bell icon asks for the unread count and the newest notifications all the time
CREATE INDEX idx_notifications_user_created ON notifications (user_id, created_at DESC);

CREATE INDEX idx_notifications_user_unread
    ON notifications (user_id, created_at DESC)
    WHERE read_at IS NULL AND channel = 'IN_APP';

-- the retention job looks for old read notifications
CREATE INDEX idx_notifications_read_cleanup ON notifications (read_at) WHERE read_at IS NOT NULL;