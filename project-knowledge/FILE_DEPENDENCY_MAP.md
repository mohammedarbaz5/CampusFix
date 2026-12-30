# Application dependencies

## Service boundaries

- The [Vite settings](../campusfix-plus/.env.example) select the Spring API for authenticated requests and FastAPI for optional photo analysis. The frontend build needs neither server.
- [Spring configuration](../campus-backend/src/main/resources/application.properties) imports local Java properties. HikariCP guards the PostgreSQL target. Flyway owns schema changes. Review [startup effects](../campus-backend/database/MIGRATION_GUIDE.md) and [privileged provisioning](SUPER_ADMIN_PROVISIONING_GUIDE.md) before live work.
- Java's AiSimilarityClient targets `127.0.0.1:8000` independently of Vite. FastAPI reads [vision settings](../campusfix-vision/app/config.py) and [local model files](../campusfix-vision/README.md#model-setup). Training needs the class specification, authorized splits, review manifest and base checkpoint. The portal has no runtime dependency on a training dataset.

## Schema dependencies

- V1 creates campus_users before auth_sessions and password_resets. refresh_tokens requires auth_sessions. invitations and auth_audit are independent.
- V2 requires campus_users for reporter, assignee, evidence owner and notification recipient. campus_complaints precedes evidence and notifications.
- V3 (catalog) creates campus_departments and inserts its public catalog. Its indexes depend on V2 evidence and notification tables.
- V4 references V1 users and invitations plus V3 operational departments. AccountRequestController calls InvitationController inside the review transaction. RecoveryMail handles the activation event after commit. React polls the restricted count independently of complaint notifications.
- V5 adds requested_type to the V4 request table. Register and RequestAccount → authService.submitAccountRequest → AccountRequestController → PENDING. The Super Admin queue reads requested_type independently of assigned_role. Approval validation checks both the reviewer and the proposed assignment before issuing an invitation.
- V6 indexes V2 complaint dates and references V1 reviewers. PredictLite and AdminAnalytics → usePredictLite → predictLiteService → SecurityConfig → PredictLiteController → PredictLiteService → ComplaintAnalysisRepository. The repository reads V2 complaints, V3 operational codes and V6 state. Reviews update V6 state and V1 audit entries. PredictLiteScheduler reuses the same aggregation and thresholds to publish Spring events and V2 notifications via PortalEvents. See [Predict-Lite](PREDICT_LITE.md).
- V7 checks the V2 complaint body. Both reporting forms use Step2Location and campus.js. The complaint service uses the same location payload for the duplicate check and submission. ComplaintController validates both with ComplaintLocation. Both preview and creation use ComplaintSimilarity.
- V8 adds complaint_support, effective_support, duplicate_reviews and image fingerprints. DuplicatePanel → useDuplicateCheck → ComplaintController → ComplaintSimilarity → DuplicateRules. AiSimilarityClient calls the existing vision router. DuplicateController writes decisions, PortalEvents and AuditLog entries. ComplaintAnalysisRepository excludes confirmed children.
- Registration reads Register.jsx → authService.js → AuthController → DepartmentCatalog → campus_departments. AuthService resolves student input before UserRepository inserts a user. Legacy department text is preserved.
- DataSource → Flyway → JPA validation → application access. See [FK diagram](../campus-backend/database/ER_DIAGRAM.md) and [scope](IMPLEMENTATION_STATUS.md).

## Module discovery

The registry in campusfix-plus/src/data/modules.js feeds ModulesOverview and ModulePage. The historical research notes have no runtime dependencies. Its PLANNED_MODULES subset feeds the homepage preview, RoadmapSection and the navigation list shared by Sidebar and MobileDrawer. These pages require no new storage or dedicated API. See the [approved modules](FEATURE_FILE_MAPPING.md#approved-modules).
