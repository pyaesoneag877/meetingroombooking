-- lets (branch_id, organization_id) be referenced as one key, so a row can never
-- point at a branch that belongs to another organization
ALTER TABLE branch
    ADD CONSTRAINT uq_branch_id_organization UNIQUE (id, organization_id);

CREATE TABLE branch_working_hours (
                                      id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
                                      organization_id UUID        NOT NULL,
                                      branch_id       UUID        NOT NULL,
                                      day_of_week     VARCHAR(10) NOT NULL,
                                      open_time       TIME,
                                      close_time      TIME,
                                      is_closed       BOOLEAN     NOT NULL DEFAULT FALSE,
                                      created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
                                      updated_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
                                      CONSTRAINT fk_working_hours_branch_org
                                          FOREIGN KEY (branch_id, organization_id)
                                              REFERENCES branch (id, organization_id) ON DELETE CASCADE,
                                      CONSTRAINT uq_working_hours_branch_day UNIQUE (branch_id, day_of_week),
                                      CONSTRAINT ck_working_hours_day CHECK (day_of_week IN (
                                                                                             'MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY', 'SATURDAY', 'SUNDAY')),
                                      CONSTRAINT ck_working_hours_times CHECK (
                                          (is_closed AND open_time IS NULL AND close_time IS NULL)
                                              OR (NOT is_closed AND open_time IS NOT NULL AND close_time IS NOT NULL
                                              AND close_time > open_time))
);

CREATE INDEX idx_working_hours_organization ON branch_working_hours (organization_id);