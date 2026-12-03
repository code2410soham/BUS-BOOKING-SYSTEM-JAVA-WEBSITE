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
import { PassengerDashboard }  from './pages/passenger/PassengerDashboard';
import { AdminDashboardPage }  from './pages/admin/AdminDashboardPage';
import { AdminBusesPage }      from './pages/admin/AdminBusesPage';
import { AdminUsersPage }      from './pages/admin/AdminUsersPage';
import { AdminBookingsPage }   from './pages/admin/AdminBookingsPage';
import { AdminReportsPage }    from './pages/admin/AdminReportsPage';
import { AdminWhatsAppPage }   from './pages/admin/AdminWhatsAppPage';
import { AdminTemporalPage }   from './pages/admin/AdminTemporalPage';
import { OperatorDashboard }   from './pages/operator/OperatorDashboard';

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

        {/* Customer dashboard */}
        <Route path="/dashboard/*" element={
          <ProtectedRoute roles={['CUSTOMER']}>
            <Layout><PassengerDashboard /></Layout>
          </ProtectedRoute>
        } />

        {/* Admin */}
        <Route path="/admin" element={
          <ProtectedRoute roles={['ADMIN']}>
            <Layout><AdminDashboardPage /></Layout>
          </ProtectedRoute>
        } />
        <Route path="/admin/buses" element={
          <ProtectedRoute roles={['ADMIN']}>
            <Layout><AdminBusesPage /></Layout>
          </ProtectedRoute>
        } />
        <Route path="/admin/users" element={
          <ProtectedRoute roles={['ADMIN']}>
            <Layout><AdminUsersPage /></Layout>
          </ProtectedRoute>
        } />
        <Route path="/admin/bookings" element={
          <ProtectedRoute roles={['ADMIN']}>
            <Layout><AdminBookingsPage /></Layout>
          </ProtectedRoute>
        } />
        <Route path="/admin/reports" element={
          <ProtectedRoute roles={['ADMIN']}>
            <Layout><AdminReportsPage /></Layout>
          </ProtectedRoute>
        } />
        <Route path="/admin/whatsapp" element={
          <ProtectedRoute roles={['ADMIN', 'OPERATOR']}>
            <Layout><AdminWhatsAppPage /></Layout>
          </ProtectedRoute>
        } />
        <Route path="/admin/temporal" element={
          <ProtectedRoute roles={['ADMIN']}>
            <Layout><AdminTemporalPage /></Layout>
          </ProtectedRoute>
        } />

        {/* Operator */}
        <Route path="/operator/*" element={
          <ProtectedRoute roles={['OPERATOR']}>
            <Layout><OperatorDashboard /></Layout>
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
