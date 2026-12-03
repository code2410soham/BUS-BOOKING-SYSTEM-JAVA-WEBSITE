import React, { useState, useEffect } from 'react';
import { bookingApi } from '../../services/api';
import { Booking, PassengerStats, Payment } from '../../types';
import { Award, CreditCard, RefreshCw } from 'lucide-react';

export function CustomerStatsPage() {
  const [stats, setStats] = useState<PassengerStats | null>(null);
  const [bookings, setBookings] = useState<Booking[]>([]);
  const [payments, setPayments] = useState<Payment[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  const load = () => {
    setLoading(true);
    setError('');
    Promise.all([
      bookingApi.myStats(),
      bookingApi.myBookings(),
      bookingApi.myPayments(),
    ])
      .then(([sRes, bRes, pRes]) => {
        setStats(sRes.data);
        setBookings(bRes.data);
        setPayments(pRes.data);
      })
      .catch(() => setError('Failed to load travel statistics and loyalty points.'))
      .finally(() => setLoading(false));
  };

  useEffect(() => { load(); }, []);

  const pts = stats?.loyaltyPoints ?? 0;
  const nextTier = pts >= 500 ? { name: 'Platinum (Max)', target: 500 } :
    pts >= 200 ? { name: 'Platinum', target: 500 } :
    pts >= 50 ? { name: 'Gold', target: 200 } :
    { name: 'Silver', target: 50 };
  const progressPct = Math.min(100, Math.round((pts / nextTier.target) * 100));

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h2 className="page-title">My Travel Stats &amp; Loyalty Points</h2>
          <p className="text-sm text-slate-500 mt-1">
            Earned automatically from confirmed, paid journeys. Cancelled or unpaid bookings do not accrue points.
          </p>
        </div>
        <button onClick={load} className="btn-secondary text-xs inline-flex items-center gap-1.5">
          <RefreshCw className="w-3.5 h-3.5" /> Refresh
        </button>
      </div>

      {error && <div className="p-3 bg-red-50 border border-red-200 text-red-700 rounded-lg text-sm">{error}</div>}

      {loading || !stats ? (
        <div className="card p-12 text-center text-slate-400">Loading travel statistics…</div>
      ) : (
        <>
          {/* KPIs */}
          <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4">
            <div className="card p-5">
              <span className="text-xs text-slate-400 uppercase">Total Bookings</span>
              <div className="text-2xl font-bold text-charcoal mt-1">{stats.totalBookings}</div>
              <div className="text-xs text-slate-500 mt-1">
                {stats.upcomingJourneys} upcoming · {stats.completedJourneys} completed · {stats.cancelledBookings} cancelled
              </div>
            </div>
            <div className="card p-5">
              <span className="text-xs text-slate-400 uppercase">Paid Travel Spend</span>
              <div className="text-2xl font-bold text-navy mt-1">₹{stats.totalSpent.toFixed(2)}</div>
            </div>
            <div className="card p-5">
              <span className="text-xs text-slate-400 uppercase flex items-center gap-1">
                <Award className="w-3.5 h-3.5 text-amber-500" /> Loyalty Points
              </span>
              <div className="flex items-baseline gap-2 mt-1">
                <span className="text-2xl font-bold text-navy">{stats.loyaltyPoints}</span>
                <span className="badge badge-info">{stats.loyaltyTier}</span>
              </div>
            </div>
            <div className="card p-5">
              <span className="text-xs text-slate-400 uppercase">Next Tier Progress</span>
              <div className="text-sm font-semibold text-charcoal mt-1">{nextTier.name}</div>
              <div className="w-full h-2 bg-slate-100 rounded-full overflow-hidden mt-2">
                <div className="h-full bg-accent rounded-full" style={{ width: `${progressPct}%` }} />
              </div>
              <div className="text-[11px] text-slate-400 mt-1">{pts} / {nextTier.target} pts</div>
            </div>
          </div>

          {/* Loyalty Rules */}
          <div className="card p-5 bg-slate-50/70">
            <div className="text-xs font-semibold uppercase tracking-wide text-slate-500 mb-2">
              Loyalty Points Rules
            </div>
            <div className="grid grid-cols-1 sm:grid-cols-4 gap-3 text-xs text-slate-600">
              <div><strong>Earn Rate:</strong> 1 point per ₹100 on confirmed paid bookings.</div>
              <div><strong>Silver:</strong> 50+ points</div>
              <div><strong>Gold:</strong> 200+ points</div>
              <div><strong>Platinum:</strong> 500+ points</div>
            </div>
          </div>

          {/* Points & Payment Transaction History */}
          <div className="card p-6 overflow-x-auto space-y-4">
            <div className="flex items-center gap-2 font-semibold text-charcoal">
              <CreditCard className="w-4 h-4 text-accent" />
              <span>Payment &amp; Points Transaction History ({payments.length})</span>
            </div>
            <table className="w-full text-sm text-left">
              <thead className="bg-slate-50 border-b border-slate-100 text-xs uppercase text-slate-500">
                <tr>
                  <th className="px-4 py-2.5">Payment Ref</th>
                  <th className="px-4 py-2.5">Booking ID</th>
                  <th className="px-4 py-2.5">Method</th>
                  <th className="px-4 py-2.5">Amount</th>
                  <th className="px-4 py-2.5">Points Earned</th>
                  <th className="px-4 py-2.5">Status</th>
                  <th className="px-4 py-2.5">Notes</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100">
                {payments.length === 0 ? (
                  <tr><td colSpan={7} className="px-4 py-6 text-center text-slate-400">No payment transactions recorded.</td></tr>
                ) : payments.map(p => {
                  const bk = bookings.find(b => b.bookingId === p.bookingId);
                  const eligible = bk && bk.status === 'BOOKED' && p.status !== 'PENDING' && p.status !== 'FAILED' && p.status !== 'REFUNDED';
                  const earned = eligible ? Math.floor(p.amount / 100) : 0;
                  return (
                    <tr key={p.paymentRef}>
                      <td className="px-4 py-2.5 font-mono text-xs font-medium text-navy">{p.paymentRef}</td>
                      <td className="px-4 py-2.5">{p.bookingId}</td>
                      <td className="px-4 py-2.5">{p.method}</td>
                      <td className="px-4 py-2.5 font-medium">₹{p.amount.toFixed(2)}</td>
                      <td className="px-4 py-2.5">
                        {earned > 0 ? <span className="text-emerald-700 font-semibold">+{earned} pts</span> : <span className="text-slate-400">0</span>}
                      </td>
                      <td className="px-4 py-2.5">
                        <span className={`badge ${
                          p.status === 'SUCCESSFUL' ? 'badge-success' :
                          p.status === 'REFUNDED' ? 'badge-warning' : 'badge-neutral'
                        }`}>{p.status}</span>
                      </td>
                      <td className="px-4 py-2.5 text-xs text-slate-500">{p.notes || '—'}</td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </div>
        </>
      )}
    </div>
  );
}
