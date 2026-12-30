# CampusFix+ — Permanent PostgreSQL Access and Database Control Policy

**Standing instructions from the project owner.** In this policy, “I” and “me” refer to the owner. “You” refers to every coding agent working on CampusFix+. This applies across sessions. The owner controls pgAdmin. A previous task's approval never carries over.

Read this file before database-related work. Offline inspection of repository files and preparation of migrations can proceed without a connection. Treat application startup, live API calls, database tests, seed scripts, Flyway validation and migration as live access whenever they can reach PostgreSQL. Review startup side effects before requesting confirmation. If the available startup path could apply an unapproved migration or delete data, keep it offline until those issues are resolved.

## 1. Objective

Follow strict PostgreSQL access restrictions throughout the development of CampusFix+.

PostgreSQL is a shared database server that I also use for other projects, learning and development activities.

You are not authorized to take full administrative control of PostgreSQL, pgAdmin or its associated Windows services.

I must be able to access and use PostgreSQL and pgAdmin independently at any time without interference from your development activities.

Treat these instructions as permanent project-level rules applicable to all current and future implementation tasks.

## 2. Use existing database authentication

PostgreSQL authentication and the dedicated CampusFix+ database connection have already been configured.

Reuse the existing authentication configuration available within the project.

Inspect the existing:

- Spring Boot datasource configuration.
- application.properties.
- application.yml, if available.
- Environment variables.
- Existing database connection configuration.
- Spring Data JPA configuration.
- Hibernate configuration.
- HikariCP configuration.
- Flyway configuration.

Use the existing configured credentials securely.

Do not unnecessarily recreate, replace or modify the database authentication configuration.

Do not expose database passwords in terminal output, source code, documentation or implementation reports.

## 3. Dedicated CampusFix+ database

You are authorized to access only the dedicated CampusFix+ database.

Expected connection configuration:

- Database: `campusfix_db`
- Database user: `campusfix_app`
- Host: `localhost`
- Port: `5432`

Verify these details against the existing project configuration.

Use the configured application database account exclusively.

Before performing database operations, verify the connection identity using:

```sql
SELECT current_database(), current_user, session_user;
```

If the connection does not match the authorized CampusFix+ database and account, stop immediately and inform me.

Do not attempt to resolve the mismatch by escalating privileges or changing PostgreSQL authentication.

## 4. Strictly prohibited operations

Under no circumstances perform the following operations without my separate, explicit authorization:

### PostgreSQL administration

- Access the PostgreSQL superuser account.
- Request PostgreSQL superuser credentials.
- Access unrelated databases.
- Enumerate unrelated databases or database users.
- Create additional databases.
- Delete databases.
- Create additional PostgreSQL roles.
- Modify existing PostgreSQL roles.
- Grant or revoke database privileges.
- Modify database ownership.
- Reset database passwords.
- Change PostgreSQL authentication methods.
- Install PostgreSQL extensions.
- Change PostgreSQL server ports.
- Modify server-wide connection limits.
- Modify server-wide database settings.

### PostgreSQL configuration files

Do not modify, replace or temporarily edit:

- `pg_hba.conf`
- `postgresql.conf`
- `pg_ident.conf`
- `postgresql.auto.conf`
- PostgreSQL installation files.
- PostgreSQL data directory files.

Do not temporarily disable password authentication or enable trust authentication.

### Windows services and processes

Do not:

- Start PostgreSQL services independently.
- Stop PostgreSQL services.
- Restart PostgreSQL services.
- Disable PostgreSQL services.
- Modify PostgreSQL service startup settings.
- Terminate PostgreSQL processes.
- Terminate database connections belonging to other applications.
- Change Windows firewall settings.
- Request Windows administrator privileges.
- Execute elevated PowerShell commands.
- Take ownership of PostgreSQL installation directories.

## 5. pgAdmin access restrictions

pgAdmin is under my exclusive control.

Do not:

- Automatically launch pgAdmin.
- Control the pgAdmin graphical interface.
- Close pgAdmin.
- Terminate pgAdmin processes.
- Modify pgAdmin settings.
- Modify saved server connections.
- Change pgAdmin authentication.
- Reset the pgAdmin master password.
- Access saved pgAdmin credentials.
- Interfere with my existing pgAdmin sessions.
- Prevent me from using pgAdmin for other projects.

Do not use browser automation, desktop automation, PowerShell scripts or any other mechanism to control pgAdmin.

## 6. Request permission before connecting to PostgreSQL

Before beginning any task that requires a live PostgreSQL connection, inform me.

Use a message similar to:

"PostgreSQL access is required for the current implementation. Please open pgAdmin from your side and confirm when the CampusFix+ database is available. I will use only the existing application authentication and dedicated CampusFix+ database."

Wait for my confirmation before establishing the database connection.

I will manually open pgAdmin and ensure PostgreSQL is available.

Do not attempt to launch pgAdmin or start PostgreSQL services yourself.

Once I confirm, use the existing Spring Boot datasource configuration to connect directly to the dedicated database.

Do not use pgAdmin itself as an automation interface.

A single confirmation is sufficient for the current development task. Request confirmation again before beginning a new task requiring live database access.

## 7. Allowed database access methods

After receiving my confirmation, you may use the existing application-level database technologies:

- Spring Boot DataSource.
- JDBC.
- PostgreSQL JDBC Driver.
- Spring Data JPA.
- Hibernate.
- HikariCP.
- Flyway.

Use these technologies through the existing Java Spring Boot backend located inside:

`campus-backend/`

Do not create another backend or database management application.

Prefer application-level database access rather than administrative database tools.

## 8. Permitted database operations

Within the authorized CampusFix+ database, you may perform necessary application-level operations after receiving connection approval.

These include:

- Reading CampusFix+ application records.
- Creating legitimate application records.
- Updating application records.
- Executing necessary application queries.
- Performing complaint analysis.
- Retrieving authentication-related application records securely.
- Creating required application tables through Flyway.
- Creating required indexes through Flyway.
- Adding required constraints through Flyway.
- Applying approved application schema migrations.
- Verifying application database connectivity.

Do not perform unnecessary destructive operations.

Request separate approval before any operation that could permanently delete or significantly alter existing application data.

## 9. Database connection management

PostgreSQL must remain accessible to me and other applications during CampusFix+ development.

Ensure proper connection management.

- Reuse the existing HikariCP connection pool.
- Keep the connection pool appropriately sized for local development.
- Close database connections when no longer required.
- Close statements and result sets properly.
- Avoid connection leaks.
- Avoid unnecessarily long-running transactions.
- Avoid idle transactions.
- Avoid excessive concurrent database connections.
- Avoid unnecessary table locks.
- Avoid continuous database polling.
- Avoid repeatedly restarting the Spring Boot application.
- Release database resources after completing verification.

Do not terminate unrelated database sessions to resolve connection problems.

If a connection pool problem occurs, resolve it within the CampusFix+ application configuration rather than changing PostgreSQL server settings.

## 10. Database connection failure handling

If the database connection fails, do not attempt administrative recovery.

Do not:

- Reset passwords.
- Change authentication methods.
- Restart PostgreSQL.
- Modify configuration files.
- Escalate privileges.
- Attempt alternative database accounts.
- Bypass authentication.
- Repeatedly retry failed credentials.

Instead, report:

1. The exact connection error, with sensitive information removed.
2. The operation that requires database access.
3. The likely cause, clearly distinguished from confirmed facts.
4. The action required from my side.

For example:

"CampusFix+ could not establish a database connection using its existing datasource configuration. Please verify that PostgreSQL is running and the dedicated database is accessible through pgAdmin. I have not modified any PostgreSQL settings."

Wait for my response before proceeding.

Continue independent frontend or backend development tasks that do not require live database access wherever possible.

## 11. Database schema portability

All CampusFix+ database schema definitions must remain inside the project repository.

Store database migrations inside:

`campus-backend/src/main/resources/db/migration/`

Use Flyway version-controlled SQL migrations for:

- Table creation.
- Column definitions.
- Primary keys.
- Foreign keys.
- Unique constraints.
- Check constraints.
- Indexes.
- Relationships.
- Required application reference data.
- Future schema modifications.

The complete CampusFix+ application schema must be reproducible when the project is cloned and connected to an appropriately provisioned PostgreSQL database.

Do not make pgAdmin-based manual table creation a requirement for setting up the project.

## 12. Flyway migration safety

Follow these rules:

- Inspect existing migrations before creating new migrations.
- Use the next available migration version.
- Never modify previously applied migrations.
- Never use Flyway clean.
- Never reset the database.
- Never drop existing tables unnecessarily.
- Never delete legitimate application records without approval.
- Never store database credentials in SQL migration files.
- Never include PostgreSQL administrative operations in migrations.
- Never automatically repair Flyway migration history without approval.

Prepare and inspect migration files before requesting permission to connect to PostgreSQL.

Apply migrations only after receiving database connection confirmation.

## 13. Hibernate restrictions

Do not allow Hibernate to automatically create, modify or delete the database schema.

Do not use:

```properties
spring.jpa.hibernate.ddl-auto=create
spring.jpa.hibernate.ddl-auto=create-drop
spring.jpa.hibernate.ddl-auto=update
```

Use the existing appropriate schema validation configuration, such as:

```properties
spring.jpa.hibernate.ddl-auto=validate
```

Use Flyway as the authoritative schema migration mechanism.

Do not introduce unnecessary datasource configuration changes.

## 14. Apply this policy to every CampusFix+ feature

These restrictions apply to all existing and future CampusFix+ modules, including:

1. Authentication and Account Management.
2. Complaint Management.
3. Enhanced AI Issue Detector.
4. Duplicate Complaint Detection.
5. Predict-Lite.
6. Campus Connect — Lost & Found Registry.
7. Behavioural Rules.
8. Analytics Dashboard.
9. Notifications.
10. Future approved application functionality.

No feature implementation is exempt from these restrictions.

## 15. Required development workflow

Follow this workflow whenever database access is required:

```text
Understand the implementation requirement
                ↓
Inspect existing project configuration
                ↓
Implement necessary application code
                ↓
Prepare Flyway migrations, if required
                ↓
Inform me that database access is required
                ↓
Wait for my confirmation
                ↓
I manually open pgAdmin and verify availability
                ↓
Use existing application authentication
                ↓
Verify dedicated database connection identity
                ↓
Perform permitted application-level operations
                ↓
Verify functionality
                ↓
Release unnecessary database connections
                ↓
Update project documentation
```

Do not skip the user confirmation step. Check the target configuration offline before connecting. Keep the HikariCP connection initialization guard enabled. Before other database operations, verify that the identity query returns exactly one row with `campusfix_db`, `campusfix_app`, `campusfix_app` in that order. Stop and inform the owner if the identity cannot be verified. Release resources on both success and failure.

## 16. Permanent project documentation

Record these restrictions permanently inside the CampusFix+ repository.

Create the following file:

`project-knowledge/DATABASE_ACCESS_POLICY.md`

Document the complete PostgreSQL access policy in this file.

Update the existing:

- `MASTER_INDEX.md`
- `README.md`
- `project-knowledge/SYSTEM_ARCHITECTURE_GUIDE.md`
- `project-knowledge/FILE_REFERENCE.md`
- `project-knowledge/WHERE_TO_MAKE_CHANGES.md`
- `project-knowledge/IMPLEMENTATION_STATUS.md`

If the repository contains an existing coding-agent instruction or project rules file, add a mandatory reference to DATABASE_ACCESS_POLICY.md.

Ensure future coding agents read and follow this policy before performing any database-related operation.

These restrictions must remain effective across future development sessions.

## 17. Required compliance report

Whenever a task involves PostgreSQL, include a brief database compliance report containing:

- Database connection approval received.
- Database accessed.
- Application database account used.
- Connection identity verified.
- Database operations performed.
- Flyway migrations applied, if any.
- Database connections released appropriately.
- PostgreSQL administrative settings unchanged.
- pgAdmin untouched.
- Other databases untouched.
- Windows services unchanged.
- Existing application data preserved.
- Errors or limitations encountered.

Do not claim compliance for operations that have not been verified.

## 18. Final mandatory instruction

PostgreSQL is my shared development environment, not an exclusive CampusFix+ resource.

You are authorized to develop the CampusFix+ application, not administer the entire PostgreSQL server.

Use the authentication and datasource configuration that I have already established.

Whenever a live database connection is required, inform me and wait for my confirmation. I will open pgAdmin from my side.

Never take full control of PostgreSQL or pgAdmin.

Never interfere with my ability to use PostgreSQL for other projects.

Keep all application schema changes inside version-controlled Flyway migrations.

Use only the dedicated CampusFix+ database through its configured application account.

If any operation exceeds your authorized permissions, stop and inform me instead of attempting a workaround.

These instructions override any previous project-level instructions that granted broader PostgreSQL access or automated administrative control.
