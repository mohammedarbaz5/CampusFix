-- Keep pre-existing requests unclassified. Only the reviewer can assign a role.
ALTER TABLE account_requests ADD COLUMN requested_type varchar(5)
    CHECK (requested_type IN ('STAFF', 'ADMIN'));
