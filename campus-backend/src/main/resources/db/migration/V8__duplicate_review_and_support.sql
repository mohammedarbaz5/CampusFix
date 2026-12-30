ALTER TABLE campus_evidence ADD COLUMN original_sha256 varchar(64), ADD COLUMN difference_hash varchar(16);
ALTER TABLE campus_complaints ADD COLUMN submission_key uuid, ADD COLUMN duplicate_mode varchar(80),
    ADD CONSTRAINT complaint_submission_once UNIQUE (reporter, submission_key);

CREATE INDEX complaint_active_place ON campus_complaints (
    ((body::jsonb)->'location'->>'buildingId'), (upper(trim(body::jsonb->>'category'))), created_at DESC
) WHERE body::jsonb->>'status' IN ('SUBMITTED','UNDER_REVIEW','ASSIGNED','IN_PROGRESS','REOPENED');

CREATE TABLE complaint_support (
    complaint_id varchar(48) NOT NULL REFERENCES campus_complaints(id),
    student_id uuid NOT NULL REFERENCES campus_users(id),
    supported_at timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (complaint_id,student_id)
);
CREATE INDEX support_student ON complaint_support(student_id,complaint_id);

CREATE TABLE duplicate_reviews (
    id uuid PRIMARY KEY,
    original_id varchar(48) NOT NULL REFERENCES campus_complaints(id),
    incoming_id varchar(48) NOT NULL REFERENCES campus_complaints(id),
    score smallint NOT NULL CHECK (score BETWEEN 0 AND 100),
    reasons jsonb NOT NULL,
    analysis_mode varchar(80) NOT NULL,
    explanation varchar(500),
    detected_at timestamptz NOT NULL DEFAULT now(),
    state varchar(12) NOT NULL DEFAULT 'PENDING' CHECK (state IN ('PENDING','CONFIRMED','SEPARATE','CORRECTED')),
    canonical_id varchar(48) REFERENCES campus_complaints(id),
    child_id varchar(48) UNIQUE REFERENCES campus_complaints(id),
    reviewer uuid REFERENCES campus_users(id),
    reviewed_at timestamptz,
    reason varchar(500),
    CHECK (original_id <> incoming_id),
    CHECK ((state='PENDING' AND reviewer IS NULL AND reviewed_at IS NULL) OR
           (state<>'PENDING' AND reviewer IS NOT NULL AND reviewed_at IS NOT NULL AND length(trim(coalesce(reason,'')))>0)),
    CHECK ((state='CONFIRMED' AND child_id IS NOT NULL AND canonical_id IS NOT NULL AND
            child_id<>canonical_id AND child_id IN (original_id,incoming_id) AND canonical_id IN (original_id,incoming_id))
           OR (state<>'CONFIRMED' AND canonical_id IS NULL AND child_id IS NULL))
);
CREATE UNIQUE INDEX duplicate_pair ON duplicate_reviews(least(original_id,incoming_id),greatest(original_id,incoming_id));
CREATE INDEX duplicate_queue ON duplicate_reviews(state,detected_at DESC);
CREATE INDEX duplicate_parent ON duplicate_reviews(canonical_id);

-- Keep support on the report originally chosen, so corrections restore subscriptions.
CREATE VIEW effective_support AS
SELECT coalesce(r.canonical_id,s.complaint_id) AS complaint_id,s.student_id,min(s.supported_at) AS supported_at
FROM complaint_support s LEFT JOIN duplicate_reviews r ON r.child_id=s.complaint_id
GROUP BY coalesce(r.canonical_id,s.complaint_id),s.student_id;
