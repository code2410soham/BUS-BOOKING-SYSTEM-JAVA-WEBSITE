# Feature Comparison Checklist: Original Console App vs. Web Application

| # | Original Console Feature | Console Class / Method | Web Implementation (Backend + Frontend) | Status |
|---|---|---|---|---|
| 1 | Customer Login, Operator Login, Admin Login | `BusBookingSystem.handleLogin(role)` | `AuthController.login` + `LoginPage.tsx` (3 role tabs: Customer / Booking Operator / Administrator) | Restored |
| 2 | Register Passenger Account | `BusBookingSystem.handleRegister("CUSTOMER")` | `AuthController.register` + `RegisterPage.tsx` (with password strength & email) | Restored |
| 3 | Quick Ticket Verification by PNR | `BusBookingSystem.quickVerifyTicketFlow` | `GET /api/bookings/pnr/{pnr}` + `PNRLookupPage.tsx` | Restored |
| 4 | PBKDF2-HMAC-SHA256 (310k iters, 16B salt, 256-bit key) + legacy djb2 migration | `SecurityManager` | `AerolineSecurityManager.java` | Preserved |
| 5 | Account Lockout (5 failed attempts -> 2 min) | `SecurityManager` + `UserService` | `AerolineSecurityManager.LOCKOUT_DURATION_MS = 2 min` + `UserService` | Updated |
| 6 | Operator Shift Window (06:00–23:00 on working days) + Emergency 24x7 override | `TemporalAuthorizationService.isRoleAuthorizedNow` | `TemporalService.isRoleAuthorizedNow` + enforced on Operator login/bookings + `AdminTemporalPage.tsx` | Restored |
| 7 | Advance Booking (max 60 days) & 30-min Departure Cutoff | `TemporalAuthorizationService` | `TemporalService.isBookingAllowed` + `BookingService` | Restored |
| 8 | 2-hour Cancellation Cutoff & 4-hour Reschedule Cutoff | `TemporalAuthorizationService` | `TemporalService.isCancellationAllowed` / `isRescheduleAllowed` | Restored |
| 9 | Search Buses (fuzzy/substring, stops, operational days) | `BusBookingSystem.bookTicketsFlow` | `BusService.search` + `SearchPage.tsx` | Restored |
| 10 | Thread-safe Seat Availability & Reservation (no double-booking) | `BookingEngine.reserveSeats` | `BookingService.createBookingWithOutcome` (`synchronized`) | Preserved |
| 11 | 5% GST Fare Calculation | `BookingEngine.calculateFare` | `BookingService.calculateFare` | Preserved |
| 12 | Unique Cryptographically Random 10-Char PNR | `BookingEngine` / `TicketService` | `BookingService.generateUniquePNR` (`SecureRandom`) + legacy PNR compat | Upgraded |
| 13 | Tiered Cancellation Refunds (>24h 90%, 12–24h 75%, 2–12h 50%, <2h 0%/blocked) | `BookingEngine.calculateRefund` | `BookingService.computeTieredRefundPercent` + `previewCancellation` + `PassengerDashboard.tsx` | Upgraded |
| 14 | Reschedule Booking & Atomic Seat Release | `BusBookingSystem.rescheduleBookingFlow` | `POST /api/bookings/{id}/reschedule` + `PassengerDashboard.tsx` modal | Restored |
| 15 | Travel Statistics & Loyalty Points (Bronze/Silver/Gold/Platinum) | `ReportService.printPassengerDashboard` | `GET /api/bookings/stats/my` + `PassengerDashboard.tsx` loyalty card | Restored |
| 16 | HTML + PDF E-Ticket Generation & Download | `TicketService.generateHtmlTicket` | `TicketService` (`openhtmltopdf`) + `/api/tickets/{id}/pdf` + `/html` | Upgraded |
| 17 | WhatsApp Desktop Local Bridge Automation | `WhatsAppService` | `wa-bridge/` + `WhatsAppService` + `AdminWhatsAppPage.tsx` | Preserved |
| 18 | Email SMTP Confirmation (PDF attachment) + OTP Forgot Password | New Requirement | `EmailService.java` + `OtpStore.java` + `ForgotPasswordPage.tsx` | Added |
| 19 | Request New Bus Route + Admin Approve/Reject/Reply | `BusBookingSystem.requestRouteFlow` | `RouteRequestController` + `ContactPage.tsx` + `AdminReportsPage.tsx` | Restored |
| 20 | Admin Fleet, User/Role, Booking, Payment, Report & CSV Export | `BusBookingSystem.handleAdminMenu` | `AdminController` + `AdminBusesPage`, `AdminUsersPage`, `AdminBookingsPage`, `AdminReportsPage` | Restored |
| 21 | Timestamped Audit Logs & Security Config | `TemporalAuthorizationService` | `AuditService.java` (`data/audit_logs.txt`) + `AdminTemporalPage.tsx` | Restored |
