# Feature and storage map

| Feature | Application files | Storage |
|---|---|---|
| Account access and roles | AuthService, AccountService, User, Role, UserRepository | V1 campus_users |
| Sessions and refresh | SessionService, Tokens | V1 auth_sessions, refresh_tokens |
| Recovery and invitations | PasswordService, InvitationController | V1 password_resets, invitations |
| Administrative events | AuditLog, AccountController | V1 auth_audit |
| Complaints, timeline, assignment and AI report fields | ComplaintController | V2 campus_complaints, relational routing fields and JSON serialized as text |
| Structured locations and duplicate warnings | Step2Location, campus.js, useDuplicateCheck, complaintService, ComplaintLocation, ComplaintSimilarity | V7 check on the V2 complaint body. [V8](DUPLICATE_DETECTION.md) persists submitted pairs and support. The preview is transient. |
| Uploads | EvidenceController | V2 campus_evidence, V3 indexes |
| Notifications | Notifications.jsx, NotificationDropdown.jsx, notificationService.js, PortalEvents | V2 campus_notifications, V3 index |
| Student tab and direct registration | Register.jsx, authService.js, AuthController, AuthService, DepartmentCatalog | V3 academic catalog → V1 student account |
| [Predict-Lite](PREDICT_LITE.md) | PredictLite.jsx, PredictCharts, PredictIssues, AdminAnalytics, PredictLiteController, PredictLiteService and PredictLiteScheduler | V2 reports and alerts, V3 operational departments, V6 review state and complaint date index |
| Staff and Admin tabs | Register.jsx, RequestAccount.jsx, authService.js, AccountRequestController | V4 pending request and V5 requested_type |
| [Super Admin provisioning](SUPER_ADMIN_PROVISIONING_GUIDE.md) | AuthService, AdminUsers.jsx, AccountController, AccountService | V1 campus_users, auth_sessions and auth_audit |
| Super Admin approval | AdminDashboard.jsx, AccountRequests.jsx, AccountRequestController, InvitationController | V4 decision and invitation, with roles constrained by V5 request type |
| Activation | AcceptInvite.jsx, InvitationController, RecoveryMail | invitations and V4 delivery_status |
| Password changes | ChangePassword.jsx, usePasswordPolicy.js, PasswordService | V1 hashes and session revocation |

For missing and future functionality see [schema boundaries](../campus-backend/database/SCHEMA_OVERVIEW.md). These mappings describe code coverage, not live verification.

## Approved modules

| Approved module | Current scope |
|---|---|
| Complaint Management | Implemented reporting, evidence, locations, assignment, SLA tracking, notifications and resolution |
| Enhanced AI Issue Detector | Partial. [Photo analysis](../campusfix-vision/README.md), quality checks, object context and reviewable drafts. The campus model awaits reviewed training data. |
| Duplicate Complaint Detection | Partial. Text and photo comparisons, support, following, administrator decisions and corrections. Optional local semantic model unverified |
| Predict-Lite | Implemented complaint trends, recurring issues, maintenance hotspots, inspection reviews and administrator alerts |
| Campus Connect — Lost & Found Registry | Planned reports, matching, ownership checks, claims and returns |
| Behavioural Rules | Planned configurable escalation, reminders, alerts and execution history |
| Analytics Dashboard | Partial. Complaint charts, resolution metrics and a Predict-Lite summary are available. Duplicate statistics are available. Lost item statistics remain planned |

StudentReport and StudentAiReport use the complaint service. Step3Evidence and StudentAiReport call visionService and share AIAnalysisCard and the photoAnalysis helpers. AdminAnalytics and AdminCharts use complaint records and show empty states for missing data. StudentCharts uses the latest six calendar months. The two planned entries have public descriptions only.
