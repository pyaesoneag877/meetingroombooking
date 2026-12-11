ALTER TABLE meeting_room DROP CONSTRAINT uq_meeting_room_name_per_branch;

CREATE UNIQUE INDEX uq_meeting_room_name_per_branch
    ON meeting_room (branch_id, lower(room_name));