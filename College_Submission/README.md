# SafeRide: Enterprise Bus Reservation & Fleet Management System

> **Academic Project Submission**  
> **Course:** Object-Oriented Programming with Java (Semester III)  
> **Target Platform:** Java SE 17+ (Cross-Platform CLI with Windows Terminal ANSI support)  
> **Architecture:** Pure Standard Library Modular Monolith (Zero Third-Party Dependency Runtime)

---

## 1. Project Overview

**SafeRide Bus Reservation Management System** is an enterprise-grade, console-based transportation reservation platform engineered in pure Java 17+. Designed to simulate real-world intercity transit operations, SafeRide implements robust security protocols, temporal role-based access control (TRBAC), atomic seat allocation, payment workflows, HTML5 boarding pass generation with dynamic QR codes, and automated ticket dispatch via installed WhatsApp Desktop.

The application adheres strictly to standard library design patterns, requiring no external frameworks (Spring, Hibernate, etc.) or commercial gateway dependencies, making it universally portable and highly performant.

---

## 2. Key Features

### 2.1 Security & Authentication
- **Salted PBKDF2-HMAC-SHA256 Hashing:** Industry-standard password hashing using 310,000 iterations, 16-byte cryptographically secure salts (`SecureRandom`), and 256-bit derived keys.
- **Account Lockout Policy:** Protects against brute-force attacks by locking accounts for 15 minutes after 5 consecutive failed attempts.
- **Credential Masking:** Real-time console password masking with masked asterisks or cross-platform fallback.
- **Session Lifecycle Management:** Stateful session tracking with automatic timestamped activity auditing.

### 2.2 Temporal Role-Based Access Control (TRBAC)
- **Role Hierarchy:**
  - `ADMIN`: Complete administrative control, bus/route management, system audit reports, and security parameter configuration.
  - `OPERATOR`: Booking window operations, passenger ticketing, cancellation processing, and revenue reporting.
  - `PASSENGER`: Self-service portal for bus discovery, seat selection, booking management, ticket retrieval, and refunds.
- **Time & Day Enforcements:**
  - Shift-based operator access (enforceable between 06:00 and 23:00 on scheduled days).
  - Advance booking limit enforcement (maximum 60-day horizon).
  - Real-time departure cutoffs:
    - New bookings restricted within 30 minutes of departure.
    - Cancellations and refunds restricted within 2 hours of departure.
    - Schedule modifications restricted within 4 hours of departure.

### 2.3 Intelligent Bus & Route Management
- **Fleet Catalog:** Supports AC Sleeper, AC Seater, Non-AC Seater, Volvo Multi-Axle, and Luxury Sleeper coaches.
- **Fuzzy Search & Substring Matching:** Case-insensitive search across routes, intermediate stops, and operational dates.
- **Route Tracking:** Departure/arrival scheduling, duration calculation, and automated status tracking (`ACTIVE`, `DELAYED`, `CANCELLED`, `COMPLETED`).

### 2.4 Atomic Seat Allocation & Booking
- **Visual ANSI Seat Matrix:** Color-coded 2×2 / 2×1 grid layouts illustrating available (`[01]`), selected, and booked (`[XX]`) seats.
- **Thread-Safe Concurrency:** Synchronized seat-locking mechanism preventing race conditions and double-booking during concurrent user sessions.
- **Unique PNR Generation:** Cryptographically generated unique 10-character Passenger Name Records (PNR).

### 2.5 Multi-Stage Payment & Cancellation Workflow
- **Integrated Payment Processor:** Supports UPI, Credit/Debit Cards, Net Banking, and Station Cash with transaction reference tracking.
- **Dynamic Tiered Cancellation Refunds:**
  - \> 24 hours before departure: **90% refund** (10% cancellation charge)
  - 12 to 24 hours before departure: **75% refund** (25% cancellation charge)
  - 2 to 12 hours before departure: **50% refund** (50% cancellation charge)
  - < 2 hours before departure: **0% refund** (Non-refundable)
- **Atomic Seat Release:** Cancelled seats immediately return to the inventory pool.

### 2.6 Dual Ticket Generation & Automated WhatsApp Dispatch
- **ASCII Boarding Pass:** Formatted terminal ticket with borders, metadata breakdown, and security hashes.
- **Responsive HTML5 Digital Pass:** Standalone HTML ticket file featuring embedded CSS styling and an SVG-rendered dynamic QR code for station scanner verification.
- **Zero-Cost WhatsApp Desktop Dispatch:** Direct desktop integration using OS-level URI schemes (`whatsapp://send?phone=...&text=...`) and automated background dispatch.

---

## 3. Technology Stack & System Requirements

### 3.1 Technology Stack
| Layer | Technology | Specification / Standard |
|---|---|---|
| **Programming Language** | Java (JDK) | Java SE 17 LTS or higher |
| **User Interface** | ANSI Escape Codes / Console | Enhanced 256-color terminal UI |
| **Data Persistence** | Flat-File Storage | Structured delimited text (`data/`) |
| **Security & Crypto** | Java Cryptography Architecture | PBKDF2WithHmacSHA256, SecureRandom |
| **Concurrency** | Java Concurrency Utilities | Synchronized monitors, Reentrant locks |
| **Messaging Automation** | Desktop Interop / URI | `java.awt.Desktop`, Shell URI invoker |
| **Digital Ticket** | HTML5 / CSS3 / Inline SVG | W3C Compliant standalone ticket files |

### 3.2 System Requirements
- **Operating System:** Windows 10/11 (recommended for native WhatsApp Desktop automation), Linux, or macOS.
- **Terminal:** Windows Terminal, PowerShell 7+, Command Prompt (with UTF-8 enabled), or bash/zsh.
- **RAM:** Minimum 512 MB (1 GB recommended).
- **Disk Space:** 50 MB free disk space.
- **Installed Software:** WhatsApp Desktop (optional, required only for physical automated WhatsApp ticket dispatch).

---

## 4. Project Directory Structure

```
College_Submission/
├── Source_Code/
│   ├── src/
│   │   ├── Booking.java                    # Core booking entity with PNR, seats, fare breakdown
│   │   ├── BookingEngine.java              # Reservation workflow coordinator and orchestrator
│   │   ├── Bus.java                        # Bus model with dynamic seat matrix & capacity
│   │   ├── BusBookingSystem.java           # Central controller, state repository & CLI menus
│   │   ├── CancellationRecord.java         # Audit entity for cancellations and refund tiers
│   │   ├── Color.java                      # ANSI color palette and formatting codes
│   │   ├── ConsoleUtils.java               # Masked input, table drawing & layout helpers
│   │   ├── DataStore.java                  # ACID-like flat-file persistence engine
│   │   ├── Main.java                       # Application bootstrap entry point
│   │   ├── Passenger.java                  # Passenger profile model with contact verification
│   │   ├── Payment.java                    # Financial transaction model and status tracking
│   │   ├── ReportService.java              # Analytics, occupancy rates & revenue metrics
│   │   ├── RouteRequest.java               # Passenger crowd-sourced route request model
│   │   ├── SecurityManager.java            # PBKDF2 cryptography, lockout & authentication
│   │   ├── TemporalAuthorizationService.java # Time/day/shift and advance booking RBAC guards
│   │   ├── TicketService.java              # ASCII & HTML5 QR boarding pass generator
│   │   ├── User.java                       # User credentials and RBAC role assignment
│   │   ├── ValidationUtils.java            # Regex validators for phone, email, date, time
│   │   ├── WhatsAppDelivery.java           # WhatsApp delivery tracking entity
│   │   └── WhatsAppService.java            # URI scheme invoker and desktop automation driver
│   ├── config/
│   │   ├── temporal_config.properties.template # Shift hours, operating days & cutoff rules
│   │   └── whatsapp_config.properties.template # Automation delay, delivery mode & timeouts
│   └── data_templates/
│       ├── users.txt.template              # Seed user accounts with pre-hashed credentials
│       ├── buses.txt.template              # Seed intercity routes and fleet buses
│       ├── bookings.txt.template           # Sample booking format
│       ├── payments.txt.template           # Sample payment log format
│       ├── cancellations.txt.template      # Sample cancellation log format
│       ├── whatsapp_deliveries.txt.template# Delivery audit record schema
│       └── route_requests.txt.template     # Route demand poll schema
├── Screenshots/
│   ├── 01_Application_Startup.png          # System boot, ASCII banner & main options
│   ├── 02_Login_And_Registration.png       # Masked login & password validation
│   ├── 03_Admin_Dashboard.png              # Administrative control center
│   ├── 04_Passenger_Dashboard.png          # Passenger self-service portal
│   ├── 05_Bus_Route_Management.png         # Fleet registration and schedule table
│   ├── 06_Bus_Search_Fuzzy.png             # Origin/destination search results
│   ├── 07_Seat_Selection_Map.png           # Interactive 2x2 color-coded seat matrix
│   ├── 08_Passenger_Details_Form.png       # Contact capture & WhatsApp verification
│   ├── 09_Successful_Booking_Payment.png   # Mode selection & transaction confirmation
│   ├── 10_Generated_Ticket_PNR.png         # ASCII boarding pass with PNR
│   ├── 11_HTML_Boarding_Pass_QR.png        # HTML5 boarding pass with SVG QR code
│   ├── 12_WhatsApp_Ticket_Delivery.png     # Automated WhatsApp Desktop dispatch
│   ├── 13_Cancellation_And_Refund.png      # Tiered refund processing
│   ├── 14_Validation_Error_Temporal_Auth.png# Shift & advance cutoff enforcement
│   └── Screenshot_Index.md                 # Detailed screenshot index and captions
├── Demonstration_Video/
│   ├── Demo_Script.md                      # Scene-by-scene script with timestamps & narration
│   └── Recording_Checklist.md              # Technical recording specifications & checklist
├── Project_Report/
│   ├── Bus_Reservation_Project_Report.docx # Complete academic report in Microsoft Word format
│   └── Bus_Reservation_Project_Report.pdf  # Publication-ready PDF report with diagrams
├── README.md                               # This documentation file
└── SUBMISSION_CHECKLIST.md                 # Formal submission verification audit checklist
```

---

## 5. Installation & Setup

### 5.1 Prerequisites
1. **Java Development Kit (JDK 17 or higher):**
   ```powershell
   java -version
   javac -version
   ```
2. **Terminal Configuration (Windows):**
   To ensure full ANSI escape sequence rendering and UTF-8 box characters, run PowerShell or Command Prompt with UTF-8 encoding:
   ```powershell
   chcp 65001
   ```
   *(Windows Terminal supports ANSI colors natively).*

### 5.2 Environment Setup
1. Navigate to the project source directory:
   ```powershell
   cd "College_Submission/Source_Code/src"
   ```
2. Verify that the `data/` directory exists or allow the application to automatically initialize default data files on first boot.

---

## 6. Compilation & Execution

### 6.1 Compiling the Source Code
Compile all Java source files with UTF-8 source file encoding:

```powershell
javac -encoding UTF-8 *.java
```

### 6.2 Running the Application
Launch the main entry point:

```powershell
java Main
```

*(Optional: To run with explicit UTF-8 standard output encoding)*:
```powershell
java -Dfile.encoding=UTF-8 Main
```

---

## 7. User Roles & Default Test Credentials

For academic evaluation and demonstration, the system comes provisioned with default accounts across all three RBAC roles. All passwords meet strong complexity criteria (uppercase, lowercase, number, special character, minimum 8 characters):

| Role | Username | Password | Permitted Operations |
|---|---|---|---|
| **Administrator** | `admin` | `Admin@123` | Fleet management, system configuration, user audit, revenue reporting. |
| **Booking Operator** | `operator` | `Operator@123` | Booking passenger tickets, cancellations, shift operations. |
| **Passenger** | `soham` | `Soham@123` | Bus search, seat selection, personal ticket history, cancellation/refund. |

> **Note on Data Privacy:** New accounts can be registered dynamically via option `[2] Register New Passenger` on the startup menu. Passwords are never stored in plain text and are hashed upon registration using PBKDF2-HMAC-SHA256 with an individual salt.

---

## 8. Step-by-Step User Workflows

### 8.1 Booking a Bus Ticket
1. Launch the application (`java Main`) and select `[1] Login`.
2. Enter username (`soham`) and password (`Soham@123`).
3. Select `[1] Search & Book Buses`.
4. Enter Source (`Pune`), Destination (`Mumbai`), and Travel Date (format: `YYYY-MM-DD`, e.g., tomorrow's date).
5. Review the matching schedule table and enter the desired Bus ID (e.g., `BUS-101`).
6. Observe the visual seat layout. Select an available seat number (e.g., `5`).
7. Enter passenger contact details (Name, Age, Gender, Mobile Number, WhatsApp Number).
8. Select payment method (`1. UPI`, `2. Card`, `3. Net Banking`, `4. Cash`).
9. View the generated terminal ASCII ticket, PNR number, and note the HTML boarding pass saved to disk (`ticket_PNR_xxxx.html`).
10. Confirm automatic WhatsApp ticket delivery.

### 8.2 Verifying and Viewing Tickets
1. From the Passenger Dashboard, select `[2] My Bookings & Tickets`.
2. Enter the PNR number or view the active booking history list.
3. Choose to view ASCII details or open the HTML digital boarding pass in any browser.

### 8.3 Cancelling a Ticket & Processing Refund
1. From the Passenger Dashboard, select `[3] Cancel Ticket & Request Refund`.
2. Enter the PNR number.
3. Review the departure time, applicable cancellation percentage, and calculated refund amount.
4. Confirm cancellation (`Y`). The seat is immediately released back to the bus inventory pool.

---

## 9. WhatsApp Desktop Automation Setup

SafeRide includes an integrated zero-cost WhatsApp Desktop dispatch driver that bridges the console application with the native WhatsApp Desktop client:

1. **Prerequisite:** Install the official WhatsApp Desktop application from the Microsoft Store or whatsapp.com and link your WhatsApp account via QR code.
2. **Operation:**
   - When a ticket is confirmed, the system invokes `WhatsAppService.sendTicket(...)`.
   - The system encodes the ticket summary into a valid WhatsApp URI:  
     `whatsapp://send?phone=<PASSENGER_PHONE>&text=<ENCODED_MESSAGE>`
   - The OS routes this protocol directly to the native WhatsApp client.
   - For complete end-to-end hands-free dispatch, background keystroke simulation presses `Enter` after client activation.
   - The delivery result and timestamp are logged in `data/whatsapp_deliveries.txt`.
3. **Fail-Safe Fallback:** If WhatsApp Desktop is not running or unavailable, the system safely catches the exception, displays an on-screen notification, and ensures the booking and digital HTML ticket remain completely unaffected.

---

## 10. Automated Testing & Verification

A comprehensive automated test suite is provided to verify system integrity across 50 test scenarios covering authentication, cryptography, atomic seat locking, TRBAC rules, and refund mathematics.

### Running the Test Suite:
```powershell
javac -encoding UTF-8 ComprehensiveSystemTest.java
java ComprehensiveSystemTest
```

**Expected Result:**
```
============================================================
              TEST EXECUTION SUMMARY
============================================================
 Total Tests Run : 50
 Tests Passed    : 50
 Tests Failed    : 0
 Success Rate    : 100.0%
============================================================
```

---

## 11. Troubleshooting & FAQs

### Q1: The terminal shows strange characters instead of boxes and colors.
- **Cause:** Terminal code page is set to legacy ASCII.
- **Solution:** Execute `chcp 65001` in your command shell before running `java Main`, or run the application inside **Windows Terminal**.

### Q2: Account is locked out due to multiple failed attempts.
- **Cause:** Security policy locks accounts after 5 consecutive failed passwords.
- **Solution:** Wait 15 minutes for automatic unlock, or reset the failed attempt counter in `data/users.txt` using an administrator account.

### Q3: Booking fails with "Temporal Restriction / Advance Booking Limit".
- **Cause:** The selected journey date exceeds the 60-day advance booking limit, or the bus departure is within 30 minutes.
- **Solution:** Select a travel date between tomorrow and 60 days in advance.

---

## 12. Academic Integrity & Project Credits

This project was developed strictly for academic evaluation in compliance with college project guidelines. All core algorithms, data models, cryptographic wrappers, and documentation were custom-engineered.

- **Developer:** SafeRide Engineering Team
- **Course:** Object-Oriented Programming with Java
- **Academic Year:** 2024–2025
- **Submitted to:** Department of Computer Engineering
