INSERT INTO branch_working_hours
    (organization_id, branch_id, day_of_week, open_time, close_time, is_closed)
SELECT b.organization_id, b.id, d.day_of_week, d.open_time, d.close_time, d.is_closed
FROM branch b
CROSS JOIN (VALUES
    ('MONDAY',    TIME '09:00', TIME '18:00', FALSE),
    ('TUESDAY',   TIME '09:00', TIME '18:00', FALSE),
    ('WEDNESDAY', TIME '09:00', TIME '18:00', FALSE),
    ('THURSDAY',  TIME '09:00', TIME '18:00', FALSE),
    ('FRIDAY',    TIME '09:00', TIME '18:00', FALSE),
    ('SATURDAY',  NULL::time,   NULL::time,   TRUE),
    ('SUNDAY',    NULL::time,   NULL::time,   TRUE)
) AS d(day_of_week, open_time, close_time, is_closed)
WHERE NOT EXISTS (
    SELECT 1 FROM branch_working_hours w WHERE w.branch_id = b.id
);