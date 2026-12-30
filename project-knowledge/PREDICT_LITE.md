# Predict-Lite implementation report

Predict-Lite helps a campus maintenance team decide where to inspect next. A high priority means repeated reports warrant attention. The analysis cannot establish physical danger, an equipment failure probability or a failure date. Decisions about repairs and spending remain with the responsible people.

[Developer index](../MASTER_INDEX.md) · [Verification record](IMPLEMENTATION_STATUS.md#predict-lite) · [Schema](../campus-backend/database/SCHEMA_OVERVIEW.md) · [ER diagram](../campus-backend/database/ER_DIAGRAM.md)

## 1–2. Complaint infrastructure and available history

ComplaintController persists a single row in campus_complaints for each report. The primary key is id. The table also has reporter, assignee, department, created_at (timestamptz) and body (serialized JSON text). The body holds title, description, category, priority, status, location, the timeline, resolved_at, verified_at and optional ai_analysis. Both reporting forms submit the selected category. A photo suggestion contributes only if the submitted category reflects it. Review links go to the existing access-controlled complaint pages.

At local verification, campusfix_db had one user, zero active administrators and zero complaints. V8 adds canonical relationships and support. There is no dedicated asset catalog or deployed Behavioural Rules engine. No historical cases were invented for the application. The opt-in tests use controlled records inside a transaction that rolls back.

## 3. Architecture

The Spring Boot application uses the existing Hikari datasource, Spring Security JWT principal and JdbcTemplate family. Spring Data JPA continues to manage accounts. PostgreSQL filters, parses and groups reports. Java calculates risk and trends, produces recommendations, enforces access and coordinates reviews and notifications. React reads DTOs through the shared Axios client and renders Recharts. The public module page describes the feature without disclosing maintenance data.

## Implementation files

### 4. Backend

Paths below are relative to campus-backend. The Java package is src/main/java/com/campusfix.

| Change | Files | Responsibility |
|---|---|---|
| Added | PredictLiteController.java, PredictLiteQuery.java | Endpoints, validated dates, filters and paging |
| Added | ComplaintAnalysisRepository.java | JDBC projections and grouping |
| Added | PredictLiteProperties.java, MaintenanceRisk.java, ComplaintTrend.java | Validated configuration, priorities, calendar buckets and comparisons |
| Added | PredictLiteService.java, PreventiveRecommendation.java | Scope, metrics, ranking, explanations, actions and review transactions |
| Added | PredictLiteScheduler.java | Daily comparisons and events |
| Changed | SecurityConfig.java, PortalEvents.java | API authorization and administrator alerts |
| Changed | src/main/resources/application.properties | Rules and cron schedule |
| Added | src/main/resources/db/migration/V6__predict_lite.sql | Date index, decision and observation state |
| Added | src/test/java/com/campusfix/PredictLiteRulesTest.java and PredictLitePostgresTest.java | Unit checks and opt-in transactional integration checks |

### 5. Frontend

Paths below are relative to campusfix-plus/src.

| Change | Files |
|---|---|
| Added | pages/admin/PredictLite.jsx, pages/admin/components/PredictCharts.jsx and PredictIssues.jsx |
| Added | hooks/usePredictLite.js, services/predictLiteService.js, utils/predictLite.js |
| Changed | pages/admin/AdminAnalytics.jsx, routes/index.jsx, constants/navigation.js, components/common/NavIcon.jsx |
| Changed | components/layout/Sidebar.jsx, MobileDrawer.jsx and DynamicBreadcrumbs.jsx |
| Changed | data/modules.js, pages/public/components/ModulesPreviewSection.jsx and RoadmapSection.jsx, pages/system/DesignSystem.jsx |

## 6–7. Queries and storage

- The date predicate runs on the indexed creation timestamp. Staff department checks run before JSON parsing. The common source excludes future reports, REJECTED records and empty categories. RESOLVED and VERIFIED count as resolved. A REOPENED report is currently unresolved, even if a previous resolution date exists.
- The historical query uses grouping sets for overall, interval, category and operational department counts. Frequency queries use an allowlisted grouping level and SQL limit and offset. A missing building contributes to historical totals but cannot create a location group.
- The risk query groups one row per normalized place and category in a bounded window. It returns counts, first and latest dates, the latest complaint ID, latest known operational assignment, an incident fingerprint and matching review state. Java ranks and pages these grouped rows. The number of groups affects memory use. The detail query pages only ID, dates, current status, department and resolution timestamps.
- V6 adds complaint_created_at_idx because existing indexes only covered the ID, reporter, assignee and department. The service reads category and location from JSON after range restriction. No speculative JSON indexes were added.
- V6 creates predict_lite_state with group_id as primary key, observed risk and recurrence, review version, decision, dismissal reason, reviewer FK and timestamps. The group key is a deterministic digest of normalized place and category. Membership is recalculated. No complaint data is copied into the table. Flyway owns the schema and Hibernate validates its mappings. V7 adds the structured location check to the complaint body.

## 8–10. Recurrence, risk and hotspots

A report counts once by its unique complaint row. Prefer buildingId, floorId and roomId if supplied, otherwise use the existing labels. Normalize surrounding and repeated whitespace and case. Keep categories separate. New reports use the building ID and, for blocks, floor ID and normalized room number. Canteen and Masjid Hall each form one place regardless of directions. For legacy entries with no room, a landmark can distinguish places. The SPECIFIC frequency view also distinguishes landmark text within rooms and at standalone sites. Free-form spot notes can vary. A repeated category at one place need not indicate the same asset.

By default, two complaints in a rolling 30 UTC calendar days establish recurrence. The rolling assessment always ends today. Changing the chart period leaves that assessment in place.

| Count | Priority | Advice |
|---|---|---|
| 0–1 | LOW | Routine monitoring |
| 2–3 | MODERATE | Schedule an inspection |
| 4–5 | HIGH | Recommend preventive maintenance |
| 6+ | CRITICAL | Prioritize investigation by the responsible department |

Only observed groups appear. HIGH and CRITICAL groups are hotspots. Ordering is descending priority, complaint count and latest date, then stable group ID. Distinct high-risk locations count a place once across both priorities and all categories.

The following settings live under campusfix.predict-lite in application.properties.

| Setting | Default | Meaning |
|---|---|---|
| enabled | true | Disabling returns 404 on authorized reads and skips scans |
| analysis-window-days | 30 | Risk window, 1–366 days |
| recurring-threshold | 2 | Minimum 2, independent of priority |
| moderate-threshold, high-threshold, critical-threshold | 2, 4, 6 | Strictly increasing, starting at 2 or higher |
| trend-tolerance-percent | 5 | Finite percentage from 0 inclusive to 100 exclusive |
| cron | 0 0 3 * * * | 03:00 UTC daily. A dash disables scheduling |

## 11. Historical trends

Date ranges include both endpoints in UTC. SQL uses midnight at the start through the next midnight after the end, excluding future timestamps. The current day is incomplete. Comparisons use the immediately preceding equal number of calendar days. A first or last week or month can be partial. Weekly buckets start Monday. The first displayed date is clipped to the requested start. Missing buckets count zero.

With a positive previous count, percentage change is 100 × (current − previous) / previous. Absolute change within tolerance is STABLE. Larger changes use INCREASING or DECREASING. The returned percentage is rounded to two decimals. A zero baseline yields INSUFFICIENT_DATA and a null percentage. These are descriptive counts without statistical confidence claims.

## 12. Department analysis

The six operational codes come from campus_departments. Unknown or absent assignments appear as UNASSIGNED. Academic registration departments are excluded. Historical volumes follow each report's current department. A cross-department location and category group has one responsible department, the latest known operational assignment in the risk window. Filtering administrator risk by department selects these whole groups, preserving their complaint counts. Individual supporting complaints may therefore include earlier assignments. Staff statistics always begin with their own department's rows.

The summary includes total, resolved, unresolved, trend, recurring groups, high and critical location counts, risk distribution, hotspots and active inspections. The department chart counts groups. A place can have multiple categories. No risk label is assigned to an entire department or employee.

## 13. Duplicate handling

[V8](DUPLICATE_DETECTION.md) records a child ID only for a confirmed link. ComplaintAnalysisRepository excludes those IDs before aggregation. Supporters never create complaint rows. Pending, separate and corrected pairs count independently subject to normal filters. Repaired equipment can fail again. The original incident retains its own date and department.

## 14. Advisory recommendations and review

PreventiveRecommendation maps ELECTRICAL to connections and equipment, PLUMBING to fixtures, CIVIL to infrastructure, FURNITURE to repair or replacement assessment, IT_NETWORK to network and equipment checks, CLEANLINESS to sanitation schedules, HVAC to ventilation and controls, SAFETY to site inspection and OTHER or unknown categories to general inspection. LOW uses routine monitoring. Advice includes the location, category, count, window, priority and resolved versus open counts. Prior repairs and open work influence suggested follow-up.

Each group has one current recommendation. OPEN and ACKNOWLEDGED inspections at MODERATE or above contribute to the inspection card. REVIEWED and DISMISSED end the current review. Acknowledgment can precede either outcome. Dismissal requires a nonblank reason. A decision matches only the same incident membership, resolved count, priority, responsible department and window length. Changed conditions surface a new OPEN assessment. Review writes lock the state row, reject stale or terminal decisions and append a transition to auth_audit. The current dismissal reason remains in the state row. The audit log records group, actor, action and risk. No repair, expense or complaint is automatically authorized or created.

## 15. API contract

All paths below are relative to /api/v1/predict-lite and use the existing authenticated client.

| Method and path | Response |
|---|---|
| GET /overview | updatedAt, historical and risk dates, riskDays, recurringThreshold, staffScope, summary, trend, departments, categories |
| GET /trends | comparison with current, previous, direction and nullable percentageChange, previousFrom, previousTo, points with date and count |
| GET /departments | Department summaries and distributions |
| GET /frequency | Page of location, category and complaintCount rows, sorted by count |
| GET /recurring-issues | Groups meeting the configured recurrence threshold |
| GET /hotspots | HIGH and CRITICAL groups only |
| GET /recommendations | All current groups, including LOW monitoring |
| GET /hotspots/{id} | Hotspot issue, selected-period trend and paginated risk-window history |
| GET /recommendations/{id} | Same detail for any current group |
| POST /recommendations/{id}/review | Updated assessment. Send the returned version and status ACKNOWLEDGED, REVIEWED or DISMISSED. Send reason only when dismissing, up to 500 characters. Include X-CampusFix header value 1 |

GET filters include days (7, 30, 90 or the configured default), or inclusive ISO from and to dates up to 366 days ending no later than today. Use one date mode. The API defaults to the configured window. The dashboard selects 30 days initially. The bucket parameter accepts DAILY, WEEKLY or MONTHLY. Other filters are department, category, building, floor and room. For structured locations, send the [site and floor IDs](../campus-backend/README.md#complaint-locations-and-duplicate-warnings) as building and floor. The frequency endpoint adds level BUILDING, FLOOR, ROOM or SPECIFIC. Use page starting at 0 and size 1–100, default 10, for lists, history and frequency. The three assessment lists also accept q, risk and sort (risk, count, latest or location). List and history pages contain items, page, size and total. Frequency returns an array.

The group ID contains 64 lowercase hex characters. An issue includes location, category, department, complaintCount, resolvedCount, unresolvedCount, firstComplaint, latestComplaint, analysisWindowDays, recurring, riskLevel, riskExplanation, action, recommendation, version, reviewStatus, reason and reviewedAt. Error responses follow the existing message convention. Invalid inputs return 400, missing authentication 401, forbidden access 403, absent or inaccessible groups 404 and stale reviews 409.

## 16–17. Scheduled analysis and notifications

The scheduled job compares current groups with their last observation, serializing writers on the state table during the scan. New HIGH or CRITICAL groups and HIGH to CRITICAL transitions trigger existing in-app notifications for active Admin and Super Admin users. Each alert links to the latest underlying complaint. The long-poll event fires after commit. Changes within the same priority do not repeat alerts. Falling below a threshold or leaving the window resets the observation for a later rise. On-demand reads do not send alerts. Changes between scans can be missed. There is no delivery backfill for administrators added later.

Spring application events use RECURRING_ISSUE, HOTSPOT_IDENTIFIED, RISK_INCREASED and CRITICAL_RECOMMENDATION. A future Behavioural Rules consumer can subscribe after commit. There is no configurable rules engine today.

## 18–20. Dashboard, authorization and database boundaries

- Admin and Super Admin can use /admin/predict-lite and the summary on /admin/analytics. Staff, Maintenance Staff and Department Staff with an operational department can open /staff/predict-lite. Their read-only view excludes other departments, administrative dismissal text and review timestamps. A matching decision affects their active inspection count only when the same report set and assessment are visible. Students have no Predict-Lite access.
- Dashboard cards measure recurring groups, distinct high-risk locations, hotspot groups and active recommended inspections. Filters apply when submitted. Charts show historical frequency, category counts, recurring and high-risk groups by department, and risk distribution. Lists support search, ranking, risk filtering, paging and linked details. The existing complaint controller checks linked records again. Responses omit reporter identities, descriptions, internal notes, evidence and actor information.
- Only the unprivileged campusfix_app account on localhost:5432/campusfix_db is permitted. Manual checks begin with SELECT current_database(), current_user, session_user and the local endpoint and role checks in the [migration guide](../campus-backend/database/MIGRATION_GUIDE.md). Hikari checks every physical connection before application or Flyway work. No additional database, privileged connection or extension was used.

## 21–26. Verification, documentation and completion

See the [dated implementation record](IMPLEMENTATION_STATUS.md#predict-lite) for backend and browser results, documentation changes, resolved issues, the status of each integration and remaining limitations. The opt-in integration test requires [task-specific owner confirmation](DATABASE_ACCESS_POLICY.md) before connecting, even though it rolls back. It assumes V8 is already installed. From campus-backend on Windows use the following focused command with the normal local environment.

```powershell
.\mvnw.cmd "-Dtest=PredictLiteRulesTest,PredictLitePostgresTest" "-Dcampus.verify=true" test
```

The integration test verifies identity and Flyway history. It only migrates with the separate migration flag. Bootstrap and scheduled tasks are disabled. It invokes scans directly and rolls back its transaction. Keep the existing datasource guard in place.
