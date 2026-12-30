# AGENTS.md

## Mandatory CampusFix+ database rules

Read and follow [DATABASE_ACCESS_POLICY.md](project-knowledge/DATABASE_ACCESS_POLICY.md) before any database-related work, in every session and for every module. It supersedes broader project instructions.

- Prepare changes and inspect migrations offline. Before **any live access**, explain the need, ask the owner to open pgAdmin and confirm availability, then **wait for explicit confirmation for this task**. This includes starting Spring Boot, database tests and API calls that reach PostgreSQL.
- Use only the existing `campus-backend/` Spring datasource and application credentials for `campusfix_app` on `localhost:5432/campusfix_db`. Verify the connection identity as specified in the policy. Stop and report a mismatch or connection error. Never expose secrets or attempt administrative recovery.
- Leave pgAdmin, server settings, services and unrelated databases alone. Use approved Flyway migrations only. Obtain separate permission for permanent deletion or significant data changes. Release resources and include the section 17 compliance report.

## Repository layout

Use `campusfix-plus/` for React and JavaScript, `campus-backend/` for Spring Boot and Flyway, and `campusfix-vision/` for FastAPI. See the [developer index](MASTER_INDEX.md) for the seven approved features, configuration and verification limits. Keep local settings, private records, evidence, datasets and model weights out of Git.
