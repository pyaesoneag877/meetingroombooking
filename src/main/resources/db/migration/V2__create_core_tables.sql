-- =====================================================
-- organization
-- =====================================================
CREATE TABLE organization (
                              id                UUID PRIMARY KEY DEFAULT gen_random_uuid(),
                              resource_type     VARCHAR(30)  NOT NULL,
                              organization_name VARCHAR(150) NOT NULL,
                              slug              VARCHAR(100) NOT NULL,
                              time_zone         VARCHAR(60)  NOT NULL DEFAULT 'UTC',
                              status            VARCHAR(20)  NOT NULL DEFAULT 'ACTIVE',
                              created_at        TIMESTAMPTZ  NOT NULL DEFAULT now(),
                              updated_at        TIMESTAMPTZ  NOT NULL DEFAULT now(),
                              CONSTRAINT uq_organization_slug UNIQUE (slug),
                              CONSTRAINT ck_organization_resource_type
                                  CHECK (resource_type IN ('MEETING_ROOM', 'CLINIC', 'HOTEL')),
                              CONSTRAINT ck_organization_status
                                  CHECK (status IN ('ACTIVE', 'INACTIVE'))
);

-- =====================================================
-- branch
-- =====================================================
CREATE TABLE branch (
                        id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
                        branch_name     VARCHAR(150) NOT NULL,
                        organization_id UUID         NOT NULL REFERENCES organization (id),
                        status          VARCHAR(20)  NOT NULL DEFAULT 'ACTIVE',
                        created_at      TIMESTAMPTZ  NOT NULL DEFAULT now(),
                        updated_at      TIMESTAMPTZ  NOT NULL DEFAULT now(),
                        CONSTRAINT uq_branch_name_per_org UNIQUE (organization_id, branch_name),
                        CONSTRAINT ck_branch_status CHECK (status IN ('ACTIVE', 'INACTIVE'))
);

CREATE INDEX idx_branch_organization ON branch (organization_id);

-- =====================================================
-- users
-- =====================================================
CREATE TABLE users (
                       id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
                       organization_id UUID         NOT NULL REFERENCES organization (id),
                       branch_id       UUID         REFERENCES branch (id),
                       name            VARCHAR(150) NOT NULL,
                       email           VARCHAR(255) NOT NULL,
                       password_hash   VARCHAR(255) NOT NULL,
                       role            VARCHAR(20)  NOT NULL,
                       status          VARCHAR(20)  NOT NULL DEFAULT 'ACTIVE',
                       created_at      TIMESTAMPTZ  NOT NULL DEFAULT now(),
                       updated_at      TIMESTAMPTZ  NOT NULL DEFAULT now(),
                       CONSTRAINT ck_users_role CHECK (role IN ('OWNER', 'ADMIN', 'STAFF', 'CUSTOMER')),
                       CONSTRAINT ck_users_status CHECK (status IN ('ACTIVE', 'INACTIVE'))
);

-- email is unique inside one organization (case-insensitive)
CREATE UNIQUE INDEX uq_users_org_email ON users (organization_id, lower(email));
CREATE INDEX idx_users_branch ON users (branch_id);

-- =====================================================
-- meeting_room
-- =====================================================
CREATE TABLE meeting_room (
                              id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
                              room_name   VARCHAR(150) NOT NULL,
                              branch_id   UUID         NOT NULL REFERENCES branch (id),
                              location    VARCHAR(255),
                              capacity    INTEGER      NOT NULL,
                              description TEXT,
                              status      VARCHAR(20)  NOT NULL DEFAULT 'ACTIVE',
                              created_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
                              updated_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
                              CONSTRAINT uq_meeting_room_name_per_branch UNIQUE (branch_id, room_name),
                              CONSTRAINT ck_meeting_room_capacity CHECK (capacity > 0),
                              CONSTRAINT ck_meeting_room_status CHECK (status IN ('ACTIVE', 'INACTIVE'))
);

CREATE INDEX idx_meeting_room_branch ON meeting_room (branch_id);

-- =====================================================
-- meeting_room_images
-- =====================================================
CREATE TABLE meeting_room_images (
                                     id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
                                     meeting_room_id UUID         NOT NULL REFERENCES meeting_room (id) ON DELETE CASCADE,
                                     is_primary      BOOLEAN      NOT NULL DEFAULT FALSE,
                                     image_url       VARCHAR(500) NOT NULL,
                                     sort_order      INTEGER      NOT NULL DEFAULT 0,
                                     created_at      TIMESTAMPTZ  NOT NULL DEFAULT now(),
                                     updated_at      TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE INDEX idx_meeting_room_images_room ON meeting_room_images (meeting_room_id);
-- only one primary image per room
CREATE UNIQUE INDEX uq_meeting_room_primary_image
    ON meeting_room_images (meeting_room_id) WHERE is_primary;

-- =====================================================
-- meeting_room_equipments
-- =====================================================
CREATE TABLE meeting_room_equipments (
                                         id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
                                         meeting_room_id UUID         NOT NULL REFERENCES meeting_room (id),
                                         equipment_name  VARCHAR(150) NOT NULL,
                                         quantity        INTEGER      NOT NULL DEFAULT 1,
                                         status          VARCHAR(20)  NOT NULL DEFAULT 'ACTIVE',
                                         created_at      TIMESTAMPTZ  NOT NULL DEFAULT now(),
                                         updated_at      TIMESTAMPTZ  NOT NULL DEFAULT now(),
                                         CONSTRAINT uq_equipment_name_per_room UNIQUE (meeting_room_id, equipment_name),
                                         CONSTRAINT ck_equipment_quantity CHECK (quantity >= 0),
                                         CONSTRAINT ck_equipment_status CHECK (status IN ('ACTIVE', 'INACTIVE'))
);

CREATE INDEX idx_equipments_room ON meeting_room_equipments (meeting_room_id);

-- =====================================================
-- equipments_images
-- =====================================================
CREATE TABLE equipments_images (
                                   id                         UUID PRIMARY KEY DEFAULT gen_random_uuid(),
                                   meeting_room_equipment_id  UUID         NOT NULL
                                       REFERENCES meeting_room_equipments (id) ON DELETE CASCADE,
                                   image_url                  VARCHAR(500) NOT NULL,
                                   created_at                 TIMESTAMPTZ  NOT NULL DEFAULT now(),
                                   updated_at                 TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE INDEX idx_equipments_images_equipment ON equipments_images (meeting_room_equipment_id);

-- =====================================================
-- booking_series (recurring bookings)
-- =====================================================
CREATE TABLE booking_series (
                                id                UUID PRIMARY KEY DEFAULT gen_random_uuid(),
                                meeting_room_id   UUID         NOT NULL REFERENCES meeting_room (id),
                                user_id           UUID         NOT NULL REFERENCES users (id),
                                title             VARCHAR(200) NOT NULL,
                                purpose           TEXT,
                                start_time_of_day TIME         NOT NULL,
                                end_time_of_day   TIME         NOT NULL,
                                series_start_date DATE         NOT NULL,
                                series_end_date   DATE         NOT NULL,
                                frequency         VARCHAR(20)  NOT NULL,
                                interval_count    INTEGER      NOT NULL DEFAULT 1,
                                days_of_week      VARCHAR(80),
                                booking_status    VARCHAR(20)  NOT NULL DEFAULT 'PENDING',
                                created_at        TIMESTAMPTZ  NOT NULL DEFAULT now(),
                                updated_at        TIMESTAMPTZ  NOT NULL DEFAULT now(),
                                CONSTRAINT ck_series_time CHECK (end_time_of_day > start_time_of_day),
                                CONSTRAINT ck_series_dates CHECK (series_end_date >= series_start_date),
                                CONSTRAINT ck_series_interval CHECK (interval_count >= 1),
                                CONSTRAINT ck_series_frequency CHECK (frequency IN ('DAILY', 'WEEKLY', 'MONTHLY')),
                                CONSTRAINT ck_series_status CHECK (
                                    booking_status IN ('PENDING', 'NO_SHOW', 'CONFIRMED', 'CANCELLED', 'COMPLETED'))
);

CREATE INDEX idx_booking_series_room ON booking_series (meeting_room_id);
CREATE INDEX idx_booking_series_user ON booking_series (user_id);

-- =====================================================
-- booking
-- =====================================================
CREATE TABLE booking (
                         id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
                         meeting_room_id     UUID         NOT NULL REFERENCES meeting_room (id),
                         user_id             UUID         NOT NULL REFERENCES users (id),
                         booking_series_id   UUID         REFERENCES booking_series (id),
                         is_exception        BOOLEAN      NOT NULL DEFAULT FALSE,
                         title               VARCHAR(200) NOT NULL,
                         purpose             TEXT,
                         start_time          TIMESTAMPTZ  NOT NULL,
                         end_time            TIMESTAMPTZ  NOT NULL,
                         attendee_count      INTEGER      NOT NULL DEFAULT 1,
                         booking_status      VARCHAR(20)  NOT NULL DEFAULT 'PENDING',
                         cancellation_reason TEXT,
                         created_at          TIMESTAMPTZ  NOT NULL DEFAULT now(),
                         updated_at          TIMESTAMPTZ  NOT NULL DEFAULT now(),
                         CONSTRAINT ck_booking_time CHECK (end_time > start_time),
                         CONSTRAINT ck_booking_attendee CHECK (attendee_count >= 1),
                         CONSTRAINT ck_booking_status CHECK (
                             booking_status IN ('PENDING', 'NO_SHOW', 'CONFIRMED', 'CANCELLED', 'COMPLETED')),
    -- double-booking protection: a room cannot have two active bookings that overlap
                         CONSTRAINT ex_booking_no_overlap EXCLUDE USING gist (
        meeting_room_id WITH =,
        tstzrange(start_time, end_time, '[)') WITH &&
    ) WHERE (booking_status IN ('PENDING', 'CONFIRMED'))
);

CREATE INDEX idx_booking_room_start ON booking (meeting_room_id, start_time);
CREATE INDEX idx_booking_user ON booking (user_id);
CREATE INDEX idx_booking_series ON booking (booking_series_id);
CREATE INDEX idx_booking_status ON booking (booking_status);

-- =====================================================
-- booking_participants
-- =====================================================
CREATE TABLE booking_participants (
                                      id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
                                      booking_id      UUID         NOT NULL REFERENCES booking (id) ON DELETE CASCADE,
                                      user_id         UUID         REFERENCES users (id),
                                      guest_name      VARCHAR(150),
                                      guest_email     VARCHAR(255),
                                      response_status VARCHAR(20)  NOT NULL DEFAULT 'NOT_RESPONDED',
                                      created_at      TIMESTAMPTZ  NOT NULL DEFAULT now(),
                                      updated_at      TIMESTAMPTZ  NOT NULL DEFAULT now(),
                                      CONSTRAINT ck_participant_who CHECK (user_id IS NOT NULL OR guest_email IS NOT NULL),
                                      CONSTRAINT ck_participant_response CHECK (
                                          response_status IN ('NOT_RESPONDED', 'ACCEPTED', 'DECLINED'))
);

CREATE INDEX idx_participants_booking ON booking_participants (booking_id);
CREATE INDEX idx_participants_user ON booking_participants (user_id);
CREATE UNIQUE INDEX uq_participant_user
    ON booking_participants (booking_id, user_id) WHERE user_id IS NOT NULL;
CREATE UNIQUE INDEX uq_participant_guest_email
    ON booking_participants (booking_id, lower(guest_email)) WHERE guest_email IS NOT NULL;

-- =====================================================
-- booking_equipment (equipment selected for a booking)
-- =====================================================
CREATE TABLE booking_equipment (
                                   id                        UUID PRIMARY KEY DEFAULT gen_random_uuid(),
                                   booking_id                UUID        NOT NULL REFERENCES booking (id) ON DELETE CASCADE,
                                   meeting_room_equipment_id UUID        NOT NULL REFERENCES meeting_room_equipments (id),
                                   quantity                  INTEGER     NOT NULL DEFAULT 1,
                                   created_at                TIMESTAMPTZ NOT NULL DEFAULT now(),
                                   updated_at                TIMESTAMPTZ NOT NULL DEFAULT now(),
                                   CONSTRAINT uq_booking_equipment UNIQUE (booking_id, meeting_room_equipment_id),
                                   CONSTRAINT ck_booking_equipment_qty CHECK (quantity > 0)
);

CREATE INDEX idx_booking_equipment_equipment ON booking_equipment (meeting_room_equipment_id);

-- =====================================================
-- notifications
-- =====================================================
CREATE TABLE notifications (
                               id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
                               user_id             UUID         REFERENCES users (id),
                               recipient_email     VARCHAR(255),
                               booking_id          UUID         REFERENCES booking (id),
                               notification_type   VARCHAR(30)  NOT NULL,
                               channel             VARCHAR(20)  NOT NULL,
                               title               VARCHAR(200) NOT NULL,
                               message             TEXT,
                               notification_status VARCHAR(20)  NOT NULL DEFAULT 'PENDING',
                               sent_at             TIMESTAMPTZ,
                               read_at             TIMESTAMPTZ,
                               created_at          TIMESTAMPTZ  NOT NULL DEFAULT now(),
                               updated_at          TIMESTAMPTZ  NOT NULL DEFAULT now(),
                               CONSTRAINT ck_notification_type CHECK (notification_type IN (
                                                                                            'BOOKING_CREATED', 'BOOKING_CONFIRMED', 'BOOKING_CANCELLED',
                                                                                            'BOOKING_REMINDER', 'BOOKING_UPDATED', 'PARTICIPANT_INVITED')),
                               CONSTRAINT ck_notification_channel CHECK (channel IN ('IN_APP', 'EMAIL', 'SMS')),
                               CONSTRAINT ck_notification_status CHECK (
                                   notification_status IN ('PENDING', 'SENT', 'FAILED', 'READ')),
                               CONSTRAINT ck_notification_recipient CHECK (user_id IS NOT NULL OR recipient_email IS NOT NULL)
);

CREATE INDEX idx_notifications_user_status ON notifications (user_id, notification_status);
CREATE INDEX idx_notifications_booking ON notifications (booking_id);