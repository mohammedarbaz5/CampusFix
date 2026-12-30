# Migration and reconciliation guide

The only executable schema source is [src/main/resources/db/migration](../src/main/resources/db/migration/). Keep applied files immutable. Do not add schema.sql, data.sql, a second migration root or Hibernate DDL generation.

## Before any live inspection

Read the [mandatory database access policy](../../project-knowledge/DATABASE_ACCESS_POLICY.md). Inspect configuration and pending migrations offline. Tell the owner why access is needed, ask them to open pgAdmin and confirm availability, then wait for confirmation for this task. Use only the existing Spring Boot datasource in `campus-backend/`. Keep Flyway, bootstrap and scheduled writes from running during preflight. If a safe preflight is unavailable, stop and report it.

Verify identity first using the policy query.

```sql
SELECT current_database(), current_user, session_user;
```

Stop and inform the owner unless the single result is `campusfix_db`, `campusfix_app`, `campusfix_app`. Check the connection address and application role flags next.

```sql
SELECT current_database(), current_user, session_user, inet_server_addr(), inet_server_port(),
       rolsuper, rolcreatedb, rolcreaterole, rolreplication, rolbypassrls
FROM pg_catalog.pg_roles WHERE rolname = current_user;
```

Stop unless exactly one row shows campusfix_db, campusfix_app for both users, loopback on port 5432 and all five flags false. Do not switch roles. Do not use pgAdmin, administrator credentials, server changes or any other database. Release resources promptly after verification. Apply only approved migrations.

## Inventory and compare

Use a read-only transaction. Review only application-owned objects. These queries expose structural definitions without retrieving account or complaint contents.

```sql
BEGIN READ ONLY;
SELECT current_schema(), current_schemas(false);
SELECT nspname FROM pg_namespace WHERE nspowner = current_user::regrole;
SELECT n.nspname, c.relname, c.relkind FROM pg_class c
JOIN pg_namespace n ON n.oid=c.relnamespace
WHERE c.relowner=current_user::regrole AND c.relkind IN ('r','p','v','m','S','f')
ORDER BY 1,2;
SELECT c.relname, a.attname, format_type(a.atttypid,a.atttypmod), a.attnotnull,
       a.attidentity, pg_get_expr(d.adbin,d.adrelid) AS default_expression
FROM pg_class c JOIN pg_attribute a ON c.oid=a.attrelid
LEFT JOIN pg_attrdef d ON d.adrelid=c.oid AND d.adnum=a.attnum
WHERE c.relowner=current_user::regrole AND c.relkind IN ('r','p')
  AND a.attnum>0 AND NOT a.attisdropped ORDER BY 1,a.attnum;
SELECT c.relname, k.conname, pg_get_constraintdef(k.oid)
FROM pg_constraint k JOIN pg_class c ON c.oid=k.conrelid
WHERE c.relowner=current_user::regrole ORDER BY 1,2;
SELECT schemaname,tablename,indexdef FROM pg_indexes
WHERE (schemaname,tablename) IN
  (SELECT schemaname,tablename FROM pg_tables WHERE tableowner=current_user);
SELECT oid::regprocedure FROM pg_proc WHERE proowner=current_user::regrole;
SELECT c.relname,pg_get_triggerdef(t.oid) FROM pg_trigger t JOIN pg_class c ON c.oid=t.tgrelid
WHERE c.relowner=current_user::regrole AND NOT t.tgisinternal;
COMMIT;
```

Compare to [schema overview](SCHEMA_OVERVIEW.md) and the exact SQL files. If present and application-owned, inspect history with the following query.

```sql
SELECT installed_rank,version,script,checksum,success
FROM flyway_schema_history ORDER BY installed_rank;
```

- Empty dedicated schema with separate authorization for initialization — start with [setup](README.md). Do not create another database or clear this one for a test.
- Matching successful history ending at V1, V2, V3, V4, V5, V6 or V7 — review remaining files and check for table or index name collisions before startup. V3 adds an independent catalog and indexes. Index creation may block concurrent writes. Schedule accordingly. V4 creates account_requests and adds invitations.delivery_status. V5 adds account_requests.requested_type. V6 adds predict_lite_state and complaint_created_at_idx on campus_complaints(created_at). Verify these names are available before the respective upgrade. Existing V4 requests must retain NULL for the new column.
- Nonempty schema without history, missing versions, checksum drift, orphan objects, incompatible constraints or failed rows — stop before migration. Compare metadata to the release that created it, document differences and obtain a reconciliation decision. Never guess a baseline, edit history, run clean, auto-repair or suppress validation. Capture missing legitimate structures with a reviewed forward migration. Preserve old identifiers and resolve ambiguous department mappings explicitly.
- Only use the backend Flyway path. Older provider SQL in repository history targets a different identity and storage system. The current app stores evidence in PostgreSQL bytea.

## V7 location check

Verify that `complaint_structured_location` is available on `campus_complaints`. The [constraint](../src/main/resources/db/migration/V7__structured_complaint_locations.sql) parses every existing body as JSONB and checks the four current IDs. Legacy names and unrelated IDs remain valid. Before starting Spring Boot, compare existing records with the check in a read-only transaction. Count violations without displaying complaint text. Stop if a body cannot be parsed or a current ID has an incompatible floor or room. Resolve those cases explicitly. Schedule the upgrade when the table can be locked for validation. V7 rewrites no complaint data.

## V8 duplicate management

Review the [additive migration](../src/main/resources/db/migration/V8__duplicate_review_and_support.sql) for name collisions on the complaint and evidence columns, indexes, tables and view. Check JSONB compatibility before building the partial index. Schedule table locks and index creation during a quiet window. Existing rows keep null submission keys and image fingerprints. No backfill runs. After upgrade check history, the unique pair, child and support constraints, and effective_support. Review [the test procedure](../../project-knowledge/DUPLICATE_DETECTION.md) before authorizing a live run.

## Preservation and postflight

Before an authorized run record aggregate counts for each existing table and non-null department and assignment totals. Compare with the same read-only counts afterward in a quiet window. For higher assurance compare approved, private snapshots of relationships locally. Do not export private records to Git. Disable optional bootstrap credentials during verification. Normal SessionService maintenance removes expired or revoked sessions, expired resets and old unattached evidence. Account for this independently before attributing changes to Flyway.

After startup inspect history again. Expect one successful entry per version with matching [checksums](../../project-knowledge/IMPLEMENTATION_STATUS.md). Repeat the metadata comparison. Confirm Hibernate validation, then compare this output with the catalog and public endpoint.

```sql
SELECT kind, code, display_name, display_order
FROM campus_departments ORDER BY kind, display_order;
```

Expect eight academic and six operational rows. After V5, verify the request table has requested_type varchar(5), a STAFF/ADMIN check and unchanged assigned_role values. After V6, inspect the reviewer FK, state constraints and date index. After V7, verify the validated complaint_structured_location check on campus_complaints. After V8, verify duplicate_reviews, complaint_support, effective_support, the new evidence and complaint columns, and the unique indexes. No complaint backfill or snapshot is required. A subsequent authorized start should report no pending migrations and unchanged history.

## Next schema change

1. Verify identity, inspect metadata and history, and design an additive change with a data-preservation plan.
2. Use the next unused version (currently V9) and a descriptive double-underscore filename. Check dependency order, constraints, reference keys, indexes and lock impact.
3. Align entities, repositories, SQL services and relevant clients. Keep all essential public reference values reproducible through migrations.
4. Package with the wrapper. Review the scripts, apply through Spring Boot only on the approved target, then verify history, schema, preservation and behavior. Test fresh initialization only with separately granted authorization.
5. Update the schema overview, ER diagram and project knowledge. Review Git exclusions, line endings and secrets. Do not commit data, credentials, dumps or generated output.
