import axios from 'axios';

const api = axios.create({
  baseURL: '/api',
  headers: { 'Content-Type': 'application/json' },
  timeout: 30000,
});

// Attach JWT to every request
api.interceptors.request.use((config) => {
  const token = localStorage.getItem('accessToken');
  if (token) {
    config.headers.Authorization = `Bearer ${token}`;
  }
  return config;
});

// Auto-redirect on 401 for protected endpoints only (never reload during login/auth attempts)
api.interceptors.response.use(
  (res) => res,
  async (error) => {
    const originalRequest = error.config;
    const url: string = originalRequest?.url || '';
    const isAuthEndpoint = url.includes('/auth/login')
      || url.includes('/auth/register')
      || url.includes('/auth/refresh')
      || url.includes('/auth/forgot-password')
      || url.includes('/auth/verify-otp')
      || url.includes('/auth/reset-password');

    if (error.response?.status === 401 && !isAuthEndpoint && !originalRequest._retry) {
      const refreshToken = localStorage.getItem('refreshToken');
      if (refreshToken) {
        originalRequest._retry = true;
        try {
          const r = await axios.post('/api/auth/refresh', { refreshToken });
          const newAccess = r.data?.accessToken;
          if (newAccess) {
            localStorage.setItem('accessToken', newAccess);
            if (r.data?.user) {
              localStorage.setItem('user', JSON.stringify(r.data.user));
            }
            originalRequest.headers.Authorization = `Bearer ${newAccess}`;
            return api(originalRequest);
          }
        } catch {
          // fall through to clear session
        }
      }
      if (window.location.pathname !== '/login') {
        localStorage.removeItem('accessToken');
        localStorage.removeItem('refreshToken');
        localStorage.removeItem('user');
        window.location.href = '/login';
      }
    }
    return Promise.reject(error);
  }
);

export default api;

// ── Auth ───────────────────────────────────────────────────────────────

export const authApi = {
  login:          (username: string, password: string, expectedRole?: string) =>
    api.post('/auth/login', { username, password, expectedRole }),
  refresh:        (refreshToken: string) =>
    api.post('/auth/refresh', { refreshToken }),
  operatorWindow: () => api.get('/auth/operator-window'),
  logout:         () => api.post('/auth/logout'),
  register:       (data: { username: string; password: string; fullName: string; phone: string; email?: string }) =>
    api.post('/auth/register', data),
  me:             () => api.get('/auth/me'),
  changePassword: (oldPassword: string, newPassword: string) =>
    api.post('/auth/change-password', { oldPassword, newPassword }),
  updateProfile:  (data: { fullName?: string; phone?: string; address?: string }) =>
    api.put('/auth/profile', data),
  sendEmailOtp:   (email: string) =>
    api.post('/auth/email/send-otp', { email }),
  verifyEmailOtp: (email: string, otp: string) =>
    api.post('/auth/email/verify-otp', { email, otp }),
  forgotPassword: (email: string) =>
    api.post('/auth/forgot-password', { email }),
  smtpStatus:     () => api.get('/auth/smtp-status'),
  verifyOtp:      (email: string, otp: string) =>
    api.post('/auth/verify-otp', { email, otp }),
  resetPassword:  (resetToken: string, newPassword: string) =>
    api.post('/auth/reset-password', { resetToken, newPassword }),
};

// ── Buses ──────────────────────────────────────────────────────────────

export const busApi = {
  search:   (from?: string, to?: string, date?: string) =>
    api.get('/buses/search', { params: { from, to, date } }),
  cities:   () => api.get('/buses/cities'),
  getOne:   (busId: string) => api.get(`/buses/${busId}`),
  getSeats: (busId: string, date: string) =>
    api.get(`/buses/${busId}/seats`, { params: { date } }),
  getAll:        () => api.get('/buses'),
  bookingCounts: () => api.get('/buses/booking-counts'),
  create:        (data: object) => api.post('/buses', data),
  update:        (busId: string, data: object) => api.put(`/buses/${busId}`, data),
  deactivate:    (busId: string) => api.put(`/buses/${busId}/deactivate`),
  activate:      (busId: string) => api.put(`/buses/${busId}/activate`),
  delete:        (busId: string) => api.delete(`/buses/${busId}`),
};

// ── Bookings ───────────────────────────────────────────────────────────

export const bookingApi = {
  create:           (data: object) => api.post('/bookings', data),
  myBookings:       () => api.get('/bookings/my'),
  myStats:          () => api.get('/bookings/stats/my'),
  getOne:           (bookingId: string) => api.get(`/bookings/${bookingId}`),
  getAll:           () => api.get('/bookings'),
  lookupPnr:        (pnr: string) => api.get(`/bookings/pnr/${pnr}`),
  refundPreview:    (bookingId: string) => api.get(`/bookings/${bookingId}/refund-preview`),
  cancel:           (bookingId: string, reason?: string) =>
    api.post(`/bookings/${bookingId}/cancel`, { reason }),
  reschedule:       (bookingId: string, newDate: string, seatNumbers?: number[]) =>
    api.post(`/bookings/${bookingId}/reschedule`, { newDate, seatNumbers }),
  myPayments:       () => api.get('/bookings/payments/my'),
  myCancellations:  () => api.get('/bookings/cancellations/my'),
};

// ── Tickets ────────────────────────────────────────────────────────────

export const ticketApi = {
  viewUrl:     (bookingId: string) => `/api/tickets/${bookingId}/html`,
  pdfUrl:      (bookingId: string) => `/api/tickets/${bookingId}/pdf`,
  downloadUrl: (bookingId: string) => `/api/tickets/${bookingId}/download`,
};

// ── WhatsApp ───────────────────────────────────────────────────────────

export const whatsappApi = {
  send:         (bookingId: string, phone?: string, force?: boolean) =>
    api.post('/whatsapp/send', { bookingId, phone, force: force ?? false }),
  status:       (bookingId: string) => api.get(`/whatsapp/status/${bookingId}`),
  allDeliveries:() => api.get('/whatsapp/deliveries'),
};

// ── Admin ──────────────────────────────────────────────────────────────

export const adminApi = {
  dashboard:         () => api.get('/admin/dashboard'),
  users:             () => api.get('/admin/users'),
  createUser:        (data: object) => api.post('/admin/users', data),
  unlockUser:        (username: string) => api.put(`/admin/users/${username}/unlock`),
  lockUser:          (username: string) => api.put(`/admin/users/${username}/lock`),
  updateUserRole:    (username: string, role: string) =>
    api.put(`/admin/users/${username}/role`, { role }),
  resetPassword:     (username: string, newPassword: string) =>
    api.put(`/admin/users/${username}/reset-password`, { newPassword }),
  revenueReport:     () => api.get('/admin/reports/revenue'),
  busUtilityReport:  () => api.get('/admin/reports/bus-utility'),
  monthlyRevenue:    () => api.get('/admin/reports/monthly'),
  allBookings:       () => api.get('/admin/bookings'),
  allPayments:       () => api.get('/admin/payments'),
  allCancellations:  () => api.get('/admin/cancellations'),
  processRefund:     (cancelRef: string, data: { refundAmount?: number; transactionRef?: string; status?: string; notes?: string }) =>
    api.put(`/admin/cancellations/${cancelRef}/process-refund`, data),
  verifyPnr:         (pnr: string) => api.get(`/admin/tickets/verify/${encodeURIComponent(pnr)}`),
  purgeHistory:      (data: { scope: string; confirmPhrase: string; reason?: string }) =>
    api.post('/admin/bookings/purge', data),
  routeRequests:     () => api.get('/admin/route-requests'),
  replyRouteRequest: (requestId: string, data: { status?: string; adminReply?: string }) =>
    api.put(`/admin/route-requests/${requestId}`, data),
  auditLogs:         (limit = 200) => api.get('/admin/audit-logs', { params: { limit } }),
  getTemporal:       () => api.get('/admin/temporal'),
  updateTemporal:    (data: object) => api.put('/admin/temporal', data),
  exportBookingsCsv: () => '/api/admin/bookings/export',
  confirmPayment:    (paymentRef: string) => api.put(`/admin/payments/${paymentRef}/confirm`),
  emailStatus:       () => api.get('/admin/emails/status'),
  emailDeliveries:   () => api.get('/admin/emails/deliveries'),
  sendTestEmail:     (to?: string) => api.post('/admin/emails/test', { to }),
};

// ── Route Requests ─────────────────────────────────────────────────────

export const routeRequestApi = {
  submit:     (data: { source: string; destination: string; preferredTime: string; notes: string }) =>
    api.post('/route-requests', data),
  myRequests: () => api.get('/route-requests/my'),
};

// ── Operator ───────────────────────────────────────────────────────────

export const operatorApi = {
  shiftStatus:       () => api.get('/operator/shift-status'),
  passengers:        () => api.get('/operator/passengers'),
  registerPassenger: (data: { username: string; password: string; fullName: string; phone: string; email?: string }) =>
    api.post('/operator/passengers', data),
  verifyPnr:         (pnr: string) => api.get(`/operator/tickets/verify/${encodeURIComponent(pnr)}`),
};
