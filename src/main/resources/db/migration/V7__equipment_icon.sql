DROP TABLE equipments_images;

ALTER TABLE meeting_room_equipments
    ADD COLUMN icon VARCHAR(50) NOT NULL DEFAULT 'package';