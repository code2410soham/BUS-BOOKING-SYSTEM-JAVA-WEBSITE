import React, { useState, useEffect } from 'react';
import { Link } from 'react-router-dom';
import { busApi } from '../../services/api';
import { Bus } from '../../types';
import { Search, PlusCircle, Edit3, PowerOff, RefreshCw } from 'lucide-react';

export function AdminBusesPage() {
  const [buses, setBuses] = useState<Bus[]>([]);
  const [bookingCounts, setBookingCounts] = useState<Record<string, number>>({});
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [query, setQuery] = useState('');
  const [statusFilter, setStatusFilter] = useState('ALL');
  const [typeFilter, setTypeFilter] = useState('ALL');
  const [page, setPage] = useState(1);
  const pageSize = 10;

  const loadBuses = () => {
    setLoading(true);
    setError('');
    Promise.all([busApi.getAll(), busApi.bookingCounts().catch(() => ({ data: {} }))])
      .then(([bRes, cRes]) => {
        setBuses(bRes.data);
        setBookingCounts(cRes.data || {});
      })
      .catch(() => setError('Failed to load fleet buses.'))
      .finally(() => setLoading(false));
  };

  useEffect(() => { loadBuses(); }, []);

  const busTypes = Array.from(new Set(buses.map(b => b.busType))).sort();

  const filtered = buses.filter(b => {
    const matchStatus = statusFilter === 'ALL' || b.status === statusFilter;
    const matchType = typeFilter === 'ALL' || b.busType === typeFilter;
    const q = query.trim().toLowerCase();
    const matchQ = !q ||
      b.busId.toLowerCase().includes(q) ||
      b.busName.toLowerCase().includes(q) ||
      b.source.toLowerCase().includes(q) ||
      b.destination.toLowerCase().includes(q);
    return matchStatus && matchType && matchQ;
  });

  const totalPages = Math.max(1, Math.ceil(filtered.length / pageSize));
  const paged = filtered.slice((page - 1) * pageSize, page * pageSize);

  const badgeClass = (status: string) => {
    if (status === 'ACTIVE') return 'badge-success';
    if (status === 'DELAYED') return 'badge-warning';
    if (status === 'INACTIVE' || status === 'CANCELLED') return 'badge-danger';
    return 'badge-neutral';
  };

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h2 className="page-title">View All Fleet Buses</h2>
          <p className="text-sm text-slate-500 mt-1">
            Complete fleet inventory ({buses.length} total · {buses.filter(b => b.status === 'ACTIVE').length} active).
          </p>
        </div>
        <div className="flex items-center gap-2">
          <button onClick={loadBuses} className="btn-secondary inline-flex items-center gap-1.5 text-xs">
            <RefreshCw className="w-3.5 h-3.5" /> Refresh
          </button>
          <Link to="/admin/fleet/add" className="btn-primary inline-flex items-center gap-1.5 text-xs">
            <PlusCircle className="w-4 h-4" /> Add New Bus
          </Link>
        </div>
      </div>

      {error && <div className="p-3 bg-red-50 border border-red-200 text-red-700 rounded text-sm">{error}</div>}

      {/* Filters */}
      <div className="card p-4 flex flex-col sm:flex-row gap-3 justify-between">
        <div className="relative flex-1 max-w-md">
          <Search className="w-4 h-4 text-slate-400 absolute left-3 top-1/2 -translate-y-1/2" />
          <input
            className="input-field pl-9"
            placeholder="Search Bus ID, name, source, destination…"
            value={query}
            onChange={e => { setQuery(e.target.value); setPage(1); }}
          />
        </div>
        <div className="flex flex-wrap gap-2">
          <select
            className="input-field w-40"
            value={statusFilter}
            onChange={e => { setStatusFilter(e.target.value); setPage(1); }}
          >
            <option value="ALL">All Statuses</option>
            <option value="ACTIVE">ACTIVE</option>
            <option value="DELAYED">DELAYED</option>
            <option value="CANCELLED">CANCELLED</option>
            <option value="INACTIVE">INACTIVE</option>
            <option value="COMPLETED">COMPLETED</option>
          </select>
          <select
            className="input-field w-44"
            value={typeFilter}
            onChange={e => { setTypeFilter(e.target.value); setPage(1); }}
          >
            <option value="ALL">All Bus Types</option>
            {busTypes.map(t => <option key={t} value={t}>{t}</option>)}
          </select>
        </div>
      </div>

      {/* Table */}
      <div className="card overflow-x-auto">
        <table className="w-full text-sm text-left">
          <thead className="bg-slate-50 border-b border-slate-100 text-xs uppercase text-slate-500">
            <tr>
              <th className="px-4 py-3">Bus ID</th>
              <th className="px-4 py-3">Name &amp; Type</th>
              <th className="px-4 py-3">Route &amp; Stops</th>
              <th className="px-4 py-3">Schedule</th>
              <th className="px-4 py-3">Fare</th>
              <th className="px-4 py-3">Seats</th>
              <th className="px-4 py-3">Bookings</th>
              <th className="px-4 py-3">Status</th>
              <th className="px-4 py-3">Actions</th>
            </tr>
          </thead>
          <tbody className="divide-y divide-slate-100">
            {loading ? (
              <tr><td colSpan={9} className="px-4 py-8 text-center text-slate-400">Loading fleet…</td></tr>
            ) : paged.length === 0 ? (
              <tr><td colSpan={9} className="px-4 py-8 text-center text-slate-400">No buses match your filters.</td></tr>
            ) : paged.map(b => (
              <tr key={b.busId} className="hover:bg-slate-50/60">
                <td className="px-4 py-3 font-mono text-xs font-semibold text-navy">{b.busId}</td>
                <td className="px-4 py-3">
                  <div className="font-semibold text-charcoal">{b.busName}</div>
                  <div className="text-xs text-slate-400">{b.busType}</div>
                </td>
                <td className="px-4 py-3">
                  <div className="font-medium">{b.source} → {b.destination}</div>
                  {b.stops && <div className="text-xs text-slate-400 truncate max-w-[200px]">Stops: {b.stops}</div>}
                </td>
                <td className="px-4 py-3 text-xs">
                  <div>{b.depTime} – {b.arrTime}</div>
                  <div className="text-slate-400">{b.operationalDays || 'DAILY'}</div>
                </td>
                <td className="px-4 py-3 font-medium">₹{b.fare.toFixed(2)}</td>
                <td className="px-4 py-3">{b.totalSeats}</td>
                <td className="px-4 py-3 text-xs text-slate-600">{bookingCounts[b.busId] || 0}</td>
                <td className="px-4 py-3">
                  <span className={`badge ${badgeClass(b.status)}`}>{b.status}</span>
                </td>
                <td className="px-4 py-3">
                  <div className="flex items-center gap-2">
                    <Link
                      to={`/admin/fleet/edit?busId=${encodeURIComponent(b.busId)}`}
                      className="p-1.5 border border-slate-200 rounded hover:bg-slate-100 text-slate-600"
                      title="Edit Schedule / Status"
                    >
                      <Edit3 className="w-3.5 h-3.5" />
                    </Link>
                    <Link
                      to={`/admin/fleet/deactivate?busId=${encodeURIComponent(b.busId)}`}
                      className="p-1.5 border border-slate-200 rounded hover:bg-red-50 text-red-600"
                      title="Delete / Deactivate"
                    >
                      <PowerOff className="w-3.5 h-3.5" />
                    </Link>
                  </div>
                </td>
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
