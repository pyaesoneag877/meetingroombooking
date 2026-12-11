ALTER TABLE branch DROP CONSTRAINT uq_branch_name_per_org;

CREATE UNIQUE INDEX uq_branch_name_per_org
    ON branch (organization_id, lower(branch_name));