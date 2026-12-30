# Repository directory map

```text
README.md                            installation, service URLs, roles and limits
MASTER_INDEX.md                      navigation for contributors
AGENTS.md                            standing database instructions
LICENSE                              project license
campus-backend/
  .env.example                       local properties template without credentials
  .mvn/wrapper/                      wrapper distribution configuration
  mvnw, mvnw.cmd, pom.xml            build entry points and dependency management
  database/                          setup, schema overview, ER diagram and migration guide
  src/main/java/com/campusfix/       entity, JPA repository, services and JDBC controllers
  src/main/resources/
    application.properties           datasource and startup policy
    db/migration/                    only executable schema directory
      V1__accounts_and_sessions.sql
      V2__portal_access.sql
      V3__department_catalog_and_portal_indexes.sql
      V4__account_requests.sql
      V5__requested_account_type.sql
      V6__predict_lite.sql
      V7__structured_complaint_locations.sql
      V8__duplicate_review_and_support.sql
  src/test/java/com/campusfix/       auth, location, duplicate and Predict-Lite checks
campusfix-plus/
  .env.example                       public API and vision URLs
  package.json, package-lock.json    npm scripts and resolved dependencies
  scripts/                           offline Node tests
campusfix-plus/src/                  React registration and API adapters
  data/modules.js                    approved module catalog and statuses
  pages/modules/                     catalog, category filters and shared details
  pages/public/components/           module previews and roadmap
  pages/public/                      Register, RequestAccount, Login and activation
  constants/campus.js                location options, validation and labels
  hooks/useDuplicateCheck.js         staged uploads and ranked suggestions
  pages/Duplicates.jsx               support, comparison and analytics
  pages/student/components/report/   DuplicatePanel and shared location form
  pages/Notifications.jsx            shared authenticated notification list
  components/layout/                 public menus, footer and portal navigation
  routes/index.jsx                   public links and protected portal routes
  pages/admin/PredictLite.jsx        shared administrative and department dashboards
  pages/admin/components/            PredictCharts, PredictIssues and account review
  services/predictLiteService.js      Axios queries and decisions
  hooks/usePredictLite.js            request cancellation and retry
  utils/predictLite.js               display labels and UTC dates
  hooks/usePasswordPolicy.js         shared password creation rules
campusfix-vision/
  .env.example, app/config.py        FastAPI settings
  requirements.txt, run.py           dependencies and Uvicorn entry point
  app/routers/                       vision and similarity endpoints
  app/services/                      OpenCV checks, local YOLO and draft mapping
  datasets/campus_damage/data.yaml   class order and split paths
  configs/, dataset_tools/           training, review and evaluation
  docs/, tests/                      data collection and offline tests
project-knowledge/DATABASE_ACCESS_POLICY.md   mandatory before database work
project-knowledge/SUPER_ADMIN_PROVISIONING_GUIDE.md   owner-managed access
project-knowledge/DUPLICATE_DETECTION.md   implementation and verification
project-knowledge/RESEARCH_NOTES.md  archived objectives, evaluation and limitations
```

Keep credentials and local build artifacts out of this inventory. [File reference](FILE_REFERENCE.md)
