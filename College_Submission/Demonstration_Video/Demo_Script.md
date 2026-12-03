# Aeroline Travels — Project Demonstration Video Script
**Target Duration:** 7 – 10 Minutes  
**Project Title:** Aeroline Travels — Enterprise Bus Reservation & Fleet Management System  
**Language/Framework:** Core Java (JDK 17+) Standard Library  
**Target Audience:** Academic Examiners, Project Evaluators, Software Architects  

---

## Video Outline & Timeline Summary

| Scene | Timestamp | Segment Title | Primary Focus |
|:---:|:---:|---|---|
| **1** | `00:00 - 00:45` | Title Slide & Project Introduction | Problem statement, project scope, architecture |
| **2** | `00:45 - 01:30` | Technology Stack & File Architecture | Clean OOP architecture, decoupled services, flat-file DB |
| **3** | `01:30 - 02:45` | Security & Role-Based Access Control | PBKDF2 hashing, account lockout, Operator/Admin/Customer |
| **4** | `02:45 - 04:00` | Bus Search, Fuzzy Matching & Seat Map | Typo tolerance, dynamic 4-column seat map, live availability |
| **5** | `04:00 - 05:15` | Multi-Passenger Booking & Payment | Manifest input, GST calculation, payment gateway simulation |
| **6** | `05:15 - 06:15` | PNR, HTML Boarding Pass & QR Code | PNR format, browser ticket opening, QR security digest |
| **7** | `06:15 - 07:15` | WhatsApp Desktop Automation & Delivery | Native protocol launch, keystroke automation, delivery audit |
| **8** | `07:15 - 08:15` | Cancellation, Seat Restoration & Refund | 90% refund rule, atomic seat release, PENDING refund tracking |
| **9** | `08:15 - 09:15` | Admin Console, Analytics & Temporal TRBAC | Platform revenue, bus utility, shift hours, cutoff deadlines |
| **10**| `09:15 - 10:00` | Automated Test Suite (50 Tests) & Conclusion | 50/50 QA test pass, academic summary |

---

## Scene-by-Scene Script

### Scene 1: Introduction & Problem Statement (`00:00 - 00:45`)
- **Visual:** Title card / Terminal startup showing the Aeroline Travels ASCII banner with the live clock: `Live: Tuesday, 2026-11-24 | 14:05:29`.
- **Narration:**
  > *"Good morning, respected professors and evaluation committee members. Today, I am proud to present the Aeroline Travels Enterprise Bus Reservation and Fleet Management System.*  
  > *Traditional transport reservation portals often suffer from high third-party API dependencies, concurrent double-booking vulnerabilities, and inadequate temporal access controls. In this academic capstone project, we designed and implemented a production-ready, highly secure Java backend management system that handles complete fleet lifecycle management, atomic seat reservations, encrypted authentication, dynamic boarding pass generation, and zero-cost local WhatsApp ticket delivery.*  
  > *Let us walk through the architecture, live system execution, and comprehensive feature demonstrations."*

---

### Scene 2: Technology Stack & Clean Architecture (`00:45 - 01:30`)
- **Visual:** Project directory displayed in terminal/VS Code showing source files (`Main.java`, `BusBookingSystem.java`, `BookingEngine.java`, `SecurityManager.java`, `TemporalAuthorizationService.java`, `DataStore.java`, `TicketService.java`, `ReportService.java`, `WhatsAppService.java`).
- **Action:** Run `javac -encoding UTF-8 *.java` in the terminal to show 0 compilation warnings.
- **Narration:**
  > *"The application is constructed purely in standard Java 17 with zero external runtime dependencies, maximizing portability and performance. It adheres strictly to clean Object-Oriented design principles:*  
  > *• The DataStore class provides thread-safe flat-file persistence and automated legacy schema migration.*  
  > *• SecurityManager handles military-grade PBKDF2 password hashing with 310,000 iterations.*  
  > *• BookingEngine provides synchronized atomic seat allocation to eliminate race conditions.*  
  > *• TemporalAuthorizationService enforces Day, Date, and Time rules (TRBAC).*  
  > *Let us launch the compiled application with `java Main`."*

---

### Scene 3: Authentication, RBAC & Security Lockout (`01:30 - 02:45`)
- **Visual:** Main Portal Menu.
- **Action:**
  1. Demonstrate failed login attempt (enter incorrect password twice to show remaining attempts decrementing: `4 attempts remaining`).
  2. Explain the 5-attempt threshold triggering a 15-minute cryptographic account lockout.
  3. Log in as Customer `soham` with password `Soham@123`.
- **Narration:**
  > *"Notice the main portal displaying our real-time day and time synchronization banner. Our security layer implements salted PBKDF2-HMAC-SHA256 password hashing. If an unauthorized entity makes five consecutive incorrect login attempts, the system automatically triggers an encrypted 15-minute account lockout, preventing brute-force dictionary attacks.*  
  > *Upon successful authentication, the system validates the user's role against our Role-Based Access Control matrix and grants access to the Passenger Dashboard."*

---

### Scene 4: Intelligent Bus Search & Dynamic Seat Map (`02:45 - 04:00`)
- **Visual:** Customer Dashboard -> Option 1: Search Buses & Book Tickets.
- **Action:**
  1. Enter origin: `Mumbaii` (deliberate typo).
  2. Enter destination: `Punee` (deliberate typo).
  3. Enter travel date: `2026-12-05`.
  4. Show the typo-correction alert: `[*] Auto-corrected: 'Mumbaii' → 'Mumbai', 'Punee' → 'Pune'`.
  5. Select bus `BUS-101` (Aeroline Deccan Express).
  6. Display the dynamic ASCII/ANSI seat map.
- **Narration:**
  > *"To deliver an intuitive user experience, our search engine incorporates a 3-tier Levenshtein fuzzy search algorithm. Even when passengers introduce typos such as 'Mumbaii' or 'Punee', the system automatically resolves the closest phonetic match.*  
  > *Upon selecting the route, our visual seat map renderer dynamically displays the coach layout in rows of four with a central aisle. Available seats are highlighted in green brackets, while already booked seats are clearly demarcated in red as `[XX]`."*

---

### Scene 5: Multi-Passenger Registration & Payment Processing (`04:00 - 05:15`)
- **Visual:** Seat selection & passenger manifest form.
- **Action:**
  1. Enter number of tickets: `2`.
  2. Select Seat `01` and Seat `02`.
  3. Enter Passenger 1: `Raj Sharma`, Age: `28`, Gender: `M`.
  4. Enter Passenger 2: `Pooja Sharma`, Age: `26`, Gender: `F`.
  5. View the Transaction Summary with 5% GST calculation.
  6. Select Payment Method: `1. UPI Instant`. Press Enter to confirm simulated UPI authorization.
- **Narration:**
  > *"The system supports group and family bookings of up to six passengers per transaction. Full name validation, age boundaries, and gender options are enforced at input.*  
  > *The financial engine calculates the base fare plus statutory 5% GST. Our payment gateway workflow supports UPI, Credit/Debit Cards with simulated SMS OTP verification, NetBanking, and counter cash payments. Once payment is confirmed, the transaction is marked as SUCCESSFUL."*

---

### Scene 6: Atomic Seat Allocation & HTML Boarding Pass (`05:15 - 06:15`)
- **Visual:** Terminal receipt display and automatic browser launch of `tickets/ticket_TXN-XXXXX.html`.
- **Action:**
  1. Show unique PNR generated: e.g. `PNR-20261205-18293`.
  2. Switch to the newly opened browser window showing the digital HTML/CSS boarding pass with QR code.
- **Narration:**
  > *"Simultaneous booking collisions are prevented using synchronized thread-level locks in `BookingEngine.reserveSeats()`. If two users select the same seat at the exact same millisecond, the second attempt is safely rolled back.*  
  > *Every confirmed booking generates a unique Passenger Name Record (PNR) following the standard transport format: `PNR-YYYYMMDD-XXXXX`. Simultaneously, the system generates a styled, printable HTML e-ticket containing an encrypted verification QR code that conductors can scan at boarding."*

---

### Scene 7: Free Local WhatsApp Desktop Ticket Delivery (`06:15 - 07:15`)
- **Visual:** Terminal showing WhatsApp dispatch notification -> WhatsApp Desktop application launch.
- **Action:**
  1. Point out the terminal message: `[✓] Launching installed WhatsApp Desktop app for number: +918055352323`.
  2. Explain the background automation driver (`whatsapp://send` URI scheme and automated keystroke trigger).
  3. Show the WhatsApp delivery audit table in the Admin/Operator console showing status `SENT` or `PENDING`.
- **Narration:**
  > *"A standout feature of this system is zero-cost, API-free WhatsApp ticket delivery. Rather than requiring expensive paid third-party enterprise cloud gateways, our system uses the registered Windows desktop application protocol `whatsapp://send` coupled with an asynchronous background keystroke automation driver.*  
  > *Every dispatch attempt is audited in `whatsapp_deliveries.txt`, complete with retry attempt counters and duplicate-send prevention."*

---

### Scene 8: Cancellation & Refund Lifecycle (`07:15 - 08:15`)
- **Visual:** Customer Dashboard -> Option 3: Cancel a Booking.
- **Action:**
  1. Input the PNR or Booking ID just created.
  2. Show the cancellation breakdown: 10% cancellation charge deducted, 90% refund payable.
  3. Confirm cancellation.
  4. Show cancellation reference `CXL-XXXXX` and refund status `PENDING`.
  5. Return to the seat search to demonstrate that Seats `01` and `02` are immediately restored to available status (`[01]`, `[02]`).
- **Narration:**
  > *"The cancellation workflow is governed by strict business logic. In compliance with transport policies, a standard 10% service charge is retained, while 90% of the fare is credited as an audited refund record with status `PENDING`.*  
  > *Crucially, the seats are instantaneously returned to the active fleet inventory, allowing other passengers to book them immediately without database locking issues."*

---

### Scene 9: Administrator Console, Analytics & Temporal Access (TRBAC) (`08:15 - 09:15`)
- **Visual:** Log out from customer, log in as `admin` with `Admin@123`.
- **Action:**
  1. Select Option 6: Platform Analytics Dashboard (gross revenue, cancellations, net revenue).
  2. Select Option 7: Bus-Wise Booking & Utility Report.
  3. Select Option 16: Manage Temporal Access & Shift Policy (TRBAC) (show operator shift hours 06:00–23:00, 30-min booking cutoff, 2-hr cancellation cutoff).
- **Narration:**
  > *"Switching to the Administrator Console, executive management gains real-time visibility into net platform revenue, cancellation penalties, route occupancy utility, and monthly sales trends.*  
  > *Furthermore, our Temporal Role-Based Access Control (TRBAC) engine enforces operational time-locks: counter operators can only execute bookings during designated shift hours, tickets cannot be booked after a bus has departed or within 30 minutes of departure, and cancellations are locked within 2 hours of departure."*

---

### Scene 10: Automated Test Suite (50 Tests) & Conclusion (`09:15 - 10:00`)
- **Visual:** Terminal executing `java ComprehensiveSystemTest`.
- **Action:**
  1. Run `java ComprehensiveSystemTest` in terminal.
  2. Show all 50 tests passing with zero failures.
- **Narration:**
  > *"To rigorously validate system integrity, we engineered an automated QA test suite comprising 50 distinct unit and integration test cases covering cryptographic hashing, account lockouts, concurrency safety, PNR lookup, refund policies, and temporal authorization.*  
  > *As demonstrated, all 50 test cases pass with zero failures. The Aeroline Travels system stands as a complete, robust, secure, and college-ready software engineering project. Thank you for your time, and I welcome any questions."*
