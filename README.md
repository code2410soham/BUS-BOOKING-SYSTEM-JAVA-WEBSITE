# Aeroline Travels — Bus Reservation Web Application

Full-stack web migration of the Java Console Bus Reservation System, preserving all business logic, flat-file persistence (`data/*.txt`), PBKDF2 authentication, TRBAC cutoffs, PNR/e-ticket generation, and FREE local WhatsApp Desktop automation.

## Architecture

- **`backend/`** — Spring Boot 3.3.5 (Java 17+) REST API with JWT auth, Spring Security RBAC (`ADMIN`, `OPERATOR`, `CUSTOMER`), and preserved flat-file `DataStore`.
- **`frontend/`** — React + TypeScript + Vite + Tailwind CSS responsive web application.
- **`wa-bridge/`** — Local Java bridge agent (`WhatsAppBridgeAgent.java`) that runs on the authorized operator's Windows PC, polls `/api/whatsapp/bridge/poll`, and triggers `whatsapp://` + `whatsapp_automation.ps1`.
- **`data/`** — Preserved pipe-delimited flat-file stores (`users.txt`, `buses.txt`, `bookings.txt`, `payments.txt`, `cancellations.txt`, `whatsapp_deliveries.txt`, `route_requests.txt`).
- **`tickets/`** — Generated printable HTML e-tickets (`ticket_TXN-*.html`).

---

## Local Development Setup

### Quick Start (Windows)
Run either startup script from the project root to launch both backend (`http://localhost:8080`) and frontend (`http://localhost:5173`):
- **PowerShell:** `.\start-dev.ps1`
- **Command Prompt:** `start-dev.bat`

### 1. Environment Variables
Copy `.env.example` to `.env` and customize secrets as needed (including `SMTP_*` and `MAIL_ENABLED=true` if you want real OTP and booking confirmation emails).

### 2. Run Backend (`backend/`)
```bash
cd backend
mvn spring-boot:run
```
Backend starts on `http://localhost:8080`.

### 3. Run Frontend (`frontend/`)
```bash
cd frontend
npm install
npm run dev
```
Frontend starts on `http://localhost:5173` and proxies `/api` to `http://localhost:8080`.

### 4. Run Local WhatsApp Bridge Agent (`wa-bridge/`)
On the authorized Windows operator machine with WhatsApp Desktop installed and signed in:
```bash
cd wa-bridge
mvn package
java -jar target/wa-bridge.jar
```
Configure `wa-bridge/wa-bridge.properties` so `backend.url` and `bridge.secret` match the backend.

---

## Production Deployment & Security Checklist

1. **Build Frontend**: `cd frontend && npm run build` (outputs to `frontend/dist/`). Serve via Nginx/Caddy behind HTTPS.
2. **Build Backend**: `cd backend && mvn clean package -DskipTests` and run with `--spring.profiles.active=prod`.
3. **Environment Secrets**: Set strong `JWT_SECRET` (>= 32 chars), `BRIDGE_SECRET`, `CORS_ORIGINS`, and `ACTUATOR_PASS`.
4. **HTTPS & DNS**: Terminate TLS (Let's Encrypt / Reverse Proxy) on your custom domain and point `A`/`CNAME` records to your server.
5. **Backups**: Schedule daily backups of `data/` and `tickets/` directories (e.g., cron/Task Scheduler copying to encrypted off-site storage).
6. **WhatsApp Bridge**: Keep `wa-bridge.jar` running on the authorized operator Windows workstation with WhatsApp Desktop active.
