# Duplicate Complaint Detection

Implementation and evaluation record for 28 December 2026. **Limited availability.** Java matching, review and tracking work without a semantic model. The separate Python router has focused tests. Local MiniLM inference remains unverified. There are no measured accuracy or efficiency claims.

## 1–4. Existing system, architecture and candidate selection

Multiple students can report one fault, leading to repeated dispatches and inflated incident counts. The goal is to offer an existing repair to follow while keeping new incidents reportable. A match is a suggestion. Only administrators can link two records.

The existing Spring Boot application persists complaint JSON and routing columns in campus_complaints, original photos in campus_evidence and messages in campus_notifications. It already has role checks, assignments, status history, authentication, an audit log, Predict-Lite and Analytics. The former boolean warning had no supporter or review records. The existing FastAPI vision service handles photo assistance independently. Behavioural Rules and Campus Connect are planned.

1. The student reviews the manual or photo-generated draft. On submit React stages the original photos through the existing evidence endpoint. It reuses their keys on retry, checks the report and displays up to three matches. An abandoned draft can leave unattached evidence subject to the existing cleanup after one day.
2. Java validates the [four locations](../campus-backend/README.md#complaint-locations-and-duplicate-warnings). First Year Block and Main Block require a listed floor and an explicitly entered room. Canteen and Masjid Hall have neither. If both shared-space landmarks are supplied, they must agree after whitespace and case normalization. Historical labels remain readable. Free-text sites without a matching ID are outside structured candidate selection.
3. SQL requires the same site, applicable floor and normalized room, category and active status. SUBMITTED, UNDER_REVIEW, ASSIGNED, IN_PROGRESS and REOPENED qualify. Confirmed children, future records, RESOLVED, VERIFIED and REJECTED are excluded. A repaired asset can generate a new incident. The partial index covers active site, category and date. Recent records come first, followed by older unresolved records within the candidate cap. A busy site can exhaust that cap. There is no dedicated equipment column.
4. Java batches optional text comparisons with the existing local service. It filters conflicts, scores, ranks by score then date and returns explanations. Creation repeats selection under a transaction-scoped place and category lock. Semantic calls occur before this transaction. Newly arrived candidates use local scoring. A second lock and a unique reporter plus submission key handle retries. Reuse a key only for an unchanged draft. Accepted new complaints and review pairs commit together.

## 5–10. Text, images and confidence

The basic matcher normalizes case, punctuation, repeated whitespace, common photo boilerplate and a small English fault vocabulary. It preserves numbers and distinguishes failure phrases from positive wording. It checks recognized asset numbers, equipment words, directions, conflicting faults and negation. It takes the larger of combined token Jaccard and 30% title plus 70% description Jaccard. The issue gate needs basic overlap of at least 0.32 or semantic similarity of at least 0.68. Without shared issue words it requires semantic similarity of at least 0.72. These heuristics cannot reliably distinguish unnumbered items with identical descriptions.

The [optional Python batch route](../campusfix-vision/README.md#optional-text-similarity) uses CPU sentence-transformers/all-MiniLM-L6-v2 and cosine similarity of normalized vectors. Enable CAMPUSFIX_SEMANTIC=1 only in a compatible vision environment with sentence-transformers and the model already cached locally. The loader is local-only. Each process keeps at most 512 vectors keyed by text digest. Inputs contain up to 900 characters per item and 32 candidates. Java uses the greater of basic and semantic similarity. It records the analysis mode on submission and review. A timeout, missing model or unsupported image leaves available evidence usable. No vector database or server extension is needed.

Java computes SHA-256 on the original upload. Identical bytes score 1. For originals up to 5 MiB, FastAPI uses Pillow to calculate a 64-bit difference hash from a 9 × 8 grayscale thumbnail. Java can fall back to bounded ImageIO decoding for supported formats such as JPEG and PNG. The image factor is the best comparable pair, capped at 0.99 for perceptual similarity using 1 minus Hamming distance divided by 64. Flat images may have no usable hash. JPEG compression, lighting, framing, rotation, different decoders and visually similar equipment can affect the result. WebP perceptual matching needs a compatible decoder. Existing images without fingerprints have no backfill. Hashes alone cannot pass the issue gate. Existing object and damage labels can explain a match, with low-quality cues suppressed. They do not identify a specific asset. Original storage and the existing annotation preview remain unchanged.

Configure the following Spring properties under `campusfix.duplicates`. The record constructor checks bounds, threshold order, text weight and a weight sum of 100.

| Setting | Default | Meaning |
|---|---:|---|
| days | 30 | Recent window and time decay in days |
| candidates | 24 | Maximum selected, up to 32 |
| suggestions | 3 | Maximum returned, up to 5 |
| location / category | 30 / 15 | Required compatible location and category |
| text / image / time | 35 / 15 / 5 | Issue, original photo and recency weights |
| possible / high | 65 / 85 | Lower inclusive score thresholds |

The score is the rounded value of 100 times the weighted sum of available similarities divided by their available weights. Location and category each contribute 1 once eligible. Time decays linearly to zero by the configured day count. Missing image evidence removes its weight. LOW_MATCH is below 65 and hidden, POSSIBLE_MATCH spans 65–84 and HIGH_MATCH spans 85–100 at defaults. This engineering score is not a probability.

## 11–15. Student and administrator workflows

Use [manual reporting](http://localhost:5173/student/report) or [photo reporting](http://localhost:5173/student/report-ai). No qualifying match continues normally. A card shows the reference, title, category, location, date, status, count, score and reasons. View Complaint expands the authorized summary. Only the owner gets a link to their private report. No other student's photograph, contact fields, description, notes or identity is returned. Common contact patterns and the recorded name are masked in summary text. Arbitrary free text can still contain personal information.

Support Existing Complaint records one relationship per student and report. An in-memory, student-specific preview grant lasts 15 minutes and is bounded to 4,096 entries per process. After expiry or restart a new check may be needed. Self-support is rejected. [Supported Complaints](http://localhost:5173/student/supported) and the dashboard show progress and allow withdrawal. Withdrawal removes only the student's support for the current incident. A linked reporter still follows the original. Continue as New Complaint accepts an optional explanation and preserves review candidates. If checking fails the draft remains editable and a transient failure offers continuation. The server checks again on save.

[Duplicate Complaints](http://localhost:5173/admin/duplicates) shows ten pairs per page. Admin and Super Admin can inspect original evidence side by side, select either original, confirm, mark separate or restore independence. Decisions require a reason and current report versions. Rows lock in ID order. Only active, independent records can be linked. A child cannot be a parent and an existing parent cannot become a child. Assignment activity requires explicit acknowledgment. The child retains its assignment, photos and timeline while further lifecycle changes are blocked. Corrections restore processing. Rejected pairs remain separate. Reports have no current text-edit endpoint, so reassessment of edited pairs is outside this release.

## 16–20. Implementation inventory and API

Paths are relative to the indicated project modules.

| Area | Files |
|---|---|
| Java, campus-backend/src/main/java/com/campusfix | DuplicateRules.java, AiSimilarityClient.java, ComplaintSimilarity.java, ComplaintController.java, DuplicateController.java, EvidenceController.java, SecurityConfig.java, PortalEvents.java, ComplaintAnalysisRepository.java |
| Java tests | DuplicateRulesTest.java, PredictLitePostgresTest.java |
| Python, campusfix-vision | app/main.py, app/routers/similarity.py, tests/test_similarity.py |
| React, campusfix-plus/src | hooks/useDuplicateCheck.js, services/complaintService.js, services/notificationService.js, constants/navigation.js, routes/index.jsx, data/modules.js |
| Student and shared pages | pages/Duplicates.jsx, student/StudentReport.jsx, StudentAiReport.jsx, StudentDashboard.jsx, StudentComplaintDetail.jsx, components/report/DuplicatePanel.jsx |
| Admin and staff pages | AdminAnalytics, AdminAssignments, AdminPriorities, AdminComplaints, AdminComplaintsTable, AdminComplaintDetail, AdminDashboard, StaffDashboard, StaffTasks, StaffTaskCard, StaffTaskDetail and public RoadmapSection |
| Flyway | [V8](../campus-backend/src/main/resources/db/migration/V8__duplicate_review_and_support.sql) alongside existing V7. See [schema](../campus-backend/database/SCHEMA_OVERVIEW.md) and [relationships](../campus-backend/database/ER_DIAGRAM.md). |

Spring paths below start with /api/v1. Use the current session and X-CampusFix header for mutations.

| Method and path | Contract |
|---|---|
| POST /complaints/check-duplicates | Student report fields including title, description, category, location, optional evidence UUIDs and aiAnalysis. Returns matches with complaint summaries and evidence scores, levels and reasons, plus mode and degraded flag. The earlier singular endpoint returns a boolean only. |
| POST /complaints | Same report with optional submissionKey UUID, priority, department and difference of up to 500 characters. Saves the report and any pending pairs. |
| POST or DELETE /complaints/{id}/support | Add or withdraw personal support. No request body required. |
| GET /complaints/supported | Student summaries and linked flags. |
| GET /admin/duplicates | Query state PENDING, CONFIRMED, SEPARATE or CORRECTED and zero-based page. Includes both comparison records. |
| POST /admin/duplicates/{id}/{action} | confirm, reject or correct. Send reason, canonical ID, originalVersion and incomingVersion from updated_at, and acknowledgeWork when needed. Stale decisions return 409. |
| GET /admin/duplicates/metrics | Counts and top five supported active reports. |
| FastAPI POST /api/v1/similarity/batch | Local query string and candidates array. Returns model and scores, or 503 when unavailable. |
| FastAPI POST /api/v1/similarity/image | Base64 image bytes only. Returns a hash or null. No filesystem paths or URL retrieval. |

## 21–24. Integrations and authorization

Predict-Lite excludes only confirmed children before its other normal filters. Thresholds remain unchanged. Support counts represent impact separately. Analytics displays total rows, independent rows (total minus confirmed children), confirmed children, distinct incoming reports with pending suggestions, supported originals, support relationships, decisions and the most supported active reports. The confirmed rate divides confirmed children by all submitted records, including closed and rejected records. No rate is displayed for zero records. Pending pairs may overlap other decisions.

SecurityConfig restricts review and metrics to administrators, and support and checks to students. Staff retain existing assignment and department limits. Review changes write auth_audit and preserve the report timeline. PortalEvents reuses in-app notifications for support, linked work, corrections and status changes. The effective_support view follows the original and deduplicates students. Application signals cover potential matches, repeated submissions, support and administrative outcomes. The planned rules engine does not consume them yet. No automated disciplinary action is taken.

## 25. PostgreSQL access and historical review

The user confirmed availability and explicitly authorized V7, V8 and rollback tests. The existing application datasource used localhost port 5432. Before migration, current_database() returned campusfix_db and both current_user and session_user returned campusfix_app. The guarded Flyway run advanced V6 to V8. Later verification validated V1 through V8 with migration disabled. The four integration tests rolled back. The test processes exited and released their connections. This approval applies only to the completed work. Follow the [access policy](DATABASE_ACCESS_POLICY.md) for future access.

Existing data counts matched before and after testing. These are count checks. The intended schema and Flyway history changes persist. No administrative login, password, authentication, permission, service, pgAdmin or other database changes were made during this work.

Historical provider migrations used different roles and grants. They are outside the application schema. Only the [Spring Flyway scripts](../campus-backend/src/main/resources/db/migration/) apply to this backend.

## 26. Backend verification

The Maven package run passed 12 tests. Three location tests, three duplicate rule tests and two Predict-Lite rule tests ran alongside four opt-in PostgreSQL integration tests. The latter exercised Spring endpoints with MockMvc and real transactional records. There were no pre-existing complaints to evaluate.

- Verified login, role denial, owner-only evidence, no match, room, building and floor separation, an older active report, matching photos, fallback scoring, repeat support, withdrawal and restricted complaint access.
- Verified pending review, confirmation, conflict on repeated confirmation, linked child restrictions, status notifications, correction, rejection and audit records. Predict-Lite counts changed from two to one and back to two.
- Two isolated Python tests passed. They covered resized and brightened images, malformed or oversized inputs and the unavailable semantic encoder. Synthetic scores exercised Java semantic handling. Real embedding quality remains unknown.

## 27. Browser verification

Local Chrome used intercepted API and vision responses. The final pass covered mobile manual and photo reporting, invalid rooms, changed sites, warning review, explicit continuation, draft preservation on check failure, rechecking, support, withdrawal, loading and empty states, administrator comparison and confirmation, legacy and structured details, and desktop Predict-Lite filters. No page errors were observed. This verifies browser behavior with fixtures. No live browser-to-database session was run. Three Node tests and targeted Oxlint checks passed. The production Vite build passed with a large chunk warning (about 1.94 MB).

## 28. Errors resolved

A missing seventh JDBC binding caused an unexpected conflict response. The binding was fixed and the integration suite passed. A privacy assertion confused the scoring evidence object with private photo data. The corrected checks distinguish them and verify access denial. Missing local Python dependencies were installed in an isolated test environment. The optional model remains unavailable.

## 29. Documentation

Updated the master index, root and component guides, architecture, file directory and reference, dependencies, feature mapping, change guide, implementation status, schema overview and ER documentation. The public module and roadmap indicate limited availability. The existing access policy remains binding.

## 30. Limits and evaluation plan

- No real MiniLM or full vision model run, production deployment, fresh-install rehearsal, concurrent load benchmark or exhaustive role and assignment matrix was performed. Browser checks used fixtures. Historical photos without fingerprints have no backfill. The test database had none.
- Candidate limits can omit older matches. English vocabulary and hard location boundaries can miss paraphrases or misclassified reports. Similar equipment can produce misleading photo matches. Free text can contain identifying information despite masking. Administrators must inspect evidence before deciding.
- For evaluation, collect authorized, de-identified pairs with independent human labels and adjudicate disagreements. Include repeated incidents, similar equipment in separate rooms and distinct issues at one site. Split by incident and time to avoid leakage. Tune thresholds on validation data and freeze them before testing. Measure candidate recall, top-three recall, precision, recall, F1, false-positive and false-negative rates and mean and p95 latency. Compare lexical, image and semantic variants on the same held-out cases. Track confirmations and support separately from ground truth. No accuracy percentage is established.

## 31. Final status

| Classification | Scope |
|---|---|
| Implemented and verified | Structured filtering, lexical and image scoring, fallback, review and correction, support, authorization checks and Predict-Lite counting in the tested cases. Browser flows verified against fixtures. |
| Implemented but unverified | Live MiniLM inference, live Java to FastAPI integration, full browser integration, concurrency under contention and untested role combinations. |
| Partially implemented | Behavioural Rules integration publishes events. Downstream rule evaluation remains future work. |
| Planned | Labeled evaluation, threshold calibration and performance benchmarking. |
| Blocked | Real semantic verification requires the optional local dependencies and model weights. Field accuracy evaluation requires labeled cases. |

The core workflow is available for limited use. Similarity alone never discards a complaint.
