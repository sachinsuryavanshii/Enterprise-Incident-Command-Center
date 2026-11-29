# ICC — local setup in VS Code (Windows)
This is the Enterprise Incident Command Center (Java Spring Boot microservices + React/MUI professional frontend + Live ServiceNow REST API integration).

## 1. Install Java 17+, Maven 3.9+, MySQL 8.4, Node 22.12+ (prefer Node 24), VS Code and Postman.
Open this folder (the one containing `pom.xml`) in VS Code. Open a PowerShell terminal. Check `java -version`, `mvn -version`, `node -v`, `npm -v`.

## 2. Database & Environment
Run `scripts/setup-db.sql` in MySQL Workbench as root. Copy `.env.example` to `.env`. Set `DB_USER=root` for local testing, `DB_PASSWORD` to your actual MySQL password, and `JWT_SECRET` to a unique random string of at least 32 characters.
For Live ServiceNow integration, configure `SERVICENOW_ENABLED=true`, `SERVICENOW_MOCK_MODE=false`, `SERVICENOW_INSTANCE_URL`, `SERVICENOW_USERNAME`, and `SERVICENOW_PASSWORD` in `.env` (or `services/incident-service/src/main/resources/application.yml`). Do not commit `.env`.

## 3. Build & Automated Tests
In PowerShell from root:
```powershell
Set-ExecutionPolicy -Scope Process Bypass
. .\scripts\load-env.ps1
mvn clean install -DskipTests
```
To run all automated backend tests:
```powershell
. .\scripts\load-env.ps1
mvn test
```

## 4. Start services one by one
Use a separate terminal for each command, leave it running. Check health after each start.
```powershell
.\scripts\run-service.ps1 eureka-server
.\scripts\run-service.ps1 api-gateway
.\scripts\run-service.ps1 assignment-service
.\scripts\run-service.ps1 incident-service
.\scripts\run-service.ps1 major-incident-service
.\scripts\run-service.ps1 rca-service
.\scripts\run-service.ps1 dashboard-service
```
Ports respectively: 8761, 8080, 8082, 8086, 8083, 8084, 8085. Open `http://localhost:8761` and wait for six registered applications. Run `.\scripts\health.ps1` in another terminal. Optional `-Demo` on incident, major-incident and RCA loads demo data.

## 5. Professional Frontend UI
```powershell
cd frontend
npm ci
npm run build
npm run dev
```
Open `http://localhost:5173`. Sign in with any demo user (`admin`, `net.engineer`, `sd.engineer`, `db.engineer`, `app.engineer`, `employee1`, `employee2`, password `Icc@Demo2026`):
- **Admin**: Executive dashboard with trend/priority/state charts, Incidents, Major Incidents, RCA & Problems, ServiceNow Sync console, Assignment Rules, and Audit Trails.
- **Support Engineer**: Team Workbench dashboard, one-click incident acceptance, resolve/close/reassign, work notes, Major Incidents, RCA/Problems, and ServiceNow push/pull sync.
- **Employee**: Self-service dashboard, report incident modal, track status/ServiceNow ticket number, and add comments.

## 6. Live ServiceNow Integration Endpoints (via API Gateway 8080)
- `GET /api/incidents/servicenow/status` — active ServiceNow configuration status
- `POST /api/incidents/servicenow/test` — live connection test to ServiceNow Table API
- `GET /api/incidents/servicenow/recent` — recent incidents fetched from ServiceNow
- `POST /api/incidents/{id}/sync` — push/retry local incident to ServiceNow
- `POST /api/incidents/{id}/pull` — pull latest state from ServiceNow back into ICC
