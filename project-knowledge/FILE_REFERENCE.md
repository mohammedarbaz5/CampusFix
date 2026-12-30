# Application file reference

| File | Responsibility |
|---|---|
| [DATABASE_ACCESS_POLICY.md](DATABASE_ACCESS_POLICY.md) | Mandatory before database work across sessions. Covers owner confirmation, identity, permitted operations, recovery, resource release and reporting. |
| [Service templates](../README.md#environment-configuration) | Local loading rules, endpoints and private settings for the three services |
| [Super Admin guide](SUPER_ADMIN_PROVISIONING_GUIDE.md) | First-account provisioning, role changes and safeguards |
| [AuthService.java](../campus-backend/src/main/java/com/campusfix/AuthService.java) | Login, registration and explicit owner-configured first account |
| [application.properties](../campus-backend/src/main/resources/application.properties) | Explicit local properties import, database identity, HikariCP, Flyway and Hibernate validation |
| [pom.xml](../campus-backend/pom.xml) | Boot-managed Flyway core, PostgreSQL extension module and JPA, plus an explicit pgJDBC version |
| [User.java](../campus-backend/src/main/java/com/campusfix/User.java) | V1 column names via Spring naming, lengths, nullability, UUID, Instant and string role |
| [UserRepository.java](../campus-backend/src/main/java/com/campusfix/UserRepository.java) | Email and Google subject lookups, locks, sorted user list |
| [AccountRequestController.java](../campus-backend/src/main/java/com/campusfix/AccountRequestController.java) | Typed request validation, insert receipt, review, role restrictions and count |
| [AccountRequests.jsx](../campusfix-plus/src/pages/admin/components/AccountRequests.jsx) | Super Admin queue, requested types, explicit assignments, history and delivery controls |
| [DepartmentCatalog.java](../campus-backend/src/main/java/com/campusfix/DepartmentCatalog.java) | V3 ordered academic lookup and compatibility with earlier labels |
| [modules.js](../campusfix-plus/src/data/modules.js) | Seven module definitions, category and status data, and lookup by slug |
| [ModulesOverview.jsx](../campusfix-plus/src/pages/modules/ModulesOverview.jsx) | Search, category counts and responsive cards |
| [ModulePage.jsx](../campusfix-plus/src/pages/modules/ModulePage.jsx) | Shared details and fallback for unknown slugs |
| [Register.jsx](../campusfix-plus/src/pages/public/Register.jsx) | Student, Staff and Admin tabs, public academic catalog, validation and request confirmation |
| [RequestAccount.jsx](../campusfix-plus/src/pages/public/RequestAccount.jsx) | Shared Staff and Admin fields with operational departments and different reasons |
| [authService.js](../campusfix-plus/src/services/authService.js) | Student payload allowlist and PENDING receipt check |
| [V5](../campus-backend/src/main/resources/db/migration/V5__requested_account_type.sql) | Requested type independent of approved role |
| [V6](../campus-backend/src/main/resources/db/migration/V6__predict_lite.sql) | Complaint date index and one observation and review row per group |
| [V7](../campus-backend/src/main/resources/db/migration/V7__structured_complaint_locations.sql) | Structured location check on complaint JSON |
| [ComplaintLocation.java](../campus-backend/src/main/java/com/campusfix/ComplaintLocation.java) | Accepted location fields, normalization and display labels |
| [ComplaintSimilarity.java](../campus-backend/src/main/java/com/campusfix/ComplaintSimilarity.java) | Candidate filtering, scoring, support eligibility and suggestion persistence |
| [campus.js](../campusfix-plus/src/constants/campus.js) | Campus options, validation, request fields and legacy labels |
| [V8](../campus-backend/src/main/resources/db/migration/V8__duplicate_review_and_support.sql) | Review and support schema, photo metadata and idempotency |
| [DuplicateController.java](../campus-backend/src/main/java/com/campusfix/DuplicateController.java) | Support, decisions, corrections and metrics |
| [DuplicateRules.java](../campus-backend/src/main/java/com/campusfix/DuplicateRules.java) | Scoring rules and settings |
| [Training configuration](../campusfix-vision/configs/train_config.yaml) and [class specification](../campusfix-vision/datasets/campus_damage/data.yaml) | Transfer learning defaults and five-class taxonomy. Keep the private splits outside Git. |
| [similarity.py](../campusfix-vision/app/routers/similarity.py) | Local semantic batch and photo fingerprint |
| [vision.py](../campusfix-vision/app/routers/vision.py) and [yolo_detector.py](../campusfix-vision/app/services/yolo_detector.py) | Photo validation, bounded inference, quality, recognition and annotations |
| [mapper.py](../campusfix-vision/app/services/mapper.py) and [experiment.py](../campusfix-vision/dataset_tools/experiment.py) | Draft rules, campus classes, dataset checks and evaluation |
| [AIAnalysisCard.jsx](../campusfix-plus/src/components/ui/AIAnalysisCard.jsx) and [photoAnalysis.js](../campusfix-plus/src/utils/photoAnalysis.js) | Shared student review, selection and evidence metadata |
| [Duplicates.jsx](../campusfix-plus/src/pages/Duplicates.jsx) | Supported reports, administrative review and statistics |
| [ComplaintAnalysisRepository.java](../campus-backend/src/main/java/com/campusfix/ComplaintAnalysisRepository.java) | Date ranges, normalized grouping, SQL projections and resolution dates |
| [PredictLiteService.java](../campus-backend/src/main/java/com/campusfix/PredictLiteService.java) | Role scope, counts, sorting, advisory reviews and audit events |
| [PredictLiteScheduler.java](../campus-backend/src/main/java/com/campusfix/PredictLiteScheduler.java) | Daily comparison, Spring events and deduplicated notifications |
| [PredictLite.jsx](../campusfix-plus/src/pages/admin/PredictLite.jsx) | Filters, metrics, location frequency and shared analytics summary. See the [full file list](PREDICT_LITE.md#implementation-files) |
| [AdminAnalytics.jsx](../campusfix-plus/src/pages/admin/AdminAnalytics.jsx) | Complaint figures, empty and failed reads, priority targets and recorded resolutions |
| [Notifications.jsx](../campusfix-plus/src/pages/Notifications.jsx) | Recent updates for the signed-in user |
| [Research notes](RESEARCH_NOTES.md) | Earlier evaluation plan retained outside the UI |
| [Migration guide](../campus-backend/database/MIGRATION_GUIDE.md) | Read-only inventory, comparison, rollout and recovery |
| [ER diagram](../campus-backend/database/ER_DIAGRAM.md) | Foreign keys and cardinality |
