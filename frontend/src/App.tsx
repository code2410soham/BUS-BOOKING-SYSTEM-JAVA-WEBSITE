import React from 'react';
import { BrowserRouter, Routes, Route, Navigate } from 'react-router-dom';
import { Navbar } from './components/layout/Navbar';
import { Footer } from './components/layout/Footer';
import { ProtectedRoute } from './components/ProtectedRoute';

// Pages – lazy loaded
import { LandingPage }         from './pages/LandingPage';
import { LoginPage }           from './pages/LoginPage';
import { RegisterPage }        from './pages/RegisterPage';
import { ForgotPasswordPage }  from './pages/ForgotPasswordPage';
import { SearchPage }          from './pages/SearchPage';
import { BusDetailPage }       from './pages/BusDetailPage';
import { BookingWizardPage }   from './pages/BookingWizardPage';
import { BookingConfirmPage }  from './pages/BookingConfirmPage';
import { PNRLookupPage }       from './pages/PNRLookupPage';
import { ContactPage }         from './pages/ContactPage';
import { PrivacyPage }         from './pages/PrivacyPage';
import { TermsPage }           from './pages/TermsPage';
import { CustomerLayout }             from './components/layout/CustomerLayout';
import { CustomerSearchPage }         from './pages/passenger/CustomerSearchPage';
import { CustomerTicketsPage }        from './pages/passenger/CustomerTicketsPage';
import { CustomerCancelPage }         from './pages/passenger/CustomerCancelPage';
import { CustomerProfilePage }        from './pages/passenger/CustomerProfilePage';
import { CustomerReschedulePage }     from './pages/passenger/CustomerReschedulePage';
import { CustomerStatsPage }          from './pages/passenger/CustomerStatsPage';
import { CustomerPnrPage }            from './pages/passenger/CustomerPnrPage';
import { CustomerRouteRequestsPage }  from './pages/passenger/CustomerRouteRequestsPage';
import { AdminDashboardPage }      from './pages/admin/AdminDashboardPage';
import { AdminBusesPage }          from './pages/admin/AdminBusesPage';
import { AdminAddBusPage }         from './pages/admin/AdminAddBusPage';
import { AdminEditBusPage }        from './pages/admin/AdminEditBusPage';
import { AdminDeactivateBusPage }  from './pages/admin/AdminDeactivateBusPage';
import { AdminSalesReportPage }    from './pages/admin/AdminSalesReportPage';
import { AdminBusUtilityPage }     from './pages/admin/AdminBusUtilityPage';
import { AdminMonthlyRevenuePage } from './pages/admin/AdminMonthlyRevenuePage';
import { AdminUsersPage }          from './pages/admin/AdminUsersPage';
import { AdminBookingsPage }       from './pages/admin/AdminBookingsPage';
import { AdminForceCancelPage }    from './pages/admin/AdminForceCancelPage';
import { AdminRefundsPage }        from './pages/admin/AdminRefundsPage';
import { AdminWhatsAppPage }       from './pages/admin/AdminWhatsAppPage';
import { AdminExportCsvPage }      from './pages/admin/AdminExportCsvPage';
import { AdminRouteRequestsPage }  from './pages/admin/AdminRouteRequestsPage';
import { AdminVerifyPnrPage }      from './pages/admin/AdminVerifyPnrPage';
import { AdminTemporalPage }       from './pages/admin/AdminTemporalPage';
import { AdminPurgeHistoryPage }   from './pages/admin/AdminPurgeHistoryPage';
import { AdminProfilePage }        from './pages/admin/AdminProfilePage';
import { AdminLayout }             from './components/layout/AdminLayout';
import { OperatorLayout }                 from './components/layout/OperatorLayout';
import { OperatorDashboard }              from './pages/operator/OperatorDashboard';
import { OperatorRegisterPassengerPage }  from './pages/operator/OperatorRegisterPassengerPage';
import { OperatorBookTicketPage }         from './pages/operator/OperatorBookTicketPage';
import { OperatorVerifyPnrPage }          from './pages/operator/OperatorVerifyPnrPage';
import { OperatorCancelPage }             from './pages/operator/OperatorCancelPage';
import { OperatorWhatsAppPage }           from './pages/operator/OperatorWhatsAppPage';
import { OperatorReschedulePage }         from './pages/operator/OperatorReschedulePage';
import { OperatorFleetPage }              from './pages/operator/OperatorFleetPage';
import { OperatorProfilePage }            from './pages/operator/OperatorProfilePage';

function Layout({ children }: { children: React.ReactNode }) {
  return (
    <div className="min-h-screen flex flex-col">
      <Navbar />
      <main className="flex-1">{children}</main>
      <Footer />
    </div>
  );
}

function App() {
  return (
    <BrowserRouter>
      <Routes>
        {/* Public */}
        <Route path="/" element={<Layout><LandingPage /></Layout>} />
        <Route path="/login" element={<Layout><LoginPage /></Layout>} />
        <Route path="/register" element={<Layout><RegisterPage /></Layout>} />
        <Route path="/forgot-password" element={<Layout><ForgotPasswordPage /></Layout>} />
        <Route path="/search" element={<Layout><SearchPage /></Layout>} />
        <Route path="/buses/:busId" element={<Layout><BusDetailPage /></Layout>} />
        <Route path="/pnr" element={<Layout><PNRLookupPage /></Layout>} />
        <Route path="/contact" element={<Layout><ContactPage /></Layout>} />
        <Route path="/privacy" element={<Layout><PrivacyPage /></Layout>} />
        <Route path="/terms" element={<Layout><TermsPage /></Layout>} />

        {/* Booking flow – authenticated */}
        <Route path="/book/:busId" element={
          <ProtectedRoute>
            <Layout><BookingWizardPage /></Layout>
          </ProtectedRoute>
        } />
        <Route path="/booking/confirm/:bookingId" element={
          <ProtectedRoute>
            <Layout><BookingConfirmPage /></Layout>
          </ProtectedRoute>
        } />

        {/* Customer dashboard – wrapped in CustomerLayout with collapsible sidebar & minimal header */}
        <Route path="/dashboard" element={
          <ProtectedRoute roles={['CUSTOMER']}>
            <CustomerLayout><CustomerTicketsPage /></CustomerLayout>
          </ProtectedRoute>
        } />
        <Route path="/dashboard/search" element={
          <ProtectedRoute roles={['CUSTOMER']}>
            <CustomerLayout><CustomerSearchPage /></CustomerLayout>
          </ProtectedRoute>
        } />
        <Route path="/dashboard/tickets" element={
          <ProtectedRoute roles={['CUSTOMER']}>
            <CustomerLayout><CustomerTicketsPage /></CustomerLayout>
          </ProtectedRoute>
        } />
        <Route path="/dashboard/bookings" element={
          <ProtectedRoute roles={['CUSTOMER']}>
            <CustomerLayout><CustomerTicketsPage /></CustomerLayout>
          </ProtectedRoute>
        } />
        <Route path="/dashboard/cancel" element={
          <ProtectedRoute roles={['CUSTOMER']}>
            <CustomerLayout><CustomerCancelPage /></CustomerLayout>
          </ProtectedRoute>
        } />
        <Route path="/dashboard/cancellations" element={
          <ProtectedRoute roles={['CUSTOMER']}>
            <CustomerLayout><CustomerCancelPage /></CustomerLayout>
          </ProtectedRoute>
        } />
        <Route path="/dashboard/profile" element={
          <ProtectedRoute roles={['CUSTOMER']}>
            <CustomerLayout><CustomerProfilePage /></CustomerLayout>
          </ProtectedRoute>
        } />
        <Route path="/dashboard/reschedule" element={
          <ProtectedRoute roles={['CUSTOMER']}>
            <CustomerLayout><CustomerReschedulePage /></CustomerLayout>
          </ProtectedRoute>
        } />
        <Route path="/dashboard/stats" element={
          <ProtectedRoute roles={['CUSTOMER']}>
            <CustomerLayout><CustomerStatsPage /></CustomerLayout>
          </ProtectedRoute>
        } />
        <Route path="/dashboard/payments" element={
          <ProtectedRoute roles={['CUSTOMER']}>
            <CustomerLayout><CustomerStatsPage /></CustomerLayout>
          </ProtectedRoute>
        } />
        <Route path="/dashboard/pnr" element={
          <ProtectedRoute roles={['CUSTOMER']}>
            <CustomerLayout><CustomerPnrPage /></CustomerLayout>
          </ProtectedRoute>
        } />
        <Route path="/dashboard/route-requests" element={
          <ProtectedRoute roles={['CUSTOMER']}>
            <CustomerLayout><CustomerRouteRequestsPage /></CustomerLayout>
          </ProtectedRoute>
        } />
        <Route path="/dashboard/requests" element={
          <ProtectedRoute roles={['CUSTOMER']}>
            <CustomerLayout><CustomerRouteRequestsPage /></CustomerLayout>
          </ProtectedRoute>
        } />

        {/* Admin – wrapped in AdminLayout with collapsible sidebar & minimal header */}
        <Route path="/admin" element={
          <ProtectedRoute roles={['ADMIN']}>
            <AdminLayout><AdminDashboardPage /></AdminLayout>
          </ProtectedRoute>
        } />
        <Route path="/admin/fleet/add" element={
          <ProtectedRoute roles={['ADMIN']}>
            <AdminLayout><AdminAddBusPage /></AdminLayout>
          </ProtectedRoute>
        } />
        <Route path="/admin/buses" element={
          <ProtectedRoute roles={['ADMIN']}>
            <AdminLayout><AdminBusesPage /></AdminLayout>
          </ProtectedRoute>
        } />
        <Route path="/admin/fleet/edit" element={
          <ProtectedRoute roles={['ADMIN']}>
            <AdminLayout><AdminEditBusPage /></AdminLayout>
          </ProtectedRoute>
        } />
        <Route path="/admin/fleet/deactivate" element={
          <ProtectedRoute roles={['ADMIN']}>
            <AdminLayout><AdminDeactivateBusPage /></AdminLayout>
          </ProtectedRoute>
        } />
        <Route path="/admin/reports" element={
          <ProtectedRoute roles={['ADMIN']}>
            <AdminLayout><AdminDashboardPage /></AdminLayout>
          </ProtectedRoute>
        } />
        <Route path="/admin/reports/analytics" element={
          <ProtectedRoute roles={['ADMIN']}>
            <AdminLayout><AdminDashboardPage /></AdminLayout>
          </ProtectedRoute>
        } />
        <Route path="/admin/reports/sales" element={
          <ProtectedRoute roles={['ADMIN']}>
            <AdminLayout><AdminSalesReportPage /></AdminLayout>
          </ProtectedRoute>
        } />
        <Route path="/admin/reports/bus-utility" element={
          <ProtectedRoute roles={['ADMIN']}>
            <AdminLayout><AdminBusUtilityPage /></AdminLayout>
          </ProtectedRoute>
        } />
        <Route path="/admin/reports/monthly" element={
          <ProtectedRoute roles={['ADMIN']}>
            <AdminLayout><AdminMonthlyRevenuePage /></AdminLayout>
          </ProtectedRoute>
        } />
        <Route path="/admin/users" element={
          <ProtectedRoute roles={['ADMIN']}>
            <AdminLayout><AdminUsersPage /></AdminLayout>
          </ProtectedRoute>
        } />
        <Route path="/admin/bookings" element={
          <ProtectedRoute roles={['ADMIN']}>
            <AdminLayout><AdminBookingsPage /></AdminLayout>
          </ProtectedRoute>
        } />
        <Route path="/admin/bookings/force-cancel" element={
          <ProtectedRoute roles={['ADMIN']}>
            <AdminLayout><AdminForceCancelPage /></AdminLayout>
          </ProtectedRoute>
        } />
        <Route path="/admin/bookings/refunds" element={
          <ProtectedRoute roles={['ADMIN']}>
            <AdminLayout><AdminRefundsPage /></AdminLayout>
          </ProtectedRoute>
        } />
        <Route path="/admin/whatsapp" element={
          <ProtectedRoute roles={['ADMIN', 'OPERATOR']}>
            <AdminLayout><AdminWhatsAppPage /></AdminLayout>
          </ProtectedRoute>
        } />
        <Route path="/admin/data/export" element={
          <ProtectedRoute roles={['ADMIN']}>
            <AdminLayout><AdminExportCsvPage /></AdminLayout>
          </ProtectedRoute>
        } />
        <Route path="/admin/routes/requests" element={
          <ProtectedRoute roles={['ADMIN']}>
            <AdminLayout><AdminRouteRequestsPage /></AdminLayout>
          </ProtectedRoute>
        } />
        <Route path="/admin/tickets/verify" element={
          <ProtectedRoute roles={['ADMIN']}>
            <AdminLayout><AdminVerifyPnrPage /></AdminLayout>
          </ProtectedRoute>
        } />
        <Route path="/admin/temporal" element={
          <ProtectedRoute roles={['ADMIN']}>
            <AdminLayout><AdminTemporalPage /></AdminLayout>
          </ProtectedRoute>
        } />
        <Route path="/admin/system/purge" element={
          <ProtectedRoute roles={['ADMIN']}>
            <AdminLayout><AdminPurgeHistoryPage /></AdminLayout>
          </ProtectedRoute>
        } />
        <Route path="/admin/profile" element={
          <ProtectedRoute roles={['ADMIN']}>
            <AdminLayout><AdminProfilePage /></AdminLayout>
          </ProtectedRoute>
        } />

        {/* Operator – wrapped in OperatorLayout with collapsible sidebar & minimal header */}
        <Route path="/operator" element={
          <ProtectedRoute roles={['OPERATOR']}>
            <OperatorLayout><OperatorDashboard /></OperatorLayout>
          </ProtectedRoute>
        } />
        <Route path="/operator/bookings" element={
          <ProtectedRoute roles={['OPERATOR']}>
            <OperatorLayout><OperatorDashboard /></OperatorLayout>
          </ProtectedRoute>
        } />
        <Route path="/operator/register-passenger" element={
          <ProtectedRoute roles={['OPERATOR']}>
            <OperatorLayout><OperatorRegisterPassengerPage /></OperatorLayout>
          </ProtectedRoute>
        } />
        <Route path="/operator/book" element={
          <ProtectedRoute roles={['OPERATOR']}>
            <OperatorLayout><OperatorBookTicketPage /></OperatorLayout>
          </ProtectedRoute>
        } />
        <Route path="/operator/verify-pnr" element={
          <ProtectedRoute roles={['OPERATOR']}>
            <OperatorLayout><OperatorVerifyPnrPage /></OperatorLayout>
          </ProtectedRoute>
        } />
        <Route path="/operator/cancel" element={
          <ProtectedRoute roles={['OPERATOR']}>
            <OperatorLayout><OperatorCancelPage /></OperatorLayout>
          </ProtectedRoute>
        } />
        <Route path="/operator/whatsapp" element={
          <ProtectedRoute roles={['OPERATOR']}>
            <OperatorLayout><OperatorWhatsAppPage /></OperatorLayout>
          </ProtectedRoute>
        } />
        <Route path="/operator/reschedule" element={
          <ProtectedRoute roles={['OPERATOR']}>
            <OperatorLayout><OperatorReschedulePage /></OperatorLayout>
          </ProtectedRoute>
        } />
        <Route path="/operator/fleet" element={
          <ProtectedRoute roles={['OPERATOR']}>
            <OperatorLayout><OperatorFleetPage /></OperatorLayout>
          </ProtectedRoute>
        } />
        <Route path="/operator/profile" element={
          <ProtectedRoute roles={['OPERATOR']}>
            <OperatorLayout><OperatorProfilePage /></OperatorLayout>
          </ProtectedRoute>
        } />

        {/* Unauthorized */}
        <Route path="/unauthorized" element={
          <Layout>
            <div className="max-w-2xl mx-auto px-4 py-24 text-center">
              <h1 className="text-3xl font-bold text-charcoal mb-4">Access Denied</h1>
              <p className="text-slate-500 mb-8">You don't have permission to view this page.</p>
              <a href="/" className="btn-primary">Go Home</a>
            </div>
          </Layout>
        } />

        <Route path="*" element={<Navigate to="/" replace />} />
      </Routes>
    </BrowserRouter>
  );
}

export default App;
