import React, { useState, useEffect } from 'react';
import { Link } from 'react-router-dom';
import { adminApi, busApi } from '../../services/api';
import { AdminDashboard, Booking, Bus, Payment } from '../../types';
import { RefreshCw, ArrowRight } from 'lucide-react';

export function AdminDashboardPage() {
  const [stats, setStats] = useState<AdminDashboard | null>(null);
  const [revenueByBus, setRevenueByBus] = useState<Record<string, number>>({});
  const [buses, setBuses] = useState<Record<string, Bus>>({});
  const [payments, setPayments] = useState<Payment[]>([]);
  const [bookings, setBookings] = useState<Booking[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  const load = () => {
    setLoading(true);
    setError('');
    Promise.all([
      adminApi.dashboard(),
      adminApi.revenueReport(),
      busApi.getAll(),
      adminApi.allPayments(),
      adminApi.allBookings(),
    ])
      .then(([dRes, rRes, bRes, pRes, bkRes]) => {
        setStats(dRes.data);
        setRevenueByBus(rRes.data?.revenueByBus || {});
        const map: Record<string, Bus> = {};
        for (const b of bRes.data as Bus[]) map[b.busId] = b;
        setBuses(map);
        setPayments(pRes.data || []);
        setBookings(bkRes.data || []);
      })
      .catch(() => setError('Failed to load platform analytics.'))
      .finally(() => setLoading(false));
  };

  useEffect(() => { load(); }, []);

  // Payment method distribution from actual payments
  const methodTotals: Record<string, number> = {};
  for (const p of payments) {
    if (p.status !== 'REFUNDED') {
      methodTotals[p.method || 'OTHER'] = (methodTotals[p.method || 'OTHER'] || 0) + p.amount;
    }
  }
  const maxBusRev = Math.max(1, ...Object.values(revenueByBus));
  const sortedBusRev = Object.entries(revenueByBus).sort((a, b) => b[1] - a[1]).slice(0, 6);

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h2 className="page-title">Platform Analytics &amp; Revenue Dashboard</h2>
          <p className="text-sm text-slate-500 mt-1">
            Real-time operational metrics, fleet utilization, and revenue analytics from live records.
          </p>
        </div>
        <button onClick={load} className="btn-secondary text-xs inline-flex items-center gap-1.5">
          <RefreshCw className="w-3.5 h-3.5" /> Refresh
        </button>
      </div>

      {error && <div className="p-3 bg-red-50 border border-red-200 text-red-700 rounded text-sm">{error}</div>}

      {loading || !stats ? (
        <div className="card p-12 text-center text-slate-400">Loading platform metrics…</div>
      ) : (
        <>
          {/* KPI Grid */}
          <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4">
            <MetricCard label="Registered Users" value={stats.totalUsers} sub="Customers, Operators & Admins" />
            <MetricCard
              label="Fleet (Active / Total)"
              value={`${stats.activeBuses} / ${stats.totalBuses}`}
              sub={`${stats.inactiveBuses} inactive/other`}
            />
            <MetricCard
              label="Confirmed Bookings"
              value={stats.confirmedBookings}
              sub={`${stats.cancelledBookings} cancelled · ${stats.totalBookings} total`}
            />
            <MetricCard
              label="Gross Revenue"
              value={`₹${stats.grossRevenue.toFixed(2)}`}
              sub={`Net: ₹${stats.netRevenue.toFixed(2)} (incl. ₹${stats.cancelPenalties.toFixed(2)} fees)`}
            />
          </div>

          <div className="grid grid-cols-1 lg:grid-cols-2 gap-6">
            {/* Revenue by Bus */}
            <div className="card p-6 space-y-4">
              <div className="flex items-center justify-between">
                <h3 className="section-title">Top Revenue by Bus</h3>
                <Link to="/admin/reports/bus-utility" className="text-xs text-accent hover:underline inline-flex items-center gap-1">
                  Full Utility Report <ArrowRight className="w-3 h-3" />
                </Link>
              </div>
              {sortedBusRev.length === 0 ? (
                <p className="text-sm text-slate-400 py-6 text-center">No confirmed revenue recorded yet.</p>
              ) : (
                <div className="space-y-3">
                  {sortedBusRev.map(([busId, amt]) => {
                    const bus = buses[busId];
                    const pct = Math.min(100, Math.round((amt / maxBusRev) * 100));
                    return (
                      <div key={busId} className="space-y-1">
                        <div className="flex items-center justify-between text-xs">
                          <span className="font-medium text-charcoal">
                            {busId} {bus ? `(${bus.source} → ${bus.destination})` : ''}
                          </span>
                          <span className="font-semibold text-navy">₹{amt.toFixed(2)}</span>
                        </div>
                        <div className="w-full h-2 bg-slate-100 rounded-full overflow-hidden">
                          <div className="h-full bg-accent rounded-full" style={{ width: `${pct}%` }} />
                        </div>
                      </div>
                    );
                  })}
                </div>
              )}
            </div>

            {/* Payment Method & Booking Status Breakdown */}
            <div className="card p-6 space-y-5">
              <div className="flex items-center justify-between">
                <h3 className="section-title">Payment &amp; Booking Breakdown</h3>
                <Link to="/admin/reports/monthly" className="text-xs text-accent hover:underline inline-flex items-center gap-1">
                  Monthly Revenue <ArrowRight className="w-3 h-3" />
                </Link>
              </div>

              <div className="grid grid-cols-3 gap-3 text-center">
                <div className="p-3 bg-emerald-50 rounded-lg border border-emerald-100">
                  <div className="text-lg font-bold text-emerald-700">{stats.confirmedBookings}</div>
                  <div className="text-xs text-emerald-600">Confirmed</div>
                </div>
                <div className="p-3 bg-red-50 rounded-lg border border-red-100">
                  <div className="text-lg font-bold text-red-700">{stats.cancelledBookings}</div>
                  <div className="text-xs text-red-600">Cancelled</div>
                </div>
                <div className="p-3 bg-slate-50 rounded-lg border border-slate-200">
                  <div className="text-lg font-bold text-charcoal">{stats.totalPayments}</div>
                  <div className="text-xs text-slate-500">Payments</div>
                </div>
              </div>

              <div>
                <div className="text-xs font-semibold uppercase text-slate-400 mb-2">Active Payment Channels</div>
                {Object.keys(methodTotals).length === 0 ? (
                  <p className="text-sm text-slate-400">No active payment records.</p>
                ) : (
                  <div className="space-y-2">
                    {Object.entries(methodTotals).map(([method, amt]) => (
                      <div key={method} className="flex items-center justify-between text-sm py-1.5 border-b border-slate-100 last:border-0">
                        <span className="font-medium text-charcoal">{method}</span>
                        <span className="font-semibold text-navy">₹{amt.toFixed(2)}</span>
                      </div>
                    ))}
                  </div>
                )}
              </div>
            </div>
          </div>

          {/* Recent Bookings Snapshot */}
          <div className="card p-6">
            <div className="flex items-center justify-between mb-4">
              <h3 className="section-title">Latest Reservations</h3>
              <Link to="/admin/reports/sales" className="text-xs text-accent hover:underline inline-flex items-center gap-1">
                Sales Report <ArrowRight className="w-3 h-3" />
              </Link>
            </div>
            <div className="overflow-x-auto">
              <table className="w-full text-sm text-left">
                <thead className="bg-slate-50 border-b border-slate-100 text-xs uppercase text-slate-500">
                  <tr>
                    <th className="px-4 py-2">PNR</th>
                    <th className="px-4 py-2">User</th>
                    <th className="px-4 py-2">Bus</th>
                    <th className="px-4 py-2">Date</th>
                    <th className="px-4 py-2">Fare</th>
                    <th className="px-4 py-2">Status</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100">
                  {bookings.slice(-5).reverse().map(bk => (
                    <tr key={bk.bookingId}>
                      <td className="px-4 py-2 font-mono text-xs font-semibold text-navy">{bk.pnr}</td>
                      <td className="px-4 py-2">{bk.username}</td>
                      <td className="px-4 py-2">{bk.busId}</td>
                      <td className="px-4 py-2 text-xs">{bk.date}</td>
                      <td className="px-4 py-2">₹{bk.farePaid.toFixed(2)}</td>
                      <td className="px-4 py-2">
                        <span className={`badge ${bk.status === 'BOOKED' ? 'badge-success' : 'badge-danger'}`}>{bk.status}</span>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </div>
        </>
      )}
    </div>
  );
}

function MetricCard({ label, value, sub }: { label: string; value: string | number; sub?: string }) {
  return (
    <div className="card p-5">
      <span className="text-xs text-slate-400 uppercase tracking-wide">{label}</span>
      <div className="text-2xl font-bold text-charcoal mt-1">{value}</div>
      {sub && <div className="text-xs text-slate-500 mt-1">{sub}</div>}
    </div>
  );
}
