CREATE TABLE campus_users (
    id uuid PRIMARY KEY,
    email varchar(254) NOT NULL UNIQUE CHECK (email = lower(email)),
    password_hash varchar(100),
    google_subject varchar(255) UNIQUE,
    name varchar(120) NOT NULL,
    role varchar(32) NOT NULL CHECK (role IN ('STUDENT','STAFF','MAINTENANCE_STAFF','DEPARTMENT_STAFF','ADMIN','SUPER_ADMIN')),
    active boolean NOT NULL DEFAULT true,
    department varchar(120),
    roll_number varchar(64) UNIQUE,
    employee_id varchar(64) UNIQUE,
    designation varchar(120),
    program varchar(120),
    academic_year varchar(40),
    section varchar(40),
    semester varchar(40),
    phone varchar(32),
    created_at timestamp with time zone NOT NULL,
    CHECK (password_hash IS NOT NULL OR google_subject IS NOT NULL)
);

CREATE TABLE auth_sessions (
    id uuid PRIMARY KEY,
    user_id uuid NOT NULL REFERENCES campus_users(id) ON DELETE CASCADE,
    expires_at timestamp with time zone NOT NULL,
    revoked boolean NOT NULL DEFAULT false
);
CREATE INDEX auth_session_user_idx ON auth_sessions(user_id);
CREATE TABLE refresh_tokens (
    digest varchar(64) PRIMARY KEY,
    session_id uuid NOT NULL REFERENCES auth_sessions(id) ON DELETE CASCADE,
    used boolean NOT NULL DEFAULT false
);
CREATE INDEX refresh_session ON refresh_tokens(session_id);

CREATE TABLE password_resets (
    digest varchar(64) PRIMARY KEY,
    user_id uuid NOT NULL REFERENCES campus_users(id) ON DELETE CASCADE,
    expires_at timestamp with time zone NOT NULL
);
CREATE INDEX reset_user ON password_resets(user_id);
CREATE TABLE invitations (
    id uuid PRIMARY KEY,
    digest varchar(64) UNIQUE NOT NULL,
    email varchar(254) NOT NULL,
    name varchar(120) NOT NULL,
    role varchar(32) NOT NULL,
    department varchar(120),
    employee_id varchar(64),
    designation varchar(120),
    phone varchar(32),
    status varchar(16) NOT NULL,
    created_at timestamp with time zone NOT NULL,
    expires_at timestamp with time zone NOT NULL
);
CREATE TABLE auth_audit (
    id uuid PRIMARY KEY,
    actor_id uuid,
    actor_name varchar(120),
    actor_role varchar(32),
    action varchar(64) NOT NULL,
    target_email varchar(254),
    details varchar(255),
    created_at timestamp with time zone NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX audit_time ON auth_audit(created_at);
