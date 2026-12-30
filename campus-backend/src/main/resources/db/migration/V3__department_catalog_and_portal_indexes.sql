-- Existing department strings participate in portal authorization. Preserve them verbatim.
CREATE TABLE campus_departments (
    kind varchar(16) NOT NULL CHECK (kind IN ('ACADEMIC', 'OPERATIONAL')),
    code varchar(40) NOT NULL,
    display_name varchar(120) NOT NULL,
    display_order smallint NOT NULL CHECK (display_order > 0),
    PRIMARY KEY (kind, code),
    UNIQUE (kind, display_name),
    UNIQUE (kind, display_order)
);

INSERT INTO campus_departments (kind, code, display_name, display_order) VALUES
    ('ACADEMIC', 'CSE', 'Computer Science & Engineering', 1),
    ('ACADEMIC', 'IT', 'Information Technology', 2),
    ('ACADEMIC', 'CSE_ALLIED', 'CSE-Allied', 3),
    ('ACADEMIC', 'ECE', 'Electronics and Communication Engineering', 4),
    ('ACADEMIC', 'MECH', 'Mechanical Engineering', 5),
    ('ACADEMIC', 'CIVIL', 'Civil Engineering', 6),
    ('ACADEMIC', 'SCIENCE_HUMANITIES', 'Science-and-Humanities', 7),
    ('ACADEMIC', 'MANAGEMENT_STUDIES', 'Management Studies', 8),
    ('OPERATIONAL', 'ELECTRICAL_DEPT', 'Electrical Department', 1),
    ('OPERATIONAL', 'CIVIL_MAINTENANCE', 'Civil & Maintenance', 2),
    ('OPERATIONAL', 'IT_SERVICES', 'IT Services & Networking', 3),
    ('OPERATIONAL', 'HOUSEKEEPING', 'Housekeeping & Cleanliness', 4),
    ('OPERATIONAL', 'SECURITY', 'Campus Security', 5),
    ('OPERATIONAL', 'ADMIN_OFFICE', 'Administrative Office', 6);

CREATE INDEX evidence_owner_idx ON campus_evidence(owner_id);
CREATE INDEX evidence_complaint_idx ON campus_evidence(complaint_id);
CREATE INDEX notification_complaint_idx ON campus_notifications(complaint_id);
