# CampusFix+ — AI-Powered Smart Campus Complaint Management System

CampusFix+ helps students report campus faults and follow repairs. A student can photograph a leaking ceiling, mark its location, review similar reports and follow an existing repair. Administrators assign work to staff and use complaint history to decide where to inspect next.

[Installation](#installation) · [Registration and access](#registration-and-access) · [Developer index](MASTER_INDEX.md) · [Verification record](project-knowledge/IMPLEMENTATION_STATUS.md)

> **Before database work**, read the [database access policy](project-knowledge/DATABASE_ACCESS_POLICY.md). Agents must wait for the owner to open pgAdmin and confirm availability for the current task before starting Spring Boot, running database tests or using a live portal. The owner controls pgAdmin.

## Core features

Status describes the implementation in this branch. The [feature map](project-knowledge/FEATURE_FILE_MAPPING.md#approved-modules) links the source files and storage behind each workflow.

| Feature | Status | What you can do |
| --- | --- | --- |
| Complaint Management | Implemented | Report faults, attach evidence, assign staff, track deadlines and notifications, verify or reopen a repair. |
| Enhanced AI Issue Detector | Partial | Check photo quality, inspect marked regions and edit suggestions. Campus-specific defect recognition still needs reviewed training data and evaluation. |
| Duplicate Complaint Detection | Partial | Compare location, wording and photos, follow reports and review or correct links. Optional semantic matching remains unverified. |
| Predict-Lite | Implemented | Review recurring problems, trends and maintenance hotspots. Staff see their assigned department. |
| Campus Connect — Lost & Found Registry | Planned | The proposal covers item reports, matching, claims and returns. |
| Behavioural Rules | Planned | The proposal covers configurable reminders, escalations and execution history. |
| Analytics Dashboard | Partial | View complaint charts, resolution metrics, duplicate statistics and a Predict-Lite summary. Lost and found metrics await the registry. |

## System architecture

```mermaid
flowchart LR
    UI["React in the browser"] -->|Accounts, reports and evidence| API["Spring Boot"]
    API -->|JPA and JDBC| DB[("PostgreSQL")]
    UI -->|Optional photo analysis| AI["FastAPI on loopback"]
    API -->|Optional text and image comparison| AI
    API -->|Invitations and recovery| SMTP["Configured mail server"]
```

Spring Security enforces roles and record access. PostgreSQL stores the original evidence with the complaint records. The vision service processes the selected image separately. It has no database connection. The student can continue manually if analysis fails.

## Project structure and technology

| Directory | Contents |
| --- | --- |
| [campusfix-plus/](campusfix-plus/) | React 19, JavaScript, Vite 8, Tailwind CSS 4, React Router, Axios and Recharts |
| [campus-backend/](campus-backend/) | Java 21, Spring Boot 3.3.5, Spring Security, JWT, Spring Data JPA, Hibernate, pgJDBC 42.7.15, PostgreSQL and Flyway |
| [campusfix-vision/](campusfix-vision/) | Python, FastAPI, PyTorch, Ultralytics YOLOv8, OpenCV, Pillow, optional Sentence Transformers, dataset tools and evaluation scripts |
| [project-knowledge/](project-knowledge/) | Architecture, feature guides, database policy and verification history |

## Installation

Use Git, JDK 21, Node.js 22.12+ or 24 with npm, and a dedicated local PostgreSQL installation. The Maven wrapper downloads Maven 3.9.16 on first use. For vision use Python 3.11 with `venv` and pip. CPU inference is supported. CUDA is optional. Package downloads need network access or a populated cache.

Clone the repository and enter the project directory.

```sh
git clone https://github.com/mohammedarbaz5/CampusFix.git
cd CampusFix
```

### Environment configuration

Use a separate terminal for each service and start in the repository root. Copy templates only for a **new** installation. Preserve existing local files.

| Service | Template and local file | How configuration loads |
| --- | --- | --- |
| Spring | [Backend template](campus-backend/.env.example) → `campus-backend/.env.local` | Spring explicitly imports this file as Java properties from the working directory. Supply `DB_PASSWORD` and a stable `JWT_SECRET` privately. Process environment variables can override the file. |
| FastAPI | [Vision template](campusfix-vision/.env.example) → `campusfix-vision/.env` (optional) | Pydantic Settings reads environment variables and the local file. Keep `HOST=127.0.0.1` and `PORT=8000` for Java integration. |
| React | [Frontend template](campusfix-plus/.env.example) → `campusfix-plus/.env.local` (optional) | Vite reads `VITE_API_URL` and `VITE_VISION_API_URL` at startup or build time. Both are public. Restart Vite after edits. |

### Database setup

1. On a **new machine**, have the owner follow the [PostgreSQL setup guide](campus-backend/database/README.md). The existing installation must be reused as configured. The approved endpoint is `localhost:5432/campusfix_db` with the unprivileged `campusfix_app` login.
2. Set the application password privately. Generate a Base64 signing key from at least 32 random bytes using a secret manager. Leave administrator bootstrap variables unset. Configure SMTP for activation and recovery.
3. Review the [preflight and migration guide](campus-backend/database/MIGRATION_GUIDE.md). Startup can apply migrations and run scheduled cleanup. After authorization and identity checks, Flyway applies [V1–V8](campus-backend/src/main/resources/db/migration/) in order and Hibernate validates the mapped schema. The only seed rows are public department definitions. A clone contains no accounts or complaint records.

### Start the Java API

From PowerShell, after the database checks above, run

```powershell
Set-Location campus-backend
.\mvnw.cmd spring-boot:run
```

On Linux or macOS use `cd campus-backend` and `sh ./mvnw spring-boot:run`. The API base is `http://localhost:8080/api/v1`. See the [backend guide](campus-backend/README.md) for cookie, origin, SMTP and optional Google sign-in settings.

### Start the optional Python service

```powershell
Set-Location campusfix-vision
python -m venv .venv
.\.venv\Scripts\python.exe -m pip install -r requirements.txt
.\.venv\Scripts\python.exe run.py
```

On Linux or macOS use `python3.11 -m venv .venv` from `campusfix-vision/` and substitute `.venv/bin/python` in the last two commands. Check [health](http://127.0.0.1:8000/health) and [API docs](http://127.0.0.1:8000/docs). See [model setup](campusfix-vision/README.md#model-setup) before starting if you want object detection.

### Start the React frontend

```sh
cd campusfix-plus
npm ci
npm run dev
```

Use `npm.cmd` if PowerShell restricts npm scripts. Open [localhost:5173](http://localhost:5173). Keep the browser origin consistent with `FRONTEND_ORIGIN` and the vision service's allowed origins. Port 5173 must be free for the default settings.

## Registration and access

| Role | Access |
| --- | --- |
| Student | [Register directly](http://localhost:5173/register) with a roll number. Submit a [manual](http://localhost:5173/student/report) or [photo-assisted](http://localhost:5173/student/report-ai) report, follow an issue and verify repairs. |
| Staff | [Request access](http://localhost:5173/register?type=staff), activate an approved invitation, update assigned tasks and view [department insights](http://localhost:5173/staff/predict-lite). |
| Admin | [Request access](http://localhost:5173/register?type=admin). Manage queues, assignments, [duplicate reviews](http://localhost:5173/admin/duplicates), analytics and [Predict-Lite](http://localhost:5173/admin/predict-lite). |
| Super Admin | Review Staff and Admin requests, select authorized roles and departments, and manage privileged access. |

Staff and Admin applicants create passwords through a single-use invitation. See the [account workflow](campus-backend/README.md#account-requests). Use the existing Super Admin on an established installation. A new installation requires [owner-controlled provisioning](project-knowledge/SUPER_ADMIN_PROVISIONING_GUIDE.md).

## AI models and datasets

- OpenCV checks image quality and highlights possible line or moisture patterns. YOLOv8n adds general object context. Neither establishes that an asset is damaged.
- The optional campus detector requires a reviewed five-class checkpoint and matching SHA-256. The [vision guide](campusfix-vision/README.md) covers downloads, licenses, private data collection, annotation, training and evaluation. No weights, private photos or reviewed dataset ship with this repository.
- [Duplicate detection](project-knowledge/DUPLICATE_DETECTION.md) combines Java rules and image fingerprints with optional local MiniLM embeddings. CLIP is not integrated. [Predict-Lite](project-knowledge/PREDICT_LITE.md) uses complaint counts, trends and configurable thresholds over a default 30-day UTC window.

## Security considerations

Keep credentials, invitation links, JWT keys and private evidence out of Git and browser settings. Access tokens live in memory. Spring rotates HttpOnly refresh cookies and enforces role checks. Use secure cookies with HTTPS. The template's HTTP setting is for loopback development only. Some existing local installations explicitly enable a weak six-character password rule. Keep that exception disabled for real accounts.

## Verification and known limitations

- See the [dated verification record](project-knowledge/IMPLEMENTATION_STATUS.md) for test coverage. Fresh PostgreSQL initialization, live operation with the updated driver, real inbox delivery and production deployment still need verification. Earlier testing on PostgreSQL 18.6 produced a Flyway compatibility warning.
- The optional vision service has no authentication. Keep it on loopback. Model accuracy on real campus incidents is unknown. Review suggestions before submitting a report.
- Rate limits and notification listeners are process-local. Review them before running multiple backend instances.

## Future improvements

Evaluate the campus detector and optional semantic matching on authorized examples, extend analytics as the registry becomes available, and implement the planned lost and found and behavioural rules workflows.

## Project documentation

Start with the [developer index](MASTER_INDEX.md), [architecture](project-knowledge/SYSTEM_ARCHITECTURE_GUIDE.md), [schema diagram](campus-backend/database/ER_DIAGRAM.md) and [change guide](project-knowledge/WHERE_TO_MAKE_CHANGES.md). The [research notes](project-knowledge/RESEARCH_NOTES.md) describe earlier proposals.

## License

The repository retains its [MIT license](LICENSE). Third-party libraries and model weights have separate terms. Review the [model licensing notes](campusfix-vision/README.md#model-setup) before distribution.
