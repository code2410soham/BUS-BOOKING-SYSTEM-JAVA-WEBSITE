import React, { useState, useEffect } from 'react';
import { Link, useLocation } from 'react-router-dom';
import { bookingApi, authApi, ticketApi, routeRequestApi } from '../../services/api';
import { useAuthStore } from '../../stores/authStore';
import { Booking, Payment, CancellationRecord, RouteRequest, PassengerStats, RefundPreview } from '../../types';
import { Calendar, Ticket, User as UserIcon, Download, XCircle, Search, Route, Award, RefreshCw } from 'lucide-react';

export function PassengerDashboard() {
  const { user, setAuth, accessToken, refreshToken } = useAuthStore();
  const location = useLocation();
  const [tab, setTab] = useState<'bookings' | 'payments' | 'cancellations' | 'requests' | 'profile'>('bookings');

  useEffect(() => {
    if (location.pathname.endsWith('/profile')) setTab('profile');
    else if (location.pathname.endsWith('/payments')) setTab('payments');
    else if (location.pathname.endsWith('/cancellations')) setTab('cancellations');
    else if (location.pathname.endsWith('/requests')) setTab('requests');
    else if (location.pathname.endsWith('/bookings')) setTab('bookings');
  }, [location.pathname]);
  const [bookings, setBookings] = useState<Booking[]>([]);
  const [payments, setPayments] = useState<Payment[]>([]);
  const [cancels, setCancels] = useState<CancellationRecord[]>([]);
  const [routeReqs, setRouteReqs] = useState<RouteRequest[]>([]);
  const [stats, setStats] = useState<PassengerStats | null>(null);
  const [loading, setLoading] = useState(true);
  const [cancelTarget, setCancelTarget] = useState<Booking | null>(null);
  const [refundPreview, setRefundPreview] = useState<RefundPreview | null>(null);
  const [cancelReason, setCancelReason] = useState('');
  const [reschedTarget, setReschedTarget] = useState<Booking | null>(null);
  const [reschedDate, setReschedDate] = useState('');
  const [msg, setMsg] = useState('');
  const [err, setErr] = useState('');

  const [profile, setProfile] = useState({
    fullName: user?.fullName || '',
    phone: user?.phone || '',
    email: user?.email || '',
  });

  const loadAll = async () => {
    setLoading(true);
    try {
      const [bRes, pRes, cRes, rRes, sRes] = await Promise.all([
        bookingApi.myBookings(),
        bookingApi.myPayments(),
        bookingApi.myCancellations(),
        routeRequestApi.myRequests(),
        bookingApi.myStats(),
      ]);
      setBookings(bRes.data);
      setPayments(pRes.data);
      setCancels(cRes.data);
      setRouteReqs(rRes.data);
      setStats(sRes.data);
    } catch {}
    setLoading(false);
  };

  const openCancelModal = async (bk: Booking) => {
    setCancelTarget(bk);
    setRefundPreview(null);
    try {
      const res = await bookingApi.refundPreview(bk.bookingId);
      setRefundPreview(res.data);
    } catch {}
  };

  const confirmReschedule = async () => {
    if (!reschedTarget || !reschedDate) return;
    setErr('');
    setMsg('');
    try {
      await bookingApi.reschedule(reschedTarget.bookingId, reschedDate, reschedTarget.seatNumbers);
      setMsg(`Booking ${reschedTarget.bookingId} rescheduled to ${reschedDate}.`);
      setReschedTarget(null);
      setReschedDate('');
      loadAll();
    } catch (e: any) {
      setErr(e.response?.data?.error || 'Rescheduling not permitted.');
      setReschedTarget(null);
    }
  };

  useEffect(() => { loadAll(); }, []);

  const handleOpenTicket = async (bookingId: string, mode: 'view' | 'pdf' | 'html' = 'view') => {
    const token = localStorage.getItem('accessToken');
    const url = mode === 'pdf'
      ? ticketApi.pdfUrl(bookingId)
      : mode === 'html'
        ? ticketApi.downloadUrl(bookingId)
        : ticketApi.viewUrl(bookingId);
    const resp = await fetch(url, { headers: { Authorization: `Bearer ${token}` } });
    if (!resp.ok) { alert('Unable to load ticket.'); return; }
    const blob = await resp.blob();
    const blobUrl = URL.createObjectURL(blob);
    if (mode !== 'view') {
      const a = document.createElement('a');
      a.href = blobUrl;
      a.download = `AerolineTicket_${bookingId}.${mode}`;
      a.click();
      setTimeout(() => URL.revokeObjectURL(blobUrl), 5000);
    } else {
      window.open(blobUrl, '_blank');
    }
  };

  const confirmCancel = async () => {
    if (!cancelTarget) return;
    setErr('');
    setMsg('');
    try {
      const res = await bookingApi.cancel(cancelTarget.bookingId, cancelReason || 'Customer request');
      setMsg(`Booking ${cancelTarget.bookingId} cancelled. Refund: ₹${res.data.refundAmount.toFixed(2)}`);
      setCancelTarget(null);
      setCancelReason('');
      loadAll();
    } catch (e: any) {
      setErr(e.response?.data?.error || 'Cancellation not permitted.');
      setCancelTarget(null);
    }
  };

  const handleProfileSave = async (e: React.FormEvent) => {
    e.preventDefault();
    setMsg(''); setErr('');
    try {
      await authApi.updateProfile(profile);
      if (user && accessToken && refreshToken) {
        setAuth({ ...user, ...profile }, accessToken, refreshToken);
      }
      setMsg('Profile updated successfully.');
    } catch {
      setErr('Failed to update profile.');
    }
  };

  const today = new Date().toISOString().split('T')[0];
  const upcomingCount = bookings.filter(b => b.status === 'BOOKED' && b.date >= today).length;

  return (
    <div className="max-w-6xl mx-auto px-4 py-10">
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4 mb-8">
        <div>
          <h1 className="page-title">Passenger Dashboard</h1>
          <p className="text-sm text-slate-500">Welcome back, {user?.fullName}</p>
        </div>
        <Link to="/search" className="btn-primary inline-flex items-center gap-2 self-start">
          <Search className="w-4 h-4" /> Search & Book Bus
        </Link>
      </div>

      {/* Summary & Loyalty Cards */}
      <div className="grid grid-cols-1 sm:grid-cols-4 gap-4 mb-8">
        <div className="card p-5">
          <span className="text-xs text-slate-400 uppercase tracking-wide">Total Bookings</span>
          <div className="text-2xl font-bold text-charcoal mt-1">{stats?.totalBookings ?? bookings.length}</div>
        </div>
        <div className="card p-5">
          <span className="text-xs text-slate-400 uppercase tracking-wide">Upcoming Journeys</span>
          <div className="text-2xl font-bold text-accent mt-1">{stats?.upcomingJourneys ?? upcomingCount}</div>
        </div>
        <div className="card p-5">
          <span className="text-xs text-slate-400 uppercase tracking-wide">Total Spent</span>
          <div className="text-2xl font-bold text-charcoal mt-1">₹{(stats?.totalSpent ?? 0).toFixed(2)}</div>
        </div>
        <div className="card p-5">
          <span className="text-xs text-slate-400 uppercase tracking-wide flex items-center gap-1">
            <Award className="w-3.5 h-3.5 text-amber-500" /> Loyalty Points
          </span>
          <div className="flex items-baseline gap-2 mt-1">
            <span className="text-2xl font-bold text-navy">{stats?.loyaltyPoints ?? 0}</span>
            <span className="badge badge-info">{stats?.loyaltyTier ?? 'Bronze'}</span>
          </div>
        </div>
      </div>

      {msg && <div className="mb-4 p-3 bg-emerald-50 border border-emerald-100 rounded text-emerald-700 text-sm">{msg}</div>}
      {err && <div className="mb-4 p-3 bg-red-50 border border-red-100 rounded text-red-700 text-sm">{err}</div>}

      {/* Tabs */}
      <div className="flex flex-wrap gap-2 border-b border-slate-200 mb-6">
        {([
          ['bookings', 'My Bookings'],
          ['payments', 'Payments'],
          ['cancellations', 'Cancellations'],
          ['requests', 'Route Requests'],
          ['profile', 'Profile'],
        ] as const).map(([key, label]) => (
          <button
            key={key}
            onClick={() => setTab(key)}
            className={`px-4 py-2.5 text-sm font-medium border-b-2 transition-colors
              ${tab === key ? 'border-accent text-accent' : 'border-transparent text-slate-500 hover:text-charcoal'}`}
          >
            {label}
          </button>
        ))}
      </div>

      {/* Tab Content */}
      {loading ? (
        <div className="card p-12 text-center text-slate-400">Loading your records…</div>
      ) : (
        <>
          {tab === 'bookings' && (
            <div className="space-y-4">
              {bookings.length === 0 ? (
                <div className="card p-12 text-center text-slate-500">
                  <Ticket className="w-8 h-8 mx-auto mb-2 text-slate-300" />
                  <p className="font-medium text-charcoal">No bookings yet</p>
                  <p className="text-sm mt-1">Search for a bus to make your first reservation.</p>
                </div>
              ) : (
                bookings.map(bk => (
                  <div key={bk.bookingId} className="card p-5 flex flex-col md:flex-row md:items-center justify-between gap-4">
                    <div>
                      <div className="flex items-center gap-3 mb-1">
                        <span className="font-bold text-navy">{bk.pnr}</span>
                        <span className="text-xs text-slate-400">{bk.bookingId}</span>
                        <span className={`badge ${bk.status === 'BOOKED' ? 'badge-success' : 'badge-danger'}`}>{bk.status}</span>
                      </div>
                      <div className="text-sm text-slate-600 flex flex-wrap gap-x-4 gap-y-1">
                        <span className="flex items-center gap-1"><Calendar className="w-3.5 h-3.5 text-slate-400" /> {bk.date}</span>
                        <span>Bus: <strong>{bk.busId}</strong></span>
                        <span>Seats: <strong>{bk.seatNumbers.join(', ')}</strong></span>
                        <span>Fare: <strong>₹{bk.farePaid.toFixed(2)}</strong></span>
                      </div>
                    </div>
                    <div className="flex flex-wrap gap-2">
                      <button onClick={() => handleOpenTicket(bk.bookingId, 'view')} className="btn-secondary text-xs px-3 py-1.5">
                        View Ticket
                      </button>
                      <button onClick={() => handleOpenTicket(bk.bookingId, 'pdf')} className="btn-secondary text-xs px-3 py-1.5 inline-flex items-center gap-1">
                        <Download className="w-3.5 h-3.5" /> PDF
                      </button>
                      {bk.status === 'BOOKED' && (
                        <>
                          <button onClick={() => { setReschedTarget(bk); setReschedDate(bk.date); }} className="btn-secondary text-xs px-3 py-1.5 inline-flex items-center gap-1">
                            <RefreshCw className="w-3.5 h-3.5" /> Reschedule
                          </button>
                          <button onClick={() => openCancelModal(bk)} className="btn-danger text-xs px-3 py-1.5 inline-flex items-center gap-1">
                            <XCircle className="w-3.5 h-3.5" /> Cancel
                          </button>
                        </>
                      )}
                    </div>
                  </div>
                ))
              )}
            </div>
          )}

          {tab === 'payments' && (
            <div className="card overflow-x-auto">
              <table className="w-full text-sm text-left">
                <thead className="bg-slate-50 border-b border-slate-100 text-xs uppercase text-slate-500">
                  <tr>
                    <th className="px-4 py-3">Payment Ref</th>
                    <th className="px-4 py-3">Booking ID</th>
                    <th className="px-4 py-3">Method</th>
                    <th className="px-4 py-3">Amount</th>
                    <th className="px-4 py-3">Status</th>
                    <th className="px-4 py-3">Date</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100">
                  {payments.length === 0 ? (
                    <tr><td colSpan={6} className="px-4 py-8 text-center text-slate-400">No payment records found.</td></tr>
                  ) : payments.map(p => (
                    <tr key={p.paymentRef}>
                      <td className="px-4 py-3 font-medium">{p.paymentRef}</td>
                      <td className="px-4 py-3">{p.bookingId}</td>
                      <td className="px-4 py-3">{p.method}</td>
                      <td className="px-4 py-3">₹{p.amount.toFixed(2)}</td>
                      <td className="px-4 py-3"><span className={`badge ${p.status === 'SUCCESSFUL' ? 'badge-success' : 'badge-warning'}`}>{p.status}</span></td>
                      <td className="px-4 py-3 text-slate-500">{p.timestamp}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}

          {tab === 'cancellations' && (
            <div className="card overflow-x-auto">
              <table className="w-full text-sm text-left">
                <thead className="bg-slate-50 border-b border-slate-100 text-xs uppercase text-slate-500">
                  <tr>
                    <th className="px-4 py-3">Cancel Ref</th>
                    <th className="px-4 py-3">Booking ID</th>
                    <th className="px-4 py-3">Original Fare</th>
                    <th className="px-4 py-3">Refund Amount</th>
                    <th className="px-4 py-3">Status</th>
                    <th className="px-4 py-3">Reason</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100">
                  {cancels.length === 0 ? (
                    <tr><td colSpan={6} className="px-4 py-8 text-center text-slate-400">No cancellations recorded.</td></tr>
                  ) : cancels.map(c => (
                    <tr key={c.cancelRef}>
                      <td className="px-4 py-3 font-medium">{c.cancelRef}</td>
                      <td className="px-4 py-3">{c.bookingId}</td>
                      <td className="px-4 py-3">₹{c.originalFare.toFixed(2)}</td>
                      <td className="px-4 py-3 font-semibold text-emerald-700">₹{c.refundAmount.toFixed(2)}</td>
                      <td className="px-4 py-3"><span className="badge badge-info">{c.refundStatus}</span></td>
                      <td className="px-4 py-3 text-slate-500">{c.reason}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}

          {tab === 'requests' && (
            <div className="card p-6">
              <div className="flex justify-between items-center mb-4">
                <h3 className="font-semibold text-charcoal flex items-center gap-2"><Route className="w-4 h-4 text-accent" /> My Route Requests</h3>
                <Link to="/contact" className="btn-secondary text-xs px-3 py-1.5">New Request</Link>
              </div>
              {routeReqs.length === 0 ? (
                <p className="text-sm text-slate-400">No route requests submitted.</p>
              ) : (
                <div className="space-y-3">
                  {routeReqs.map(r => (
                    <div key={r.requestId} className="border border-slate-100 rounded p-4 text-sm">
                      <div className="flex justify-between items-center mb-1">
                        <span className="font-semibold">{r.source} to {r.destination}</span>
                        <span className="badge badge-neutral">{r.status}</span>
                      </div>
                      <p className="text-slate-500 text-xs">Preferred Time: {r.preferredTime || 'Any'} · {r.timestamp}</p>
                      {r.adminReply && <p className="mt-2 text-xs bg-slate-50 p-2 rounded">Admin Reply: {r.adminReply}</p>}
                    </div>
                  ))}
                </div>
              )}
            </div>
          )}

          {tab === 'profile' && (
            <div className="card p-6 max-w-lg">
              <h3 className="font-semibold text-charcoal mb-4 flex items-center gap-2"><UserIcon className="w-4 h-4 text-accent" /> Profile Settings</h3>
              <form onSubmit={handleProfileSave} className="space-y-4">
                <div>
                  <label className="label">Username</label>
                  <input className="input-field bg-slate-50" value={user?.username || ''} disabled />
                </div>
                <div>
                  <label className="label">Full Name</label>
                  <input className="input-field" value={profile.fullName} onChange={e => setProfile({ ...profile, fullName: e.target.value })} />
                </div>
                <div>
                  <label className="label">Phone</label>
                  <input className="input-field" value={profile.phone} onChange={e => setProfile({ ...profile, phone: e.target.value })} />
                </div>
                <div>
                  <label className="label">Email</label>
                  <input className="input-field" value={profile.email} onChange={e => setProfile({ ...profile, email: e.target.value })} />
                </div>
                <button type="submit" className="btn-primary">Save Changes</button>
              </form>
            </div>
          )}
        </>
      )}

      {/* Cancel Confirmation Modal */}
      {cancelTarget && (
        <div className="fixed inset-0 bg-black/40 flex items-center justify-center p-4 z-50">
          <div className="card max-w-md w-full p-6">
            <h3 className="text-lg font-bold text-charcoal mb-2">Confirm Cancellation</h3>
            {refundPreview && !refundPreview.allowed ? (
              <div className="p-3 bg-red-50 border border-red-100 rounded text-red-700 text-sm mb-4">
                {refundPreview.reason}
              </div>
            ) : (
              <p className="text-sm text-slate-600 mb-4">
                Cancel booking <strong>{cancelTarget.pnr}</strong> ({cancelTarget.bookingId})?
                {refundPreview ? (
                  <> Under the tiered refund policy, <strong>{refundPreview.refundPercent}%</strong> of the fare (<strong>₹{refundPreview.refundAmount.toFixed(2)}</strong>) will be refunded.</>
                ) : (
                  <> Calculating eligible tiered refund…</>
                )}
              </p>
            )}
            <div className="mb-4">
              <label className="label">Reason (optional)</label>
              <input className="input-field" value={cancelReason} onChange={e => setCancelReason(e.target.value)} placeholder="e.g. Change of plans" />
            </div>
            <div className="flex justify-end gap-3">
              <button className="btn-secondary" onClick={() => setCancelTarget(null)}>Keep Booking</button>
              <button className="btn-danger" disabled={refundPreview ? !refundPreview.allowed : false} onClick={confirmCancel}>Confirm Cancel</button>
            </div>
          </div>
        </div>
      )}

      {/* Reschedule Modal */}
      {reschedTarget && (
        <div className="fixed inset-0 bg-black/40 flex items-center justify-center p-4 z-50">
          <div className="card max-w-md w-full p-6">
            <h3 className="text-lg font-bold text-charcoal mb-2">Reschedule Booking</h3>
            <p className="text-sm text-slate-600 mb-4">
              Select a new journey date for <strong>{reschedTarget.pnr}</strong> (Seats: {reschedTarget.seatNumbers.join(', ')}). Rescheduling is allowed up to 4 hours before departure and up to 60 days ahead.
            </p>
            <div className="mb-4">
              <label className="label" htmlFor="resched-date">New Journey Date</label>
              <input id="resched-date" type="date" className="input-field"
                min={new Date().toISOString().split('T')[0]}
                value={reschedDate} onChange={e => setReschedDate(e.target.value)} />
            </div>
            <div className="flex justify-end gap-3">
              <button className="btn-secondary" onClick={() => setReschedTarget(null)}>Cancel</button>
              <button className="btn-primary" onClick={confirmReschedule}>Confirm Reschedule</button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
}
