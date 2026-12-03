# Aeroline Travels — Test & Verification Report

**Date:** 2026-11-27  
**Environment:** Windows, Java 17 target (JDK 26.0.2), Spring Boot 3.3.5, React 19 + TypeScript + Vite 8

---

## 1. Backend Unit Tests (`mvn test`)

**Command:** `mvn test` in `backend/`  
**Result:** **7 / 7 PASSED** (0 failures, 0 errors, 0 skipped)

| Test | Scope | Status |
|---|---|---|
| `securityManager_pbkdf2AndLegacyMigration` | PBKDF2WithHmacSHA256 (310,000 iterations, 16B salt, 256-bit key) + legacy djb2 verification | PASS |
| `userService_registerAuthenticateAndLockout` | Registration, duplicate rejection, auth, 5-attempt lockout | PASS |
| `bookingService_preventsDoubleBookingAndCalculatesGst` | Synchronized seat lock, PNR format, 5% GST, 90% refund | PASS |
| `ticketService_generatesHtmlTicket` | HTML e-ticket generation & file persistence | PASS |
| `ticketService_generatesPdfTicket` | PDF e-ticket generation (`%PDF-` header, `openhtmltopdf`) | PASS |
| `emailService_otpLifecycleAndRateLimit` | `NOT_CONFIGURED` check when SMTP disabled, OTP PBKDF2 hash storage, 2-min rate limit, 5-attempt lockout | PASS |
| `bookingService_tieredRefundsRescheduleAndLoyaltyStats` | Tiered refunds (90%/75%/50%/0%), 10-char PNR, rescheduling + atomic seat release, loyalty points | PASS |

---

## 2. Production Builds

- **Frontend (`npm run build`):** **PASSED** (`tsc -b && vite build`, 2229 modules, 0 errors)
- **Backend (`mvn clean package -DskipTests`):** **PASSED** (`aeroline-backend-1.0.0.jar`)
- **WhatsApp Bridge (`mvn package`):** **PASSED** (`wa-bridge/target/wa-bridge.jar`)

---

## 3. End-to-End Browser QA (Chrome — `http://localhost:5173` & `http://localhost:8080`)

- **Public Landing Page (`/`):**
  - **PASS:** Navbar (`Home`, `Search Buses`, `My Bookings`, `About`, `PNR Status`, `Contact`, `Sign In`, `Register`), Hero Search, Available Routes, How Booking Works, Fleet & Bus Categories, Quick PNR Verification (`PNR-20261124-49755` -> `BOOKED`), and Footer.
- **Forgot Password & SMTP Status (`/forgot-password`):**
  - **PASS:** Displays explicit `SMTP is NOT CONFIGURED` warning banner with `.env` instructions when `MAIL_ENABLED=false`.
- **Customer Portal (`qatest_user` / `QaTest@123`):**
  - **PASS:** Role-tab login -> `/dashboard`, Loyalty Points (`0` -> `5` after booking, `Bronze` tier), Seat booking (`TXN-26954`, 10-char PNR `S3YC55VCD2`), PDF ticket download (`GET /api/tickets/TXN-26954/pdf` -> `200 application/pdf`), Reschedule (`2026-12-10` -> `2026-12-12`), and Cancellation with tiered 90% refund (`₹472.50` of `₹525.00`).
- **Administrator Portal (`admin` / `admin123`):**
  - **PASS:** Legacy djb2 hash migrated to PBKDF2 on login -> `/admin`; verified `/admin/buses`, `/admin/bookings` (`Export CSV` + `PDF`), `/admin/reports`, and `/admin/temporal` (TRBAC settings + Audit Logs).
- **Booking Operator Portal (`operator` / `Operator@123`):**
  - **PASS:** TRBAC shift window (`06:00–23:00`) enforced; with Emergency 24×7 Override enabled for testing, Operator login -> `/operator` rendered metrics, bookings table, ticket viewer, WhatsApp dispatch, and cancel controls.
- **Console / Network:** **0 console errors**, **0 failed API requests** across all tested flows.
