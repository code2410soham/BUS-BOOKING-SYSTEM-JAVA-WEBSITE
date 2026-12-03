# Aeroline Travels — Application Output Screenshots Index

This directory contains 14 real captured screenshots obtained directly from executing the compiled Java Bus Reservation Management System.

---

### Screenshot Catalog

| File Name | Screen Title | Key Implemented Features Demonstrated |
|---|---|---|
| `01_Application_Startup.png` | Application Startup & Main Portal | ANSI art banner, dynamic live clock banner showing current Day of Week, Date and Time (`Tuesday, 2026-11-24 \| 14:05:29`), 6-option main portal menu. |
| `02_Login_And_Registration.png` | Passenger Authentication & Security Clearance | PBKDF2 credential verification, masked password entry, temporal clearance check, role validation, session establishment. |
| `03_Admin_Dashboard.png` | Administrator Metrics & Revenue Analytics | Platform-wide operational metrics, active vs inactive buses, confirmed/cancelled booking tally, gross ticket revenue, cancellation penalty retention, net revenue calculation. |
| `04_Passenger_Dashboard.png` | Passenger Dashboard & Loyalty Summary | Personalized passenger statistics, upcoming journey count, total spent, loyalty point accumulation (1 pt per Rs. 100), tiered membership status (Bronze, Silver, Gold, Platinum). |
| `05_Bus_Route_Management.png` | Fleet Schedule & Route Management | System-wide fleet roster: Unique Bus IDs, service names, coach types (AC Seater, Sleeper), source, destination, departure/arrival times, fare, seat capacity, operational status. |
| `06_Bus_Search_Fuzzy.png` | Bus Search with 3-Tier Typo Tolerance | Intelligent typo-tolerant fuzzy matching (e.g., inputting `Mumbaii` -> auto-corrected to `Mumbai`), advance booking horizon validation, route table with fares. |
| `07_Seat_Selection_Map.png` | Interactive Real-Time Dynamic Seat Map | Visual ASCII/ANSI coach layout with front driver cabin, central aisle, 4-column seat matrix, real-time booked (`[XX]`) vs available (`[03]`) seat indicators. |
| `08_Passenger_Details_Form.png` | Multi-Passenger Booking Manifest Form | Passenger name validation, age boundary validation (1–120), gender selection (M/F/O), seat assignment mapping for up to 6 tickets per booking. |
| `09_Successful_Booking_Payment.png` | Secure Payment Gateway & Booking Confirmation | Fare breakdown (Base + 5% GST), interactive multi-method payment gateway (UPI, Card, NetBanking, Cash), OTP simulation, atomic seat reservation. |
| `10_Generated_Ticket_PNR.png` | Console E-Ticket Receipt & PNR Summary | Formatted boarding receipt containing unique PNR (`PNR-YYYYMMDD-XXXXX`), transaction ID, travel date, departure/arrival, passenger manifest, payment status. |
| `11_HTML_Boarding_Pass_QR.png` | Digital Boarding Pass & QR Security Payload | Responsive modern HTML/CSS e-ticket with live security QR code generated via `api.qrserver.com`, barcode digest, print-to-PDF button. |
| `12_WhatsApp_Ticket_Delivery.png` | WhatsApp Delivery Audit Log & Manual Transmission | WhatsApp delivery tracking table: Delivery ID, Booking ID, Recipient Phone, Status (`SENT`, `FAILED`, `PENDING`), transmission attempt counter, retry dispatch. |
| `13_Cancellation_And_Refund.png` | Ticket Cancellation & Refund Lifecycle Tracking | Cancellation eligibility verification, 90% refund calculation with 10% penalty, cancellation reference (`CXL-XXXXX`), refund status tracking (`PENDING` -> `PROCESSED`). |
| `14_Validation_Error_Temporal_Auth.png` | Temporal Access & Shift Window Security (TRBAC) | Temporal Role-Based Access Control policy summary: Operator working shifts, operating days, advance booking limits, departure cutoff deadlines, emergency override switch. |

---

### Verification Note
All screenshots were captured directly from the actual terminal execution of `Main.java` running on Java 17+ on Windows.
