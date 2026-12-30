# CampusFix+ frontend

The React client connects students, maintenance staff and administrators to the Spring API. See the [project overview](../README.md) for feature status, the [developer index](../MASTER_INDEX.md) for architecture and the [database policy](../project-knowledge/DATABASE_ACCESS_POLICY.md) before opening a live portal or running integration checks.

## Local setup

Use Node.js 22.12+ or 24 and npm. From `campusfix-plus/` run

```sh
npm ci
npm run dev
```

Open [localhost:5173](http://localhost:5173) after the [Java API](../campus-backend/README.md) is available. On Windows use `npm.cmd` if required. The app expects an exact browser origin for credentialed requests. Keep the same hostname and port as Spring's `FRONTEND_ORIGIN`.

Vite reads optional `.env.local` in this directory at startup and build time. Use [.env.example](.env.example) for a new installation. All `VITE_` values are public. Store credentials only on the server.

| Variable | Code default | Client |
| --- | --- | --- |
| `VITE_API_URL` | `http://localhost:8080/api/v1` | [apiClient.js](src/services/apiClient.js) includes cookies, the in-memory access token and request headers. |
| `VITE_VISION_API_URL` | `http://localhost:8000` | [visionService.js](src/services/visionService.js) appends the vision endpoint. The template explicitly selects IPv4 loopback to match FastAPI. |

## Account access

Students [register](http://localhost:5173/register) directly. Staff and Admin submit requests for Super Admin review and set a password after approval through a single-use invitation. See the [account workflow](../campus-backend/README.md#account-requests) and [provisioning guide](../project-knowledge/SUPER_ADMIN_PROVISIONING_GUIDE.md). No demo login is supplied.

## Complaint lifecycle

1. Students enter issue details, a [structured location](src/constants/campus.js), optional evidence and a final review. The [photo-assisted form](src/pages/student/StudentAiReport.jsx) can suggest editable fields. Students can also [report manually](src/pages/student/StudentReport.jsx).
2. Both flows stage evidence and check for [similar open complaints](../project-knowledge/DUPLICATE_DETECTION.md). Students may follow a report or continue with their own.
3. Admins review, assign or reject reports. Staff can start assigned tasks, request review and record completion. The student can verify a repair or reopen the complaint.
4. [Status badges](src/constants/statuses.js) cover submitted, under review, assigned, in progress, resolved, verified, reopened and rejected states. The [Java controller](../campus-backend/src/main/java/com/campusfix/ComplaintController.java) enforces transitions and access.

## Working in the client

| Area | Starting point |
| --- | --- |
| Public pages and role-restricted portals | [Routes](src/routes/index.jsx), [layouts](src/components/layout/), [auth context](src/context/AuthContext.jsx) |
| Approved features and roadmap | [Module catalog](src/data/modules.js), [module pages](src/pages/modules/) |
| Shared UI | [Components](src/components/ui/), [hooks](src/hooks/), [Tailwind CSS](src/index.css) |
| Student, staff and administrator views | [Student](src/pages/student/), [Staff](src/pages/staff/), [Admin](src/pages/admin/) |
| Complaint comparisons and analytics | [Duplicates](src/pages/Duplicates.jsx), [AdminAnalytics](src/pages/admin/AdminAnalytics.jsx), [Predict-Lite](../project-knowledge/PREDICT_LITE.md) |
| API adapters and notifications | [Services](src/services/), [notifications](src/pages/Notifications.jsx) |

The frontend uses React Router, Axios, Recharts, Lucide icons and Inter. The Vite build uses the React and Tailwind plugins. Keep [package-lock.json](package-lock.json) aligned with [package.json](package.json).

## Offline checks

```sh
node --test scripts/campus-location.test.js scripts/photo-analysis.test.js
npm run lint
npm run build
```

The Node tests cover location validation, labels, draft selection and evidence metadata. `npm run preview` serves a local build. Opening the running application can initiate session and API requests.
