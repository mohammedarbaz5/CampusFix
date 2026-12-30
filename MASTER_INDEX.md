# CampusFix+ developer index

**Read the [mandatory database access policy](project-knowledge/DATABASE_ACCESS_POLICY.md) first.** It governs every module and session. The owner must confirm availability for each task before live access, including application startup and integration tests.

Start with the [three-service installation guide](README.md#installation), [local database setup](campus-backend/database/README.md) and [current verification status](project-knowledge/IMPLEMENTATION_STATUS.md). The Spring Boot module is campus-backend. Its [Flyway directory](campus-backend/src/main/resources/db/migration/) is the sole executable schema source.

| Task | Reference |
|---|---|
| Review the seven modules and their status | [Feature map](project-knowledge/FEATURE_FILE_MAPPING.md#approved-modules) · [Registry](campusfix-plus/src/data/modules.js) |
| Maintain the Enhanced AI Issue Detector | [Local setup, response contract and training review](campusfix-vision/README.md) · [Checks and limits](project-knowledge/IMPLEMENTATION_STATUS.md#enhanced-ai-issue-detector) |
| Maintain Predict-Lite and verify its behavior | [Analysis and API](project-knowledge/PREDICT_LITE.md) · [Checks](project-knowledge/IMPLEMENTATION_STATUS.md#predict-lite) · [V6](campus-backend/src/main/resources/db/migration/V6__predict_lite.sql) |
| Review tables and dependencies | [Schema](campus-backend/database/SCHEMA_OVERVIEW.md) · [ER diagram](campus-backend/database/ER_DIAGRAM.md) |
| Maintain complaint locations and duplicate warnings | [API](campus-backend/README.md#complaint-locations-and-duplicate-warnings) · [Picker rules](campusfix-plus/src/constants/campus.js) · [V7](campus-backend/src/main/resources/db/migration/V7__structured_complaint_locations.sql) · [Checks](project-knowledge/IMPLEMENTATION_STATUS.md#structured-complaint-locations) |
| Maintain Duplicate Complaint Detection | [Implementation, evaluation and verification](project-knowledge/DUPLICATE_DETECTION.md) · [V8](campus-backend/src/main/resources/db/migration/V8__duplicate_review_and_support.sql) |
| Reconcile an installation or add V9 | [Migration guide](campus-backend/database/MIGRATION_GUIDE.md) |
| Configure auth and portal services | [Backend](campus-backend/README.md) · [Super Admin provisioning](project-knowledge/SUPER_ADMIN_PROVISIONING_GUIDE.md) |
| Configure service endpoints and secrets | [Environment configuration](README.md#environment-configuration) · [Frontend](campusfix-plus/README.md) · [Vision models and licenses](campusfix-vision/README.md#model-setup) |
| Maintain the three registration tabs | [Registration](campusfix-plus/src/pages/public/Register.jsx) · [Request fields](campusfix-plus/src/pages/public/RequestAccount.jsx) · [V5](campus-backend/src/main/resources/db/migration/V5__requested_account_type.sql) |
| Review account approvals and password limits | [Account workflow](campus-backend/README.md#account-requests) · [Tests](project-knowledge/IMPLEMENTATION_STATUS.md) |
| Understand startup | [Architecture](project-knowledge/SYSTEM_ARCHITECTURE_GUIDE.md) · [Dependencies](project-knowledge/FILE_DEPENDENCY_MAP.md) |
| Find a file or feature | [Directory map](project-knowledge/FILE_DIRECTORY_MAP.md) · [File reference](project-knowledge/FILE_REFERENCE.md) · [Features](project-knowledge/FEATURE_FILE_MAPPING.md) |
| Review the UI cleanup and verification | [Implementation report](project-knowledge/IMPLEMENTATION_STATUS.md#unified-registration-and-ui-cleanup) · [Archived research proposal](project-knowledge/RESEARCH_NOTES.md) |
| Maintain the schema | [Change guide](project-knowledge/WHERE_TO_MAKE_CHANGES.md) |
