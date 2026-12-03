# Aeroline Travels — Online Deployment & Backup Guide

## 1. Architecture Summary
- **Frontend:** React 19 + TypeScript + Vite 8 + Tailwind CSS (served as static SPA via Nginx in production)
- **Backend:** Spring Boot 3.3.5 (Java 17+), Spring Security + JWT RBAC, OpenHTMLtoPDF, JavaMailSender
- **Persistence:** Preserved flat-file stores in `DATA_DIR` (`users.txt`, `buses.txt`, `bookings.txt`, `payments.txt`, `cancellations.txt`, `whatsapp_deliveries.txt`, `route_requests.txt`, `otp_records.txt`, `audit_logs.txt`, `email_deliveries.txt`, `temporal_config.properties`) + generated PDF/HTML tickets in `TICKETS_DIR`
- **WhatsApp Automation:** Local Java bridge (`wa-bridge/target/wa-bridge.jar`) polling `/api/whatsapp/bridge/poll` on the authorized Windows operator machine

---

## 2. Docker Deployment (Recommended)
1. Copy `.env.example` to `.env` and set strong production secrets:
   - `JWT_SECRET` (>= 32 chars)
   - `BRIDGE_SECRET`
   - `ACTUATOR_PASS`
   - `CORS_ORIGINS=https://your-domain.com`
   - Optional SMTP: `MAIL_ENABLED=true`, `SMTP_HOST`, `SMTP_PORT`, `SMTP_USERNAME`, `SMTP_PASSWORD`, `MAIL_FROM`
2. Build and start:
   ```bash
   docker compose up -d --build
   ```
3. Verify health:
   ```bash
   curl http://localhost:8080/actuator/health
   ```
4. Place a TLS-terminating reverse proxy (Caddy, Nginx + Certbot/Let's Encrypt, or Cloudflare Tunnel) in front of port `80` for HTTPS.

---

## 3. Cloud / Student-Friendly Hosting (Render / Railway / VPS)
- **Backend (Render / Railway / Fly.io):** Deploy `backend/Dockerfile` with a persistent disk mounted at `/app/data` and `/app/tickets`. Set `DATA_DIR=/app/data`, `TICKETS_DIR=/app/tickets`, `SPRING_PROFILES_ACTIVE=prod`, and all secrets in environment variables.
- **Frontend (Vercel / Netlify / Cloudflare Pages):** Build `frontend/` (`npm run build`) and set a rewrite/proxy rule for `/api/*` to your backend HTTPS URL, or deploy `frontend/Dockerfile`.

---

## 4. Database Backups & Recovery
All records reside in `DATA_DIR` and `TICKETS_DIR`.
- **Windows Task Scheduler / Cron:** Copy `data/` and `tickets/` daily to encrypted off-site storage:
  ```powershell
  robocopy "C:\aeroline\data" "D:\backups\aeroline\data_$(Get-Date -Format 'yyyyMMdd')" /E
  ```
- **Recovery:** Stop backend, restore `data/` and `tickets/`, restart backend.

---

## 5. External Credentials Required From You
- **SMTP Email:** `MAIL_ENABLED=true`, `SMTP_USERNAME`, `SMTP_PASSWORD` (e.g., Gmail App Password). Until configured, the UI clearly reports `SMTP is NOT CONFIGURED`.
- **WhatsApp Desktop Bridge:** Run `java -jar wa-bridge/target/wa-bridge.jar` on your Windows PC with WhatsApp Desktop signed in and `wa-bridge.properties` pointing to your deployed backend URL and `BRIDGE_SECRET`.
