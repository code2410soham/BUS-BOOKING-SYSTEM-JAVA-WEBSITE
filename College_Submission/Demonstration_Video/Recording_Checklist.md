# Aeroline Travels — Project Video Recording Checklist

This checklist guarantees a smooth, high-definition recording of the 7–10 minute demonstration video.

---

### Phase 1: Pre-Recording Environment Setup

- [ ] **Display & Resolution:**
  - Set screen resolution to **1920 x 1080 (1080p, 16:9 ratio)**.
  - Set Windows display scaling to **100%** (avoids UI blurring).
  - Hide desktop icons, taskbar notifications, and close background applications.
- [ ] **Terminal Setup:**
  - Use **Windows Terminal** (provides full ANSI color rendering and box-drawing font support).
  - Font: **Consolas** or **Cascadia Code**, size: **16pt** (clean, crisp, and easily readable on mobile/desktop screens).
  - Background color: Dark theme (`#0d1117` or standard PowerShell blue/black).
- [ ] **Browser Setup:**
  - Google Chrome or Microsoft Edge ready to display the generated HTML boarding pass.
  - Set default zoom to **100%**.
- [ ] **WhatsApp Desktop Setup:**
  - Ensure WhatsApp Desktop application is installed on the machine.
  - Ensure an active contact or self-chat is accessible for ticket delivery demonstration.
- [ ] **Audio & Microphone:**
  - USB or headset microphone tested for clear voice input.
  - Background noise suppression / quiet room.

---

### Phase 2: System Data Cleanliness Check

- [ ] Clean and recompile the project:
  ```powershell
  cd "d:\ZEAL\SY\SEM 3\JAVA\BUS BOOKING SYSTEM JAVA"
  javac -encoding UTF-8 *.java
  ```
- [ ] Run the automated test suite to confirm 100% operational status:
  ```powershell
  java ComprehensiveSystemTest
  ```
  *(Verify output shows: `TEST RESULTS: 50 PASSED, 0 FAILED`)*.
- [ ] Ensure `users.txt` contains test accounts:
  - Admin: `admin` / `Admin@123`
  - Operator: `operator` / `Operator@123`
  - Customer: `soham` / `Soham@123`
- [ ] Verify that `tickets/` folder is accessible.

---

### Phase 3: Step-by-Step Recording Sequence

Follow the scene timestamps in `Demo_Script.md`:

1. **Title Card & Opening (0:00 - 0:45):**
   - Show terminal displaying startup banner and live clock.
   - Deliver Scene 1 introductory narration.
2. **Architecture & Clean Code (0:45 - 1:30):**
   - Show `dir *.java` and execute `javac -encoding UTF-8 *.java`.
3. **Authentication & Lockout Demo (1:30 - 2:45):**
   - Type wrong password twice to demonstrate remaining attempts counter.
   - Log in as customer `soham`.
4. **Fuzzy Search & Dynamic Seat Map (2:45 - 4:00):**
   - Search with typo `Mumbaii` -> `Punee` on a valid future date.
   - Display the dynamic coach seat map layout.
5. **Multi-Passenger Booking & Payment (4:00 - 5:15):**
   - Book seats `01` and `02`, enter passenger names, ages, and genders.
   - Select UPI payment, confirm payment simulation.
6. **Ticket, PNR & HTML Boarding Pass (5:15 - 6:15):**
   - Show console receipt with unique PNR.
   - Switch to browser showing `tickets/ticket_TXN-XXXXX.html` with security QR code.
7. **WhatsApp Delivery Demonstration (6:15 - 7:15):**
   - Show WhatsApp Desktop auto-launch and automated ticket text pre-fill.
   - Show delivery audit status in terminal.
8. **Cancellation & 90% Refund Demo (7:15 - 8:15):**
   - Cancel the booking just made.
   - Show 10% penalty calculation and 90% refund recorded with reference `CXL-XXXXX`.
   - Demonstrate seat release on the bus schedule.
9. **Admin Console & Temporal TRBAC Policies (8:15 - 9:15):**
   - Log in as `admin`.
   - Show Analytics report and Option 16 (TRBAC policy window: shift hours, cutoffs, 24/7 override).
10. **Automated Test Suite & Closing (9:15 - 10:00):**
    - Run `java ComprehensiveSystemTest` demonstrating 50/50 test scenarios passing.
    - Deliver closing statement and acknowledgements.

---

### Phase 4: Post-Recording Quality Review

- [ ] Verify video resolution is at least **1080p (1920x1080)**.
- [ ] Verify audio is clear and synchronized with screen actions.
- [ ] Verify that no passwords or personal credentials other than generic academic placeholders (`Admin@123`, `Soham@123`) were shown.
- [ ] Save the final recording file as `Demonstration_Video.mp4` inside `College_Submission/Demonstration_Video/`.
