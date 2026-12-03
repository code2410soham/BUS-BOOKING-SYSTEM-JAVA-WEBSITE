import React, { useState, useEffect } from 'react';
import { adminApi } from '../../services/api';
import { MonthlyRevenueRow } from '../../types';
import { RefreshCw } from 'lucide-react';

export function AdminMonthlyRevenuePage() {
  const [rows, setRows] = useState<MonthlyRevenueRow[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [yearFilter, setYearFilter] = useState('ALL');

  const load = () => {
    setLoading(true);
    setError('');
    adminApi.monthlyRevenue()
      .then(r => setRows(r.data))
      .catch(() => setError('Failed to load monthly revenue breakdown.'))
      .finally(() => setLoading(false));
  };

  useEffect(() => { load(); }, []);

  const years = Array.from(new Set(rows.map(r => r.month.slice(0, 4)).filter(y => /^\d{4}$/.test(y)))).sort().reverse();
  const filtered = rows.filter(r => yearFilter === 'ALL' || r.month.startsWith(yearFilter));
  const maxNet = Math.max(1, ...filtered.map(r => r.netRevenue));

  const totalGross = filtered.reduce((s, r) => s + r.grossRevenue, 0);
  const totalRefunds = filtered.reduce((s, r) => s + r.refundsIssued, 0);
  const totalNet = filtered.reduce((s, r) => s + r.netRevenue, 0);

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h2 className="page-title">Monthly Revenue Breakdown</h2>
          <p className="text-sm text-slate-500 mt-1">
            Month-by-month gross ticket sales, cancellation refunds, retained fees, and net revenue.
          </p>
        </div>
        <div className="flex items-center gap-2">
          <select
            className="input-field w-36 py-2 text-xs"
            value={yearFilter}
            onChange={e => setYearFilter(e.target.value)}
          >
            <option value="ALL">All Years</option>
            {years.map(y => <option key={y} value={y}>{y}</option>)}
          </select>
          <button onClick={load} className="btn-secondary text-xs inline-flex items-center gap-1.5">
            <RefreshCw className="w-3.5 h-3.5" /> Refresh
          </button>
        </div>
      </div>

      {error && <div className="p-3 bg-red-50 border border-red-200 text-red-700 rounded text-sm">{error}</div>}

      <div className="grid grid-cols-1 sm:grid-cols-3 gap-4">
        <div className="card p-5">
          <span className="text-xs text-slate-400 uppercase">Total Gross Sales</span>
          <div className="text-2xl font-bold text-charcoal mt-1">₹{totalGross.toFixed(2)}</div>
        </div>
        <div className="card p-5">
          <span className="text-xs text-slate-400 uppercase">Total Refunds Issued</span>
          <div className="text-2xl font-bold text-red-600 mt-1">₹{totalRefunds.toFixed(2)}</div>
        </div>
        <div className="card p-5">
          <span className="text-xs text-slate-400 uppercase">Total Net Revenue</span>
          <div className="text-2xl font-bold text-navy mt-1">₹{totalNet.toFixed(2)}</div>
        </div>
      </div>

      {/* Visual Bar Breakdown */}
      {!loading && filtered.length > 0 && (
        <div className="card p-6 space-y-3">
          <h3 className="section-title mb-2">Net Revenue Trend</h3>
          {filtered.map(r => {
            const pct = Math.min(100, Math.round((r.netRevenue / maxNet) * 100));
            return (
              <div key={r.month} className="flex items-center gap-4 text-xs">
                <span className="w-20 font-mono font-semibold text-charcoal">{r.month}</span>
                <div className="flex-1 h-3 bg-slate-100 rounded-full overflow-hidden">
                  <div className="h-full bg-navy rounded-full" style={{ width: `${pct}%` }} />
                </div>
                <span className="w-28 text-right font-semibold text-navy">₹{r.netRevenue.toFixed(2)}</span>
              </div>
            );
          })}
        </div>
      )}

      <div className="card overflow-x-auto">
        <table className="w-full text-sm text-left">
          <thead className="bg-slate-50 border-b border-slate-100 text-xs uppercase text-slate-500">
            <tr>
              <th className="px-4 py-3">Month</th>
              <th className="px-4 py-3">Confirmed</th>
              <th className="px-4 py-3">Cancelled</th>
              <th className="px-4 py-3">Gross Revenue</th>
              <th className="px-4 py-3">Refunds Issued</th>
              <th className="px-4 py-3">Penalties Retained</th>
              <th className="px-4 py-3">Net Revenue</th>
            </tr>
          </thead>
          <tbody className="divide-y divide-slate-100">
            {loading ? (
              <tr><td colSpan={7} className="px-4 py-8 text-center text-slate-400">Loading monthly data…</td></tr>
            ) : filtered.length === 0 ? (
              <tr><td colSpan={7} className="px-4 py-8 text-center text-slate-400">No monthly revenue records found.</td></tr>
            ) : filtered.map(r => (
              <tr key={r.month}>
                <td className="px-4 py-3 font-mono font-semibold text-navy">{r.month}</td>
                <td className="px-4 py-3 text-emerald-700 font-medium">{r.confirmedBookings}</td>
                <td className="px-4 py-3 text-red-600">{r.cancelledBookings}</td>
                <td className="px-4 py-3">₹{r.grossRevenue.toFixed(2)}</td>
                <td className="px-4 py-3 text-red-600">₹{r.refundsIssued.toFixed(2)}</td>
                <td className="px-4 py-3 text-slate-600">₹{r.penaltiesRetained.toFixed(2)}</td>
                <td className="px-4 py-3 font-bold text-charcoal">₹{r.netRevenue.toFixed(2)}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </div>
  );
}
