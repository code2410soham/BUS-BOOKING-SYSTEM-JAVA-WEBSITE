import React, { useState, useEffect } from 'react';
import { adminApi } from '../../services/api';
import { BusUtilityRow } from '../../types';
import { Search, RefreshCw } from 'lucide-react';

export function AdminBusUtilityPage() {
  const [rows, setRows] = useState<BusUtilityRow[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [query, setQuery] = useState('');
  const [sortBy, setSortBy] = useState<'revenue' | 'utilization' | 'bookings'>('revenue');
  const [page, setPage] = useState(1);
  const pageSize = 12;

  const load = () => {
    setLoading(true);
    setError('');
    adminApi.busUtilityReport()
      .then(r => setRows(r.data))
      .catch(() => setError('Failed to load bus utility report.'))
      .finally(() => setLoading(false));
  };

  useEffect(() => { load(); }, []);

  const filtered = rows
    .filter(r => {
      const q = query.trim().toLowerCase();
      return !q ||
        r.busId.toLowerCase().includes(q) ||
        r.busName.toLowerCase().includes(q) ||
        r.route.toLowerCase().includes(q);
    })
    .sort((a, b) => {
      if (sortBy === 'utilization') return b.utilizationPct - a.utilizationPct;
      if (sortBy === 'bookings') return b.confirmedBookings - a.confirmedBookings;
      return b.grossRevenue - a.grossRevenue;
    });

  const totalPages = Math.max(1, Math.ceil(filtered.length / pageSize));
  const paged = filtered.slice((page - 1) * pageSize, page * pageSize);

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h2 className="page-title">Bus-Wise Booking &amp; Utility Report</h2>
          <p className="text-sm text-slate-500 mt-1">
            Seat utilization, confirmed vs cancelled bookings, and revenue contribution per bus schedule.
          </p>
        </div>
        <button onClick={load} className="btn-secondary text-xs inline-flex items-center gap-1.5">
          <RefreshCw className="w-3.5 h-3.5" /> Refresh
        </button>
      </div>

      {error && <div className="p-3 bg-red-50 border border-red-200 text-red-700 rounded text-sm">{error}</div>}

      <div className="card p-4 flex flex-col sm:flex-row gap-3 justify-between">
        <div className="relative flex-1 max-w-md">
          <Search className="w-4 h-4 text-slate-400 absolute left-3 top-1/2 -translate-y-1/2" />
          <input
            className="input-field pl-9"
            placeholder="Search Bus ID, name, or route…"
            value={query}
            onChange={e => { setQuery(e.target.value); setPage(1); }}
          />
        </div>
        <select
          className="input-field max-w-[200px]"
          value={sortBy}
          onChange={e => setSortBy(e.target.value as any)}
        >
          <option value="revenue">Sort by Gross Revenue</option>
          <option value="utilization">Sort by Utilization %</option>
          <option value="bookings">Sort by Confirmed Bookings</option>
        </select>
      </div>

      <div className="card overflow-x-auto">
        <table className="w-full text-sm text-left">
          <thead className="bg-slate-50 border-b border-slate-100 text-xs uppercase text-slate-500">
            <tr>
              <th className="px-4 py-3">Bus</th>
              <th className="px-4 py-3">Route</th>
              <th className="px-4 py-3">Status</th>
              <th className="px-4 py-3">Confirmed / Cancelled</th>
              <th className="px-4 py-3">Seats Booked</th>
              <th className="px-4 py-3">Utilization</th>
              <th className="px-4 py-3">Gross Revenue</th>
            </tr>
          </thead>
          <tbody className="divide-y divide-slate-100">
            {loading ? (
              <tr><td colSpan={7} className="px-4 py-8 text-center text-slate-400">Loading report…</td></tr>
            ) : paged.length === 0 ? (
              <tr><td colSpan={7} className="px-4 py-8 text-center text-slate-400">No bus utility data found.</td></tr>
            ) : paged.map(r => (
              <tr key={r.busId}>
                <td className="px-4 py-3">
                  <div className="font-semibold text-navy">{r.busId}</div>
                  <div className="text-xs text-slate-500">{r.busName} ({r.busType})</div>
                </td>
                <td className="px-4 py-3">{r.route}</td>
                <td className="px-4 py-3">
                  <span className={`badge ${r.status === 'ACTIVE' ? 'badge-success' : 'badge-danger'}`}>{r.status}</span>
                </td>
                <td className="px-4 py-3">
                  <span className="text-emerald-700 font-medium">{r.confirmedBookings}</span>
                  {' / '}
                  <span className="text-red-600">{r.cancelledBookings}</span>
                </td>
                <td className="px-4 py-3">{r.seatsBooked} <span className="text-xs text-slate-400">/ {r.totalSeats} cap</span></td>
                <td className="px-4 py-3 min-w-[140px]">
                  <div className="flex items-center gap-2">
                    <div className="flex-1 h-2 bg-slate-100 rounded-full overflow-hidden">
                      <div className="h-full bg-accent rounded-full" style={{ width: `${Math.min(100, r.utilizationPct)}%` }} />
                    </div>
                    <span className="text-xs font-medium w-12 text-right">{r.utilizationPct.toFixed(1)}%</span>
                  </div>
                </td>
                <td className="px-4 py-3 font-semibold text-charcoal">₹{r.grossRevenue.toFixed(2)}</td>
              </tr>
            ))}
          </tbody>
        </table>
        <div className="px-4 py-3 border-t border-slate-100 flex items-center justify-between text-xs text-slate-500">
          <span>Page {page} of {totalPages} ({filtered.length} buses)</span>
          <div className="flex gap-2">
            <button disabled={page <= 1} onClick={() => setPage(p => p - 1)} className="btn-secondary px-3 py-1 text-xs">Prev</button>
            <button disabled={page >= totalPages} onClick={() => setPage(p => p + 1)} className="btn-secondary px-3 py-1 text-xs">Next</button>
          </div>
        </div>
      </div>
    </div>
  );
}
