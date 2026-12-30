# CampusFix+ relational model

Based on V1–V8. Lines show enforced foreign keys, including the optional unique invitation link. See [table details](SCHEMA_OVERVIEW.md) for optional text fields and remaining constraints.

```mermaid
erDiagram
    campus_users ||--o{ auth_sessions : opens
    auth_sessions ||--o{ refresh_tokens : rotates
    campus_users ||--o{ password_resets : requests
    campus_users ||--o{ campus_complaints : reports
    campus_users |o--o{ campus_complaints : assigned
    campus_users ||--o{ campus_evidence : owns
    campus_complaints |o--o{ campus_evidence : attaches
    campus_users ||--o{ campus_notifications : receives
    campus_complaints ||--o{ campus_notifications : generates
    campus_users |o--o{ account_requests : reviews
    invitations |o--o| account_requests : activates
    campus_departments |o--o{ account_requests : requested
    campus_departments |o--o{ account_requests : assigned
    campus_users |o--o{ predict_lite_state : reviews
    campus_users ||--o{ complaint_support : supports
    campus_complaints ||--o{ complaint_support : receives
    campus_users |o--o{ duplicate_reviews : decides
    campus_complaints ||--o{ duplicate_reviews : candidate
    campus_complaints ||--o{ duplicate_reviews : incoming
    campus_complaints |o--o{ duplicate_reviews : canonical
    campus_complaints |o--o| duplicate_reviews : child
    complaint_support {
        varchar complaint_id PK,FK
        uuid student_id PK,FK
        timestamptz supported_at
    }
    duplicate_reviews {
        uuid id PK
        varchar original_id FK
        varchar incoming_id FK
        varchar canonical_id FK
        varchar child_id FK,UK
        uuid reviewer FK
        varchar state
        smallint score
    }
    predict_lite_state {
        varchar group_id PK
        varchar observed_risk
        boolean observed_recurring
        timestamptz observed_at
        varchar review_version
        varchar review_status
        uuid reviewed_by FK
        timestamptz reviewed_at
        varchar reason
        timestamptz created_at
    }
    account_requests {
        uuid id PK
        varchar email
        varchar status
        varchar requested_type
        varchar assigned_role
        varchar department_kind FK
        varchar department FK
        varchar assigned_department FK
        uuid invitation_id FK,UK
        uuid reviewed_by FK
    }
    campus_users {
        uuid id PK
        varchar email UK
        varchar role
        varchar department
    }
    auth_sessions {
        uuid id PK
        uuid user_id FK
    }
    refresh_tokens {
        varchar digest PK
        uuid session_id FK
    }
    password_resets {
        varchar digest PK
        uuid user_id FK
    }
    invitations {
        uuid id PK
        varchar digest UK
        varchar delivery_status
        varchar department
    }
    auth_audit {
        uuid id PK
        uuid actor_id
    }
    campus_complaints {
        varchar id PK
        uuid reporter FK
        uuid assignee FK
        varchar department
        uuid submission_key
        varchar duplicate_mode
        text body
    }
    campus_evidence {
        uuid id PK
        varchar original_sha256
        varchar difference_hash
        uuid owner_id FK
        varchar complaint_id FK
    }
    campus_notifications {
        uuid id PK
        uuid recipient_id FK
        varchar complaint_id FK
    }
    campus_departments {
        varchar kind PK
        varchar code PK
        varchar display_name
        smallint display_order
    }
```

V8 derives effective_support from complaint_support and confirmed links. V7 checks structured location fields inside campus_complaints.body. Locations and possible duplicate warnings add no foreign keys. V6 adds reviewer references and a date index on campus_complaints. Group membership is computed at query time. V5 adds the requested account type without changing foreign keys. Only an approval sets the assigned role. Invitations precede accounts. Audit actor identifiers are historical snapshots. The catalog supplies selection values without changing existing department references. Update this diagram with every relationship change.
