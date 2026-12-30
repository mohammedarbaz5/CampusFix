# CampusFix+ Java backend

Read the [mandatory database access policy](../project-knowledge/DATABASE_ACCESS_POLICY.md) before database work. Agents must wait for owner confirmation for this task before starting the backend or running live tests. Inspect pending migrations and cleanup behavior offline first.

Use Java 21 and the included Maven Wrapper. Commands below run from `campus-backend/` in PowerShell. On macOS or Linux use `sh mvnw` in place of `.\mvnw.cmd`.

## Local startup

1. Follow [database setup](database/README.md) and [preflight checks](database/MIGRATION_GUIDE.md). Use only the existing campusfix_db database as campusfix_app on localhost port 5432.
2. Set environment variables or create an untracked `.env.local` in this directory using plain `NAME=value` lines. Keep credentials out of the frontend and Git. Generate a fresh Base64 signing key for each environment and keep it stable across restarts.
3. Use [.env.example](.env.example) as a template. Once configured, run the wrapper from this directory.

```powershell
.\mvnw.cmd spring-boot:run
```

4. In a second terminal run `npm.cmd run dev` from `../campusfix-plus/` after installing its dependencies. Open [the login page](http://localhost:5173/login). Use the same hostname for both services. The default API base is `http://localhost:8080/api/v1`. Override it with `VITE_API_URL` in the frontend if needed.

## Configuration

The [POM](pom.xml) pins PostgreSQL JDBC 42.7.15 for the [driver security fixes](https://jdbc.postgresql.org/changelogs/2026-11-23-42.7.15-release/). Maven resolves this driver on a new build. Previously packaged JARs retain their earlier dependencies.

| Variable | Purpose |
| --- | --- |
| DB_HOST, DB_PORT, DB_NAME, DB_USERNAME, DB_PASSWORD | localhost, 5432, campusfix_db, campusfix_app and a private application password |
| `JWT_SECRET` | Required Base64 signing key generated from 32 random bytes. |
| `PORT`, `FRONTEND_ORIGIN` | Default port 8080 and exact origin `http://localhost:5173` without a trailing slash. |
| `COOKIE_SECURE` | Defaults to true. Set false only for local HTTP. Serve the frontend and backend over HTTPS on the same site in production. |
| `BOOTSTRAP_ADMIN_EMAIL`, `BOOTSTRAP_ADMIN_PASSWORD` | Leave unset. See [owner-controlled first provisioning](../project-knowledge/SUPER_ADMIN_PROVISIONING_GUIDE.md) for a new installation only. |
| `SMTP_HOST`, `SMTP_PORT`, `SMTP_USERNAME`, `SMTP_PASSWORD`, `MAIL_FROM` | Configure a working SMTP sender for recovery. Port defaults to 587. `SMTP_AUTH` and `SMTP_TLS` default to true. Delivery failures are logged without exposing links. |
| `GOOGLE_CLIENT_ID`, `GOOGLE_CLIENT_SECRET` | Optional Google OpenID Connect. Register the backend callback `http://localhost:8080/login/oauth2/code/google` in development. Use the actual public HTTPS origin in production. A verified new identity gets a student account. Existing password accounts require password login. |

## Authentication and access

All application endpoints start at `/api/v1`. Send `X-CampusFix: 1` on each mutation. Browser clients include credentials and use the configured origin. The access JWT stays in JavaScript memory. The refresh cookie is HttpOnly, scoped to `/api/v1/auth` and rotated at each refresh. Reusing a consumed token revokes that session. Session duration defaults to seven days and access tokens expire after ten minutes. The default password policy requires at least ten characters and at most 72 UTF-8 bytes. See the local exception below.

| Endpoint | Behavior |
| --- | --- |
| `GET /auth/academic-departments` | Ordered public catalog from Flyway V3. Student registration accepts department codes or display names. |
| `POST /auth/register` | Student registration with name, email, password, rollNumber and optional department |
| `POST /auth/login` | Accepts email and password. Returns user, accessToken and expiresAt with the refresh cookie |
| `POST /auth/refresh`, `POST /auth/logout` | Rotate or revoke a session |
| `GET /auth/me`, `PATCH /auth/me` | Read or edit a profile using an Authorization bearer token |
| `POST /auth/change-password` | Accepts currentPassword and newPassword. Revokes all sessions |
| `POST /auth/forgot-password`, `POST /auth/reset-password` | Request email recovery, then submit token and newPassword. Reset links are single-use and expire after 20 minutes |
| `/admin/users`, `/admin/invitations`, `/admin/audit` | Account administration, three-day invitations and audit history. Only super administrators can grant administrator roles |
| `/complaints`, `/evidence`, `/notifications`, `/events` | Authenticated portal records, restricted image downloads, notifications and long polling |

The application uses per-process rate limits and a per-process notification listener. Deploy one instance or provide shared rate limiting and event delivery before scaling out. Reset emails and invitation links are sensitive. Renewing an invitation invalidates the previous link.

## Verification and cutover

- Package without connecting to a database using `.\mvnw.cmd -DskipTests package`. AuthIntegrationTest uses isolated H2 fixture data and cannot verify PostgreSQL. Never run sample account or complaint scripts as part of initialization. See [verification status](../project-knowledge/IMPLEMENTATION_STATUS.md).
- A clone has no users, passwords, complaints, attachments or sessions. Use only the application migrations and the [authorized account workflow](../project-knowledge/SUPER_ADMIN_PROVISIONING_GUIDE.md).

## Complaint locations and duplicate warnings

Both student reporting forms send the same `location` object to `POST /api/v1/complaints/check-duplicates` and `POST /api/v1/complaints`. Both endpoints require the student role. The API rejects unknown sites, extra location fields and incorrect value types. Existing free-text records remain readable.

| Location | Required fields |
|---|---|
| First Year Block or Main Block | `buildingId` of `FIRST_YEAR_BLOCK` or `MAIN_BLOCK`, a `floorId` and a `room` string |
| Canteen or Masjid Hall | `buildingId` of `CANTEEN` or `MASJID_HALL`. Omit floor and room. |

Valid floor IDs are `GROUND_FLOOR`, `FIRST_FLOOR`, `SECOND_FLOOR` and `THIRD_FLOOR`. Rooms use up to 32 ASCII letters or digits with optional single hyphens or slashes between groups. The API trims and uppercases room numbers. Every location accepts an optional single-line `landmark` of up to 150 characters.

The ranked preview takes the report fields, including title, description, category and optional owner-scoped evidence keys. The singular /check-duplicate route remains available for legacy boolean checks. Support and administrator decisions use [V8 and the duplicate API](../project-knowledge/DUPLICATE_DETECTION.md). Only confirmed links change Predict-Lite counts. A correction restores independent tracking.

## Account requests

Public registration assigns STUDENT. The organization-code route and settings were removed. Existing authorized staff, administrator and Super Admin accounts keep their login and dashboard access. Direct administrator provisioning and manual invitations remain separate authorized functions. A request cannot assign a role or supply a password.

All paths below follow /api/v1.

| Method and path | Behavior |
|---|---|
| POST /account-requests | Send requestedType (STAFF or ADMIN), name, email, designation and reason. Staff must include employeeId and operational department. Both are optional for Admin. An inserted row returns 201 with requestedType and status PENDING. A duplicate pending request, live invitation or existing account returns the same generic 409. Limit of five submissions per address per minute. |
| GET /admin/account-requests, /admin/account-requests/count or /admin/account-requests/{id} | Super Admin queue, pending count or full detail. The dashboard polls the count every 30 seconds. Refresh the expanded queue for new entries. |
| POST /admin/account-requests/{id}/approve | A Super Admin explicitly selects a staff role (STAFF, MAINTENANCE_STAFF or DEPARTMENT_STAFF) for Staff or ADMIN for Admin and an operational department. V4 rows without a type retain the original choices. Creates the invitation in the same transaction. |
| POST /admin/account-requests/{id}/reject or /cancel | Supply rejectionReason for rejection or an empty object for cancellation. Only pending requests can be decided. |
| POST /invitations/lookup and /invitations/accept | Verify the single-use link, then submit token and password to activate the assigned account. |
| POST /admin/invitations/{id}/renew or /revoke | For approved requests only the Super Admin can renew or revoke. Renewal replaces the digest and queues a new email. |
| GET /auth/password-policy | Returns exactSix for password creation forms. |

V5 records requested_type separately from assigned_role. A request grants no access. Unknown payload fields are rejected. The 201/409 distinction confirms whether a row was created and can reveal that an email is unavailable. The response omits the underlying reason. Review identity and department independently before approving. An email address alone does not establish employment. The request history shows activation and email states separately. A three-day invitation stores only a digest. The after-commit mail handler uses a URL fragment. SMTP_HOST must be configured for activation. PENDING can mean missing configuration or failed delivery. Configure SMTP and renew from Previous requests. SENT means the SMTP server accepted the message. Inbox delivery remains unconfirmed.

The [template](.env.example) binds to localhost and uses the standard password policy. With environment-only configuration, set `SERVER_ADDRESS=localhost` for local HTTP. Existing development installations may activate `spring.profiles.active=local` with a private `src/main/resources/application-local.properties` containing `server.address=localhost` and `campus.local-password-policy=true`. This optional exception requires exactly six Unicode code points for new passwords. Login keeps the existing length allowance. The profile file stays outside Git. Avoid this weak exception for real or privileged accounts. Disabling it does not strengthen existing hashes.
