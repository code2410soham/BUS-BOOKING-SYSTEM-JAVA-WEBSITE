// API & Auth types

export interface User {
  username: string;
  fullName: string;
  phone: string;
  email: string;
  emailVerified?: boolean;
  address?: string;
  role: 'ADMIN' | 'OPERATOR' | 'CUSTOMER';
  createdAt: string;
  lastLogin: string;
}

export interface EmailDeliveryLog {
  bookingId: string;
  email: string;
  eventType: string;
  status: 'SENT' | 'FAILED' | 'NOT_CONFIGURED' | 'SKIPPED_NO_EMAIL' | 'SKIPPED_UNVERIFIED';
  sentAt: string;
  error: string;
  attemptCount: number;
}

export interface Bus {
  busId: string;
  busName: string;
  busType: string;
  source: string;
  destination: string;
  depTime: string;
  arrTime: string;
  fare: number;
  totalSeats: number;
  status: 'ACTIVE' | 'DELAYED' | 'CANCELLED' | 'COMPLETED' | 'INACTIVE';
  operatorId?: string;
  stops?: string;
  operationalDays?: string;
}

export interface AuditLog {
  timestamp: string;
  username: string;
  role: string;
  action: string;
  details: string;
}

export interface TemporalPolicy {
  operatorStartHour: number;
  operatorStartMinute: number;
  operatorEndHour: number;
  operatorEndMinute: number;
  operatorAllowedDays: string[];
  maxAdvanceBookingDays: number;
  bookingCutoffMinutes: number;
  cancellationCutoffHours: number;
  rescheduleCutoffHours: number;
  emergencyOverride24x7: boolean;
  operatorWindowActive: boolean;
  serverTime: string;
}

export interface PassengerStats {
  totalBookings: number;
  upcomingJourneys: number;
  completedJourneys: number;
  cancelledBookings: number;
  totalSpent: number;
  loyaltyPoints: number;
  loyaltyTier: string;
}

export interface RefundPreview {
  allowed: boolean;
  originalFare: number;
  refundAmount: number;
  refundPercent: number;
  reason: string;
}

export interface Passenger {
  name: string;
  age: number;
  gender: 'M' | 'F' | 'O';
}

export interface Booking {
  bookingId: string;
  pnr: string;
  username: string;
  busId: string;
  date: string;
  seatNumbers: number[];
  passengers: Passenger[];
  farePaid: number;
  paymentStatus: 'PENDING' | 'SUCCESSFUL' | 'FAILED' | 'REFUNDED';
  paymentRef: string;
  status: 'BOOKED' | 'CANCELLED' | 'PENDING';
  timestamp: string;
}

export interface Payment {
  paymentRef: string;
  bookingId: string;
  username: string;
  amount: number;
  method: string;
  status: string;
  timestamp: string;
  notes: string;
}

export interface CancellationRecord {
  cancelRef: string;
  bookingId: string;
  username: string;
  originalFare: number;
  refundAmount: number;
  refundStatus: string;
  timestamp: string;
  reason: string;
}

export interface WhatsAppDelivery {
  deliveryId: string;
  bookingId: string;
  phone: string;
  status: 'PENDING' | 'QUEUED' | 'SENT' | 'FAILED' | 'UNKNOWN';
  attemptCount: number;
  lastAttempt: string;
  notes: string;
}

export interface RouteRequest {
  requestId: string;
  username: string;
  source: string;
  destination: string;
  preferredTime: string;
  notes: string;
  status: 'PENDING' | 'APPROVED' | 'REJECTED';
  timestamp: string;
  adminReply: string;
}

export interface SeatAvailability {
  busId: string;
  totalSeats: number;
  occupied: number[];
  date: string;
}

export interface AdminDashboard {
  totalUsers: number;
  totalBuses: number;
  activeBuses: number;
  inactiveBuses: number;
  totalBookings: number;
  confirmedBookings: number;
  cancelledBookings: number;
  pendingBookings: number;
  grossRevenue: number;
  cancelPenalties: number;
  netRevenue: number;
  totalPayments: number;
}

export interface BusUtilityRow {
  busId: string;
  busName: string;
  busType: string;
  route: string;
  status: string;
  totalSeats: number;
  totalBookings: number;
  confirmedBookings: number;
  cancelledBookings: number;
  seatsBooked: number;
  activeDates: number;
  utilizationPct: number;
  grossRevenue: number;
}

export interface MonthlyRevenueRow {
  month: string;
  confirmedBookings: number;
  cancelledBookings: number;
  grossRevenue: number;
  refundsIssued: number;
  penaltiesRetained: number;
  netRevenue: number;
}

export interface PnrVerificationResult {
  booking: Booking;
  bus: Bus | null;
  user: (User & { locked?: boolean; failedAttempts?: number }) | null;
  payment: Payment | null;
  cancellation: CancellationRecord | null;
  validForTravel: boolean;
}

export interface BookingRequest {
  busId: string;
  date: string;
  seatNumbers: number[];
  passengers: { name: string; age: number; gender: string }[];
  paymentMethod: string;
}
