-- Both on-demand and scheduled queries restrict creation time before parsing complaint JSON.
CREATE INDEX complaint_created_at_idx ON campus_complaints(created_at);

-- One row per normalized place/category. Reviews and the last scheduled observation
-- are independent so a review between scans cannot suppress an escalation.
CREATE TABLE predict_lite_state (
    group_id varchar(64) PRIMARY KEY CHECK (group_id ~ '^[0-9a-f]{64}$'),
    observed_risk varchar(8) CHECK (observed_risk IN ('LOW','MODERATE','HIGH','CRITICAL')),
    observed_recurring boolean NOT NULL DEFAULT false,
    observed_at timestamptz,
    review_version varchar(160),
    review_status varchar(12) CHECK (review_status IN ('ACKNOWLEDGED','REVIEWED','DISMISSED')),
    reviewed_by uuid REFERENCES campus_users(id),
    reviewed_at timestamptz,
    reason varchar(500),
    created_at timestamptz NOT NULL DEFAULT current_timestamp,
    CHECK (num_nonnulls(review_status,review_version,reviewed_by,reviewed_at) IN (0,4)),
    CHECK (CASE WHEN review_status='DISMISSED' THEN reason IS NOT NULL AND length(trim(reason))>0
                ELSE reason IS NULL END)
);
