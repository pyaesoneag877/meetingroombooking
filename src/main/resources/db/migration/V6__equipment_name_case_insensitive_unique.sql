ALTER TABLE meeting_room_equipments DROP CONSTRAINT uq_equipment_name_per_room;

CREATE UNIQUE INDEX uq_equipment_name_per_room
    ON meeting_room_equipments (meeting_room_id, lower(equipment_name));