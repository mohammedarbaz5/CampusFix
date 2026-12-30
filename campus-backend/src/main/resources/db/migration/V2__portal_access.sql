-- CampusFix portal records are owned by the same accounts as the Java sessions.
CREATE TABLE campus_complaints (
    id varchar(48) PRIMARY KEY,
    reporter uuid NOT NULL REFERENCES campus_users(id),
    assignee uuid REFERENCES campus_users(id),
    department varchar(120),
    body text NOT NULL,
    created_at timestamp with time zone NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX complaint_reporter ON campus_complaints(reporter);
CREATE INDEX complaint_assignee ON campus_complaints(assignee);
CREATE INDEX complaint_department ON campus_complaints(department);
CREATE TABLE campus_evidence (
    id uuid PRIMARY KEY,
    owner_id uuid NOT NULL REFERENCES campus_users(id),
    complaint_id varchar(48) REFERENCES campus_complaints(id),
    filename varchar(255) NOT NULL,
    media_type varchar(50) NOT NULL,
    content bytea NOT NULL,
    created_at timestamp with time zone NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE TABLE campus_notifications (
    id uuid PRIMARY KEY,
    recipient_id uuid NOT NULL REFERENCES campus_users(id) ON DELETE CASCADE,
    complaint_id varchar(48) NOT NULL REFERENCES campus_complaints(id),
    title varchar(160) NOT NULL,
    message varchar(255) NOT NULL,
    is_read boolean NOT NULL DEFAULT false,
    created_at timestamp with time zone NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX notification_recipient ON campus_notifications(recipient_id, created_at);
