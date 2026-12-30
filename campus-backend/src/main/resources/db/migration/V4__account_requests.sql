CREATE TABLE account_requests (
    id uuid PRIMARY KEY,
    name varchar(120) NOT NULL,
    email varchar(254) NOT NULL CHECK (email = lower(trim(email))),
    employee_id varchar(64),
    department varchar(40),
    designation varchar(120) NOT NULL,
    reason varchar(1500) NOT NULL,
    status varchar(12) NOT NULL DEFAULT 'PENDING'
        CHECK (status IN ('PENDING','APPROVED','REJECTED','CANCELLED')),
    -- NULL permits multiple historical decisions while TRUE reserves one pending slot per email.
    pending_slot boolean DEFAULT true,
    CHECK ((status='PENDING' AND pending_slot IS TRUE) OR (status<>'PENDING' AND pending_slot IS NULL)),
    assigned_role varchar(32) CHECK (assigned_role IN ('STAFF','MAINTENANCE_STAFF','DEPARTMENT_STAFF','ADMIN')),
    assigned_department varchar(40),
    department_kind varchar(16) NOT NULL DEFAULT 'OPERATIONAL' CHECK (department_kind = 'OPERATIONAL'),
    FOREIGN KEY (department_kind, department) REFERENCES campus_departments(kind, code),
    FOREIGN KEY (department_kind, assigned_department) REFERENCES campus_departments(kind, code),
    invitation_id uuid UNIQUE REFERENCES invitations(id),
    reviewed_by uuid REFERENCES campus_users(id),
    rejection_reason varchar(500),
    created_at timestamp with time zone NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at timestamp with time zone NOT NULL DEFAULT CURRENT_TIMESTAMP,
    reviewed_at timestamp with time zone,
    CHECK ((status = 'PENDING' AND reviewed_by IS NULL AND reviewed_at IS NULL)
        OR (status <> 'PENDING' AND reviewed_by IS NOT NULL AND reviewed_at IS NOT NULL)),
    CHECK ((status = 'APPROVED' AND assigned_role IS NOT NULL AND assigned_department IS NOT NULL AND invitation_id IS NOT NULL)
        OR (status <> 'APPROVED' AND assigned_role IS NULL AND assigned_department IS NULL AND invitation_id IS NULL)),
    CHECK ((status = 'REJECTED') = (rejection_reason IS NOT NULL))
);
CREATE UNIQUE INDEX account_request_pending ON account_requests(email, pending_slot);
CREATE INDEX account_request_queue ON account_requests(status, created_at DESC);
CREATE INDEX account_request_reviewer ON account_requests(reviewed_by);

ALTER TABLE invitations ADD COLUMN delivery_status varchar(16)
    CHECK (delivery_status IN ('PENDING','SENT'));
