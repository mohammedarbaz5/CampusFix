# System architecture

The [mandatory database access policy](DATABASE_ACCESS_POLICY.md) governs every module. Before connecting, wait for the owner to confirm availability for this task. Use the existing Spring datasource and verify the database and both user identities. HikariCP checks physical connections before Flyway runs. This guard cannot grant permission to connect. Review pending migrations and scheduled cleanup before startup. Release resources after verification.

The React client calls the Spring API. JPA maps campus_users. JdbcTemplate operates on the remaining application tables in the same datasource. PostgreSQL stores the records. The vision service analyzes images separately and has no application schema in this chain.

The [environment templates](../README.md#environment-configuration) separate browser-visible service addresses from the backend's private database, signing and mail settings. Spring's optional [first-account runner](SUPER_ADMIN_PROVISIONING_GUIDE.md) is inactive when its inputs are absent. Ordinary startup can still schedule session, reset and unattached evidence cleanup. Review the [migration guide](../campus-backend/database/MIGRATION_GUIDE.md) first.

Both student forms can send a photo directly to the [local vision service](../campusfix-vision/README.md). The client holds the annotated preview for review. The existing Spring evidence API handles the original file. The client sends structured analysis with its evidence index to the duplicate check and complaint endpoint. Treat these client-supplied suggestions as advisory. Only the student's final form fields determine the requested category and priority.

```mermaid
flowchart TD
    A[Environment and optional .env.local] --> B[HikariCP connection identity check]
    B --> C[Flyway history and validation]
    C --> D[V1 accounts and sessions]
    D --> E[V2 portal records]
    E --> F[V3 department catalog and indexes]
    F --> R[V4 account requests and delivery status]
    R --> T[V5 requested account type]
    T --> P[V6 review and alert state]
    P --> Q[V7 structured locations]
    Q --> U[V8 reviews and support]
    U --> G[Hibernate validation]
    G --> H[Spring API]
    H --> I[React registration and portal]
```

This is the intended initialization order. Already recorded versions are validated and skipped. Automatic baselining and SQL initialization are disabled. Only localhost:5432/campusfix_db as campusfix_app is approved. See [schema](../campus-backend/database/SCHEMA_OVERVIEW.md), [startup](../campus-backend/database/README.md) and [verification](IMPLEMENTATION_STATUS.md).

## Duplicate detection

Both student forms stage evidence and call the Java preview endpoint. Spring selects eligible rows and scores them. FastAPI optionally returns local vectors’ cosine similarities and original image fingerprints. Spring calls the fixed loopback port 8000 independently of the browser settings. FastAPI receives no database credentials. See [model availability and fallback](../campusfix-vision/README.md#model-setup). Spring rechecks on creation and stores suggestions in V8. Administrator decisions control links, notifications, maintenance actions and incident counts. See the [workflow and limits](DUPLICATE_DETECTION.md).

## Registration and review

The React registration card selects Student by default. Student sends the existing registration fields to /auth/register and Spring assigns STUDENT. The other tabs use /account-requests. The selected Staff or Admin type describes the application for access. V5 keeps that preference separate from the role assigned at approval. The only positive receipt is a 201 response for an inserted pending row. A generic conflict avoids identifying the specific reason an address is unavailable.

Student self-registration is independent of privileged onboarding. Spring Security restricts the review collection to SUPER_ADMIN before the general admin matcher. Approval locks the pending request and links an invitation. A single-use activation creates the account after password validation. Login retains BCrypt verification, audit events, request limits, expiring JWTs and revocable sessions. See [account lifecycle](../campus-backend/README.md#account-requests).

## Presentation and data

The public layout provides Home, Features, How It Works, Modules, Roadmap, About, Login and Get Started. The research proposal is [archived](RESEARCH_NOTES.md). Technical design and technology information stay in developer documentation. The portal and public layouts no longer render prototype notices. Complaint analytics use authenticated API rows, valid resolution times and priority targets. Missing measurements remain unavailable. The three portals share a notification list backed by the existing notifications API.

## Functional boundaries

The [seven modules](FEATURE_FILE_MAPPING.md#approved-modules) share a React catalog. Complaint Management persists reports through Spring Boot. The Enhanced AI Issue Detector uses the separate vision service and requires human review. The Analytics Dashboard links to [Predict-Lite](PREDICT_LITE.md). Its JDBC projections group authorized complaint rows before Java computes trends, risk, and recommendations. A daily Spring task compares stored observations and sends changed hotspot alerts through PortalEvents. Both reporting forms use the same [structured locations and duplicate warnings](../campus-backend/README.md#complaint-locations-and-duplicate-warnings). Campus Connect and Behavioural Rules remain proposals. Account management and role checks support the existing workflows.
