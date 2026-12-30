# Implementation and verification

## Repository preparation · 30 December 2026

The [feature map](FEATURE_FILE_MAPPING.md#approved-modules) records two implemented, three partial and two planned modules. The [installation guide](../README.md#installation) documents the three separate services. Keep local account provisioning separate from source distribution. See the [owner's guide](SUPER_ADMIN_PROVISIONING_GUIDE.md).

- Offline checks passed for the six Node location and photo tests, a Vite production build in memory and four Python dataset and similarity tests. Maven's offline compile goal reported the backend classes up to date. These were incremental checks. Maven resolved pgJDBC 42.7.15 and its test-compile goal completed with tests skipped. The backend explicitly pins the [driver security update](https://jdbc.postgresql.org/changelogs/2026-11-23-42.7.15-release/) because the Spring Boot parent otherwise selects 42.7.4. Live compatibility with the updated driver is unverified.
- The V1–V8 source checksums match the recorded values below. The migrations declare 14 application tables, one view and 20 explicit indexes. Only the public department catalog has seed inserts. Live schema agreement and a fresh initialization were outside this review.
- The dataset audit found empty training, validation and test splits and a missing review manifest. Training remains blocked. No accuracy or delivery result follows from these checks.
- No services or database tests ran for repository preparation. No live approval was requested, no database identity query ran and no data or migrations changed. The following historical results cover earlier tasks. They do not establish today's account state or confer approval for future live checks.

## Enhanced AI Issue Detector

On 29 December 2026 the [vision service and both student forms](../campusfix-vision/README.md) were checked offline from PostgreSQL. General YOLO object context, unscored OpenCV patterns, photo quality guidance and editable suggestions are available. The campus-specific model remains disabled.

- The local CPU loaded the general YOLOv8n checkpoint. FastAPI's in-process client verified allowed browser origin, real inference and release of cached image references. A synthetic jagged line produced an uncertain, unscored suggestion. A severely blurred image returned poor quality with no draft. A simple rectangle returned unknown. The synthetic benchmark's light discoloration example produced no moisture indication. A separate darker patch test produced a preliminary pattern.
- All 54 Python tests passed, including checkpoint validation, mocked custom detections, upload rejection, timeout handling, dataset review gates, importer conflicts and evaluation counts. Six Node tests passed. The targeted frontend lint command and Vite production build succeeded. Vite reported a large JavaScript bundle.
- Headless Chrome at 390 and 1366 pixels replayed local photo responses with simulated session, complaint and evidence endpoints. Checks covered a simulated camera, selection and editing, cancellation, an unavailable service, keeping the original photo, multi-image removal, duplicate payloads and submission without embedded previews. One strong prediction and multiple possible defects used fixtures.
- The audit found zero photos and zero labels across train, validation and test, and no review.csv. There was no training, independent accuracy evaluation, GPU test, real-camera walkthrough or live portal submission. No database approval was requested or received, no account or connection was used, and no database operation, identity check or migration ran. The work left existing application data, PostgreSQL settings, pgAdmin, other databases and Windows services untouched.

## Duplicate Complaint Detection · 28 December 2026

[Implementation and verification report](DUPLICATE_DETECTION.md) supersedes the historical verification notes below. With explicit approval, the application account applied V7 and V8. All 12 Java tests passed, including four rolled-back integration tests. Browser checks used fixtures. The optional semantic model remains unverified.

## Database access policy · 28 December 2026

The [standing policy](DATABASE_ACCESS_POLICY.md) applies across sessions and overrides earlier access instructions. Earlier verification records describe historical work and confer no authorization. [AGENTS.md](../AGENTS.md) requires every agent to read the policy.

The earlier policy documentation task used only offline inspection. The configured target is `campusfix_app` on `localhost:5432/campusfix_db`. Hibernate uses `validate`, HikariCP has an identity guard and Flyway owns migrations. No live access was requested or approved. No connection was opened, no identity query was run and no migration was applied. No application data, secrets, PostgreSQL settings, pgAdmin sessions, other databases or Windows services were changed. These are repository instructions. They do not add a runtime approval prompt.

## Migration inventory

The table includes the [Predict-Lite](#predict-lite), [structured location](#structured-complaint-locations) and [duplicate review](DUPLICATE_DETECTION.md) upgrades.

| Script | Flyway checksum | Statements | Coverage |
|---|---:|---:|---|
| V1__accounts_and_sessions.sql | 1413291370 | 10 | Six identity and account tables, four secondary indexes |
| V2__portal_access.sql | 1945035754 | 7 | Three portal tables, four secondary indexes |
| V3__department_catalog_and_portal_indexes.sql | 28340598 | 5 | One table, fourteen public reference rows, three additional FK indexes |
| V4__account_requests.sql | 1945019174 | 5 | Account requests, three explicit indexes and invitation delivery state |
| V5__requested_account_type.sql | 131234022 | 1 | Nullable checked request type for compatibility with earlier rows |
| V6__predict_lite.sql | 488137407 | 2 | Complaint date index, review and alert state |
| V7__structured_complaint_locations.sql | -1632689812 | 1 | Applied and validated. Structured location constraint. |
| V8__duplicate_review_and_support.sql | 824476326 | 10 | Applied and validated. Reviews, support, image fingerprints and submission metadata. |

**Build checks.** Java 21.0.10 and Maven Wrapper 3.3.4 with Maven 3.9.16 packaged the backend with tests skipped. The offline Maven invocation needed the populated local Maven repository. The JAR contains byte-identical SQL resources. Flyway's PostgreSQL parser split the original 22 statements in V1–V3. Filename sequence and referenced table ordering passed inspection. Spring Boot configuration metadata recognizes the configured Flyway, JPA, SQL init and Hikari settings. The Vite production build passed with a large bundle warning.

**Historical JAR before the driver update.** Spring Boot 3.3.5, Spring Data JPA 3.3.5, Hibernate 6.5.3.Final, Jakarta Persistence 3.1.0, HikariCP 5.1.0, PostgreSQL JDBC 42.7.4, Flyway core and PostgreSQL support 10.10.0. No new Maven dependency was required.

## Structured complaint locations

On 28 December 2026, both student forms were connected to the [structured location and duplicate-check API](../campus-backend/README.md#complaint-locations-and-duplicate-warnings). Student, staff and administrator views use readable labels. Predict-Lite uses location IDs for filters and displays the corresponding labels. The seven-module catalog lists duplicate detection as partial. Image matching and confirmed links remain future work.

- The Java 21 package build passed seven tests across ComplaintLocationTest, PredictLiteRulesTest and PredictLitePostgresTest. The opt-in PostgreSQL cases used MockMvc with Flyway disabled and transactions rolled back. They covered student-only checks, exact boolean responses, location and description differences, resolved complaints, notification labels and two independently counted reports following a warning.
- The local application role and loopback target were verified before and after testing. V1–V6 checksums stayed unchanged. The recorded application row counts were unchanged. The V7 check ran against a temporary table inside a rolled-back transaction. Four current and two legacy cases passed, and seven invalid cases failed as expected. The subsequent duplicate detection upgrade applied V7 and V8.
- The Vite production build passed with a large chunk warning. All three [Node tests](../campusfix-plus/scripts/campus-location.test.js) passed. Headless Chrome used an isolated profile with simulated sessions, vision and API responses. Checks included mobile manual and photo submissions, switching sites, validation, warning confirmation, failed checks, edits, upload ordering, legacy labels, desktop Predict-Lite filters, staff and administrator queues and details, the module page and the roadmap. Live image analysis and committed report creation were outside this run.

## Local verification after V4

The dedicated role and loopback target were verified before PostgreSQL operations. Spring Boot initialized V1 through V3 on the existing empty application schema, then applied V4 with existing account data. A subsequent restart validated all four checksums, skipped migration and initialized Hibernate. The local policy endpoint returned exactSix true after changing the imported Java properties key to spring.profiles.active. Flyway 10.10.0 warned that PostgreSQL 18.6 exceeds its tested version range. No additional database, pgAdmin, elevated role or server configuration change was used.

The Maven package and Vite build succeeded. Vite reported a large chunk. The opt-in [PostgreSQL tests](../campus-backend/src/test/java/com/campusfix/AccountRequestPostgresTest.java) passed both cases with rolled-back fixtures. They cover duplicate pending emails, injected roles, anonymous and staff/admin authorization, Super Admin review, approval, rejection, cancellation, repeat decisions, one-time activation, BCrypt, student registration, five/seven-character rejection, six-character acceptance, longer existing login, change, session revocation and reset. The application database retained one user, zero requests, zero invitations and fourteen catalog rows. No permanent test account was created. Standard session cleanup can remove revoked or expired sessions on startup.

Headless Chrome verified the public desktop and mobile menus, Login and Get Started links, mobile registration, accessible labels, eight departments, six-character helper, confirmation mismatch and request form fields without password or role. The first Chrome process crashed in the restricted environment. An isolated browser profile and corrected mobile drawer selector allowed verification.

The dashboard and activation were checked through the API with temporary reviewers and captured in-process events. No signed-in dashboard browser session, actual email delivery, production deployment or separate fresh clone test was performed. The legacy H2 suite was not run under the PostgreSQL-only boundary. See the [workflow and limitations](../campus-backend/README.md#account-requests).

## Module scope cleanup

The [approved catalog](FEATURE_FILE_MAPPING.md#approved-modules) lists seven modules. Operations, Intelligence and Insights each contain two entries. Community contains one. Campus Connect and Behavioural Rules remain planned. The previously advertised out-of-scope cards were static descriptions using a shared detail renderer. No dedicated backend, database objects, AI pipeline or exclusive dependencies were found. The cleanup required no PostgreSQL connection, schema migration or service restart.

The production frontend build passed with a large chunk warning. Isolated headless Chrome checks covered all seven module detail pages, category filters and counts, Predict-Lite search, the homepage preview, research summary, roadmap, mobile navigation and login form rendering. The catalog displayed four then three cards at 1440 pixels and one per row at 390 pixels. Backend calls were blocked for this browser check. Authenticated flows, live complaints and image inference were outside this run. A repository search found no removed module titles or route identifiers. General terms still occur in ordinary room names, equipment repair examples and vision dataset notes.

## Unified registration and UI cleanup

Verified locally on 27 December 2026. This section supersedes the earlier UI and V4 observations above. The React app and Spring Boot API were running on localhost ports 5173 and 8080.

### Changes

- **Registration** — [Create an Account](http://localhost:5173/register) uses keyboard-accessible Student, Staff and Admin tabs. The previous /request-account URL opens Staff. The shared card provides validation, submission feedback and a login link. Login and the mobile and desktop menus now point to unified registration.
- **Student** — the existing API provides the eight academic departments and password policy. Only name, campus email, roll number, academic department and password go to /auth/register. Confirmation stays in the browser. Spring assigns STUDENT.
- **Staff** — the request requires a name, official email, employee ID, operational department, designation and reason. Admin uses the same flow with an administrative reason and optional employee ID and department. Neither sends a password or role.
- **Confirmation** — /account-requests requires requestedType. An inserted row returns HTTP 201 with its type and PENDING status. The client checks both before showing the success message. Duplicate pending requests, active accounts and unexpired pending invitations return a single generic 409. Unlike the former uniform 202, this reveals whether a new application could be saved for that address. The reason remains private.
- **Review** — only Super Admin can review the request queue. Staff approval requires an explicit STAFF, MAINTENANCE_STAFF or DEPARTMENT_STAFF assignment. Admin approval requires explicit ADMIN selection. An operational department is required for both. The ordinary invitation process remains separate. Approval creates an invitation. Password creation through one-time activation precedes account access. Rejection and cancellation remain available.
- **Public presentation** — retained Home, Features, How It Works, Modules, Roadmap, About, Login and Get Started. Removed prototype notices, the academic banner, public research page, research navigation, design gallery route, technical methodology, technology attribution and obsolete anchors. The [research proposal](RESEARCH_NOTES.md) and developer component gallery remain outside the public experience. The seven approved modules retain their existing scope.
- **Consent** — the repository contained no applicable Terms of Use or Privacy Policy pages and no active study enrollment flow. Removed the research-only checkbox and validation. No substitute consent or policy links were invented.
- **Data integrity** — removed fixed SLA percentages, fallback resolution counts, made-up department times, student and employee identifiers, department contacts and guessed photo scores. The monthly chart now uses the most recent six calendar months. SLA compliance counts resolved or verified complaints with valid creation and resolution times against priority targets. Reopened complaints count once per report, including recorded reopen events. Missing measurements, empty queues and failed API reads have separate states. All three notification routes use the existing authenticated API. Historical mock files have no runtime imports.

### Verification

| Check | Actual result |
|---|---|
| Browser against the local app | Chrome checked the home page, Features, How It Works, Modules, all seven details, Roadmap, About, Login and registration at 1366×900 and 390×844. Navigation labels, visible content and horizontal overflow checks passed without browser exceptions. Also opened password recovery, the Admin deep link and the legacy request redirect. |
| Registration | Verified default Student, all three tab labels, arrow-key switching without document reload, labels and focus, password mismatch, six required Staff fields, four required Admin fields, no privileged password inputs and ordered 8 academic / 6 operational choices. The real API supplied academic choices and the development password policy. |
| Live API rejections | Missing Staff details, unsupported SUPER_ADMIN type and an injected role returned 400. Anonymous review collection access returned 401. |
| Controlled browser fixtures | Intercepted API responses in a separate Chrome profile verified outgoing request fields, confirmation only on a matching 201 receipt, no confirmation on generic 202 or 409, reviewer-only UI and role menus, empty dashboards, missing timestamps and measured analytics. The fixture with two completed reports and one on time displayed 50% SLA compliance. Also opened the admin queues, student reporting, profiles, staff tasks and all three notification views. These checks used no real privileged session. |
| Java and PostgreSQL | Maven packaged the application. Spring Boot started, validated five migrations and applied V5 on the existing V4 installation. AccountRequestPostgresTest passed both opt-in MockMvc cases with rolled-back PostgreSQL fixtures. Both typed requests were read back as pending. Checks covered duplicate conflicts, invalid role fields, unauthorized reviews, role constraints, approval, rejection, legacy cancellation, one-time activation, BCrypt, student registration, login, password changes, session revocation and recovery. |
| Preservation | Verified database name and both user identities before inspecting metadata. Only campusfix_app on localhost port 5432 in campusfix_db was used. V1–V4 checksums matched before and after. The account and catalog counts were unchanged and no test requests, complaints or invitations remained. Session and refresh counts fell across startup and testing. The existing scheduled cleanup removes revoked or expired sessions and their refresh tokens. Aggregate counts alone cannot establish the exact cause. No manual deletion, role change, administrative connection or PostgreSQL service change was performed. |
| Build and source review | Vite built successfully with a large JavaScript chunk warning. Oxlint on src reported 56 warnings, including existing hooks and unused declarations, with no errors. Source and link checks found no obsolete user-facing notices, broken imports or research, technology and design navigation. The physical room name Research Lab remains. |

### Errors resolved and remaining limits

The Maven wrapper used the populated local repository explicitly after the initial offline lookup missed the Spring parent. An initial sandboxed Chrome GPU process failed. An isolated regular-user headless Chrome profile worked. Lint identified a missing hero icon import, which was restored before the build and browser checks.

The tests captured activation events in memory. The tests sent no external mail and used no real account password. Inbox delivery remains unverified. An authorized reviewer and working SMTP remain necessary for live activation. PostgreSQL 18.6 exceeds the tested range advertised by the installed Flyway version. Fresh initialization, full regression testing and live image inference were outside this verification. No application secrets were added.

### Changed files

Paths in this table are relative to campusfix-plus/src unless specified. Names within React directories refer to JSX files.

| Area | Files |
|---|---|
| Registration and review | pages/public/Register, RequestAccount, Login and AccessDenied, pages/admin/components/AccountRequests, hooks/usePasswordPolicy.js, services/authService.js, routes/index.jsx |
| Shared presentation | components/layout/PublicLayout, DashboardLayout, Navbar, Footer, MobileDrawer, Sidebar, DynamicBreadcrumbs, UserMenu and NotificationDropdown, constants/navigation.js and departments.js, index.css, campusfix-plus/index.html |
| Public pages | pages/public/Home, About, Features, HowItWorks, Roadmap and NotFound, components/AudienceSection, CallToActionSection, FeaturesSection, HeroSection, HowItWorksSection, ModulesPreviewSection and RoadmapSection under pages/public |
| Catalog and references | pages/modules/ModulesOverview and ModulePage, data/modules.js, pages/system/DesignSystem (unrouted) |
| Admin views | pages/admin/AdminDashboard, AdminAnalytics, AdminAssignments, AdminComplaintDetail, AdminComplaints, AdminHistory, AdminPriorities, AdminSettingsPlaceholder and AdminUsers, components/AdminCharts and StaffWorkloadCard under pages/admin |
| Staff and student views | pages/staff/StaffDashboard, StaffHistory, StaffProfilePlaceholder, StaffTaskDetail, StaffTasks and components/StaffWorkloadChart, pages/student/StudentDashboard, StudentProfilePlaceholder, StudentSettingsPlaceholder, StudentAiReport, components/StudentCharts, StudentGreetingHeader, report/Step3Evidence and Step4Review under pages/student |
| Data and shared views | pages/Notifications, components/ui/AIAnalysisCard, services/complaintService.js, notificationService.js and visionService.js, utils/sla.js |
| Removed components | components/ui/PrototypeBanner, pages/public/Research, pages/public/components/ProblemSection and SolutionSection, and the Student, Staff and Admin notification placeholders |
| Java and SQL | campus-backend/src/main/java/com/campusfix/AccountRequestController.java, campus-backend/src/test/java/com/campusfix/AccountRequestPostgresTest.java and campus-backend/src/main/resources/db/migration/V5__requested_account_type.sql |
| Documentation | MASTER_INDEX.md, root, frontend and backend README files, all seven existing project-knowledge guides, archived RESEARCH_NOTES.md and the four campus-backend/database guides |

## Predict-Lite

Local verification on 27 December 2026. See the [implementation report and API reference](PREDICT_LITE.md).

### 21. Backend verification

The identity check returned campusfix_db, campusfix_app and campusfix_app on loopback port 5432. The application account had no checked administrative privileges. V1–V5 retained their checksums. Spring Boot applied V6, then a restart validated all six migrations and found the schema current. Account counts were preserved. The integration tests used temporary data.

The focused Maven package run passed three tests with zero failures, errors or skips. PredictLiteRulesTest covered counts 0, 1, 2, 3, 4, 5, 6 and 10, invalid threshold configurations, increasing, decreasing, stable and insufficient comparisons, and a leap-day range. PredictLitePostgresTest exercised the real JWT filter and PostgreSQL in a rollback-only Spring transaction. The fixture logged in temporary roles, submitted and retrieved a complaint and verified 401, 403, 404 and invalid parameter behavior.

With controlled records, the room filter returned seven current and one previous report, two recurring groups, one hotspot, one high-risk location and two active inspections. Seven days returned four versus three for that room while the rolling risk summary stayed the same. Checks included daily, weekly and monthly series, custom dates, all four location levels, normalization, separate categories, rejection, reopening, risk order, pagination, staff restrictions, resolution dates, category actions, acknowledgment, review, dismissal, stale writes and reactivation. Repeated direct scheduler calls produced no second alert for unchanged conditions and one more administrator alert on a HIGH to CRITICAL change. A staff query excluded administrative reasons and recognized matching decisions. The live server returned 200 for the academic catalog and 401 for anonymous Predict-Lite access.

### 22. Browser verification

The React production build passed. Targeted lint checks for the new components and helpers passed. Headless Chrome rendered the local Vite application in an isolated profile at 1366 × 900 and 390 × 844. The session was simulated and API requests were intercepted using responses captured from controlled PostgreSQL tests. The campus-wide fixture displayed 14 versus 1 reports, three recurring groups, two distinct high-risk locations, two hotspots, three active inspections and one group in each risk band. Browser checks covered Analytics and sidebar navigation, all four charts, period and interval changes, custom dates, department, building, floor, room and category selections, risk filtering, supporting complaint links and resolution history, dismissal payload, loading, empty lists, failure and retry. Staff had read-only controls and a student attempting the administrator route was redirected. The public module showed Implemented and the three registration choices remained available. No browser exceptions or viewport overflow occurred in the passing checks. Server authorization and actual review writes were tested separately through MockMvc.

### 23–24. Documentation and resolved issues

Updated the root and frontend READMEs, MASTER_INDEX, the architecture, directory, reference, dependency, feature, change and implementation guides, archived research status and the database setup, migration, schema and ER references. Added the detailed Predict-Lite report. The public registry, roadmap and planned links now reflect three remaining planned modules.

Extracting the display formatters required correcting relative imports. A browser assertion initially compared campus totals with the room fixture. It was corrected against the captured query results. A second check found the department summary could count an already reviewed inspection as active. Matching review versions now affect the count while scoped reads omit administrative notes and review dates. The corrected code passed the focused package run.

### 25–26. Final status and limits

| Functionality | Classification | Scope |
|---|---|---|
| Complaint data retrieval, date and location filters, recurrence, risk, ranking, trends and operational departments | Implemented and verified | Real SQL, isolated rollback fixtures |
| Advisory recommendations, supporting records, versioned review and audit | Implemented and verified | Admin and Super Admin actions, constrained staff access |
| Migration, authenticated REST API and access checks | Implemented and verified | Existing local installation, V5 to V6 and restart |
| React dashboard, analytics summary, catalog and routing | Implemented and verified | Browser replay and production build |
| Scan logic, escalation events and deduplicated in-app notification inserts | Implemented and verified | Direct invocation in the test transaction |
| Wall-clock cron firing and post-commit live notification delivery | Implemented but unverified | No overnight wait or committed test data |
| Confirmed duplicate exclusion | Partially implemented | One incident per complaint row. No source of confirmed links exists |
| Behavioural Rules | Planned | Spring event hooks exist. No configured consumer |
| Live populated administrator walkthrough | Unverified | Historical verification used temporary fixtures |

No fresh database or production deployment was tested. The local PostgreSQL 18.6 server exceeds Flyway 10.10.0's tested range. Vite warned about a large JavaScript chunk. These warnings did not prevent startup or verification. No long-term accuracy or performance claims were evaluated.
