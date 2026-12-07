# EduTrack — Student Achievement Management Platform

> **SIH Problem Statement:** `FSJ28-INTERN-057`  
> **Institution:** Karpagam College of Engineering  
> **Team:** VIJAYARAGAVAN R, VIJAY S

EduTrack is a full-stack, microservice-based institutional platform for recording, verifying, scoring, and showcasing student academic and extracurricular achievements. It connects **Students**, **Faculty**, **Administrators**, and **Employers** through role-isolated workflows, Apache Tika-validated certificate storage, AI-assisted portfolio scoring via `scikit-learn`, and institutional NAAC/NBA PDF reporting.

---

## Architecture

```mermaid
flowchart LR
    FE["React + Vite Frontend\n(:5173)"] -->|"/api/*"| GW["Spring Cloud Gateway\n(:8080)"]
    GW -->|"Service Discovery"| EU["Netflix Eureka Server\n(:8761)"]
    GW -->|"/api/auth, /api/users, /api/settings"| US["User Service\n(:8081)"]
    GW -->|"/api/activities, /api/ai, /api/reports"| AS["Activity Service\n(:8082)"]
    US --> DB[("MongoDB\n(:27017)")]
    AS --> DB
    AS -->|"POST /predict/score"| ML["FastAPI ML Service\nRandomForestRegressor (:8000)"]
```

### Repository Structure

```text
EduTrack/
├── backend/
│   ├── eureka-server/       # Spring Cloud Netflix Eureka Registry (:8761)
│   ├── api-gateway/         # Spring Cloud Gateway with parameterized CORS (:8080)
│   ├── user-service/        # JWT Auth, User management, System settings (:8081)
│   ├── activity-service/    # Achievements, Verification, Tika file uploads, PDF reports (:8082)
│   └── ml-service/          # Python FastAPI + scikit-learn RandomForestRegressor (:8000)
├── frontend/
│   └── edutrack-react-app/  # React 19 + Vite + Tailwind CSS SPA (:5173)
├── scripts/
│   ├── setup.ps1            # Dependency checks, .env creation, ML .venv, frontend & Maven build
│   ├── create-admin.ps1     # Interactive first-Admin bootstrap (BCrypt + MongoDB)
│   ├── start-all.ps1        # Dependency-ordered startup with health/discovery waits
│   ├── stop-all.ps1         # Clean PID-tracked shutdown of EduTrack services
│   └── _common.ps1          # Shared environment & health-check helpers
├── docs/                    # Architecture notes, validation reports, screenshots
├── .env.example             # Environment variable template (copy/generated as .env)
├── start-edutrack.bat       # Windows wrapper -> scripts\setup.ps1 / scripts\start-all.ps1
└── stop-edutrack.bat        # Windows wrapper -> scripts\stop-all.ps1
```

---

## Tech Stack & Prerequisites

| Layer | Technology | Tested Version | Minimum |
| :--- | :--- | :--- | :--- |
| **Backend** | Java, Spring Boot `4.1.0`, Spring Cloud `2025.1.2` | JDK `21.0.12` | Java 21+ |
| **Frontend** | React `19.2`, Vite `8.2`, Tailwind CSS `3.4`, Node.js | Node `v22.23.2` / npm `10.9.8` | Node.js 18+ |
| **ML Service** | Python, FastAPI, Uvicorn, scikit-learn, pandas, joblib | Python `3.14.5` | Python 3.10+ |
| **Database** | MongoDB | MongoDB `localhost:27017` | MongoDB 6+ |

Ensure **MongoDB** is installed and running on `localhost:27017` before running setup.

---

## Quick Start (Windows — 3 Steps)

### Step 1: Clone & Run Setup
```powershell
git clone <repository-url>
cd EduTrack
powershell -ExecutionPolicy Bypass -File .\scripts\setup.ps1
```
`setup.ps1` verifies Java 21, Node.js, Python, and MongoDB, generates `.env` from `.env.example` with a random 64-character `JWT_SECRET`, creates `backend\ml-service\.venv` and verifies/trains `score_predictor.joblib`, builds the React frontend, and pre-compiles all 4 Maven microservices.

### Step 2: Create Your First Admin Account
EduTrack contains **no hardcoded startup test accounts**. Bootstrap your initial `ADMIN` user interactively:
```powershell
powershell -ExecutionPolicy Bypass -File .\scripts\create-admin.ps1
```

### Step 3: Start & Stop the Platform
```powershell
# Start ML Service -> Eureka -> User & Activity -> API Gateway -> Frontend
powershell -ExecutionPolicy Bypass -File .\scripts\start-all.ps1

# Open http://localhost:5173 in your browser

# Stop all EduTrack services safely (leaves MongoDB running)
powershell -ExecutionPolicy Bypass -File .\scripts\stop-all.ps1
```
> You can also double-click `start-edutrack.bat` / `stop-edutrack.bat` in File Explorer.

---

## Manual Setup (macOS / Linux / Custom Shells)

1. **Create `.env`** from `.env.example` and replace `JWT_SECRET` with a random secret (>= 32 characters):
   ```bash
   cp .env.example .env
   openssl rand -hex 32
   # Paste the generated value as JWT_SECRET=... in .env
   ```
2. **Export `.env` variables** into your shell before launching Java/ML services:
   ```bash
   set -a && source .env && set +a
   ```
3. **Start ML Service (`:8000`)**:
   ```bash
   cd backend/ml-service
   python3 -m venv .venv && source .venv/bin/activate
   pip install -r requirements.txt
   python train.py
   python -m uvicorn main:app --host 127.0.0.1 --port 8000
   ```
4. **Start Java Services in separate terminals** (with `.env` sourced in each):
   ```bash
   # Terminal 1: Eureka (:8761)
   cd backend/eureka-server && ./mvnw spring-boot:run

   # Terminal 2: User Service (:8081)
   cd backend/user-service && ./mvnw spring-boot:run

   # Terminal 3: Activity Service (:8082)
   cd backend/activity-service && ./mvnw spring-boot:run

   # Terminal 4: API Gateway (:8080)
   cd backend/api-gateway && ./mvnw spring-boot:run
   ```
5. **Start Frontend (`:5173`)**:
   ```bash
   cd frontend/edutrack-react-app
   npm install
   npm run dev
   ```
6. **Bootstrap First Admin** (using Python venv with `pymongo` & `bcrypt`, or insert via `mongosh` with a `$2a$10$` BCrypt hash matching `User.java`).

---

## Environment Variables (`.env.example`)

| Variable | Default in `.env.example` | Purpose |
| :--- | :--- | :--- |
| `JWT_SECRET` | *(required — no runtime fallback)* | Shared HS256 JWT signing secret (`>= 32` chars) for `user-service` & `activity-service` |
| `MONGODB_URI` | `mongodb://localhost:27017/edutrack` | MongoDB connection URI (`spring.mongodb.uri` for Spring Boot 4) |
| `EUREKA_URI` | `http://localhost:8761/eureka` | Eureka registry endpoint |
| `ML_SERVICE_URL` | `http://localhost:8000` | FastAPI ML scoring service base URL |
| `FILE_UPLOAD_DIR` | `uploads` | Root upload directory for verified student certificates (`activity-service`) |
| `CORS_ALLOWED_ORIGINS` | `http://localhost:5173` | Comma-separated allowed origins configured in `GatewayConfig` |
| `EUREKA_PORT` | `8761` | Eureka Server HTTP port |
| `GATEWAY_PORT` | `8080` | API Gateway HTTP port |
| `USER_SERVICE_PORT` | `8081` | User Service HTTP port |
| `ACTIVITY_SERVICE_PORT` | `8082` | Activity Service HTTP port |
| `ML_SERVICE_PORT` | `8000` | FastAPI ML Service port |
| `FRONTEND_PORT` | `5173` | Vite frontend port |

---

## First-Time Role Onboarding

1. **Administrator**: Sign in at `http://localhost:5173/login` with the credentials created via `scripts\create-admin.ps1`. Use the Admin Console to manage users, view platform metrics, and export filtered **NAAC**, **NBA**, or **Custom** PDF reports.
2. **Faculty & Employer**: Provisioned securely by an Administrator inside the Admin Console (`Admin -> Faculty` or `Admin -> Users`). Public signup cannot assign privileged roles.
3. **Student**: Self-register via `http://localhost:5173/register` (`STUDENT` role only), upload proof certificates (`.pdf`, `.jpg`, `.jpeg`, `.png` up to 5 MB), track faculty remarks/verifications, inspect real-time ML portfolio scores, and export student profile / NAAC / NBA reports.

---

## Security Highlights

- **Strict Secret Enforcement**: Services fail fast on startup if `JWT_SECRET` is absent or weak; no default secret fallback exists in `src/main/resources`.
- **Role-Based Access Control (RBAC)**: Public registration creates `STUDENT` accounts only; method-level `@PreAuthorize` protects Faculty, Admin, and Employer endpoints.
- **Actuator & Error Hardening**: All 4 Spring Boot services expose only `/actuator/health` and `/actuator/info` with `show-details: never` and stacktraces disabled.
- **Secure Certificate Handling**: Uploads enforce a 5 MB limit (`413` on oversize), verify actual file signatures via **Apache Tika**, canonicalize storage paths against traversal, and bind downloads to record ownership/authorized verifiers.
- **Zero-PII Employer Isolation**: Employers only view **VERIFIED** student achievements and sanitized `profileReference` summaries—never pending/rejected activities, unverified certificates, emails, phone numbers, or internal student IDs.

---

## Verification & Automated Tests

```powershell
# Backend unit & integration tests (requires JDK 21)
cd backend\eureka-server && .\mvnw.cmd test
cd backend\api-gateway && .\mvnw.cmd test
cd backend\user-service && .\mvnw.cmd test
cd backend\activity-service && .\mvnw.cmd test

# Frontend build & lint
cd frontend\edutrack-react-app
npm run build
npm run lint
```

Playwright end-to-end tests live in [tests/e2e.spec.js](frontend/edutrack-react-app/tests/e2e.spec.js) and cover all 4 user roles against the full 6-service stack.

---

## Troubleshooting

- **Windows path containing `#` breaks Vite dev server**: If your local folder path contains a `#` character (e.g., `D:\PROJECTS###\EduTrack`), Vite's dev middleware treats `#` as a URL fragment and fails to resolve `/src/main.jsx`. Either clone into a path without `#` or run `npm run build` followed by `npm run preview` (which `scripts\start-all.ps1` does automatically when `#` is detected).
- **MongoDB connection refused**: Start MongoDB (`net start MongoDB` in an elevated PowerShell prompt on Windows) and verify `MONGODB_URI` in `.env`.
- **Port already in use**: Run `.\scripts\stop-all.ps1` or check processes bound to `5173`, `8000`, `8080`, `8081`, `8082`, or `8761`.
- **`JWT_SECRET` startup error**: Ensure `.env` exists at the repository root and contains a `JWT_SECRET` of at least 32 characters (`setup.ps1` generates one automatically).

---

## Screenshots
<img width="1917" height="1052" alt="Screenshot 2026-08-31 100055" src="https://github.com/user-attachments/assets/bb87b93b-72ae-4f4e-8e35-1f3d56e015c2" />
<img width="1917" height="1047" alt="Screenshot 2026-08-31 100128" src="https://github.com/user-attachments/assets/bfb13429-7c71-4807-b12e-6dc522597f22" />
<img width="1917" height="1052" alt="Screenshot 2026-08-31 100236" src="https://github.com/user-attachments/assets/ba034202-56fb-44a8-96cd-03ba0448341a" />
<img width="1917" height="1048" alt="Screenshot 2026-08-31 100512" src="https://github.com/user-attachments/assets/3afa4243-b298-4882-93bb-b9f87d300902" />
<img width="1917" height="1047" alt="Screenshot 2026-08-31 100647" src="https://github.com/user-attachments/assets/07a1f37e-3817-4a31-8834-290fd8b8358a" />
<img width="1917" height="1045" alt="Screenshot 2026-08-31 100834" src="https://github.com/user-attachments/assets/dc20c96c-2cf9-4e35-afb3-5e65597b5d75" />
