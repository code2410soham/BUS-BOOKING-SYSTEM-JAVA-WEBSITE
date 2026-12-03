import React, { useState, useEffect } from 'react';
import { adminApi, busApi } from '../../services/api';
import { Booking, Bus, CancellationRecord, Payment } from '../../types';
import { Search, RefreshCw } from 'lucide-react';

export function AdminSalesReportPage() {
  const [bookings, setBookings] = useState<Booking[]>([]);
  const [payments, setPayments] = useState<Payment[]>([]);
  const [cancels, setCancels] = useState<CancellationRecord[]>([]);
  const [buses, setBuses] = useState<Record<string, Bus>>({});
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  const [query, setQuery] = useState('');
  const [statusFilter, setStatusFilter] = useState('ALL');
  const [fromDate, setFromDate] = useState('');
  const [toDate, setToDate] = useState('');
  const [page, setPage] = useState(1);
  const pageSize = 15;

  const load = () => {
    setLoading(true);
    setError('');
    Promise.all([
      adminApi.allBookings(),
      adminApi.allPayments(),
      adminApi.allCancellations(),
      busApi.getAll(),
    ])
      .then(([bRes, pRes, cRes, busRes]) => {
        setBookings(bRes.data);
        setPayments(pRes.data);
        setCancels(cRes.data);
        const map: Record<string, Bus> = {};
        for (const b of busRes.data as Bus[]) map[b.busId] = b;
        setBuses(map);
      })
      .catch(() => setError('Failed to load system-wide bookings and sales data.'))
      .finally(() => setLoading(false));
  };

  useEffect(() => { load(); }, []);

  const paymentMap: Record<string, Payment> = {};
  for (const p of payments) paymentMap[p.bookingId] = p;

  const filtered = bookings.filter(bk => {
    const matchStatus = statusFilter === 'ALL' || bk.status === statusFilter;
    const matchFrom = !fromDate || (bk.date && bk.date >= fromDate);
    const matchTo = !toDate || (bk.date && bk.date <= toDate);
    const q = query.trim().toLowerCase();
    const bus = buses[bk.busId];
    const matchQ = !q ||
      bk.bookingId.toLowerCase().includes(q) ||
      bk.pnr.toLowerCase().includes(q) ||
      bk.username.toLowerCase().includes(q) ||
      bk.busId.toLowerCase().includes(q) ||
      (bus && `${bus.source} ${bus.destination} ${bus.busName}`.toLowerCase().includes(q));
    return matchStatus && matchFrom && matchTo && matchQ;
  });

  const confirmedSales = filtered.filter(b => b.status === 'BOOKED').reduce((s, b) => s + b.farePaid, 0);
  const cancelledCount = filtered.filter(b => b.status === 'CANCELLED').length;
  const filteredIds = new Set(filtered.map(b => b.bookingId));
  const totalRefunds = cancels.filter(c => filteredIds.has(c.bookingId)).reduce((s, c) => s + c.refundAmount, 0);
  const totalPenalties = cancels.filter(c => filteredIds.has(c.bookingId)).reduce((s, c) => s + Math.max(0, c.originalFare - c.refundAmount), 0);

  const totalPages = Math.max(1, Math.ceil(filtered.length / pageSize));
  const paged = filtered.slice((page - 1) * pageSize, page * pageSize);

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h2 className="page-title">System-Wide Bookings &amp; Sales Report</h2>
          <p className="text-sm text-slate-500 mt-1">
            Live ledger across all Customer and Operator reservations, payments, and refunds.
          </p>
        </div>
        <button onClick={load} className="btn-secondary text-xs inline-flex items-center gap-1.5">
          <RefreshCw className="w-3.5 h-3.5" /> Refresh
        </button>
      </div>

      {error && <div className="p-3 bg-red-50 border border-red-200 text-red-700 rounded text-sm">{error}</div>}

      {/* Summary KPIs */}
      <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4">
        <div className="card p-5">
          <span className="text-xs text-slate-400 uppercase tracking-wide">Filtered Bookings</span>
          <div className="text-2xl font-bold text-charcoal mt-1">{filtered.length}</div>
          <div className="text-xs text-slate-500 mt-1">{filtered.length - cancelledCount} active · {cancelledCount} cancelled</div>
        </div>
        <div className="card p-5">
          <span className="text-xs text-slate-400 uppercase tracking-wide">Confirmed Gross Sales</span>
          <div className="text-2xl font-bold text-emerald-700 mt-1">₹{confirmedSales.toFixed(2)}</div>
        </div>
        <div className="card p-5">
          <span className="text-xs text-slate-400 uppercase tracking-wide">Refunds Issued</span>
          <div className="text-2xl font-bold text-red-600 mt-1">₹{totalRefunds.toFixed(2)}</div>
        </div>
        <div className="card p-5">
          <span className="text-xs text-slate-400 uppercase tracking-wide">Net Retained Revenue</span>
          <div className="text-2xl font-bold text-navy mt-1">₹{(confirmedSales + totalPenalties).toFixed(2)}</div>
          <div className="text-xs text-slate-500 mt-1">Incl. ₹{totalPenalties.toFixed(2)} cancel fees</div>
        </div>
      </div>

      {/* Filters */}
      <div className="card p-4 grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-5 gap-3">
        <div className="relative lg:col-span-2">
          <Search className="w-4 h-4 text-slate-400 absolute left-3 top-1/2 -translate-y-1/2" />
          <input
            className="input-field pl-9"
            placeholder="Search PNR, Booking ID, User, Bus, Route…"
            value={query}
            onChange={e => { setQuery(e.target.value); setPage(1); }}
          />
        </div>
        <select
          className="input-field"
          value={statusFilter}
          onChange={e => { setStatusFilter(e.target.value); setPage(1); }}
        >
          <option value="ALL">All Statuses</option>
          <option value="BOOKED">BOOKED</option>
          <option value="CANCELLED">CANCELLED</option>
          <option value="PENDING">PENDING</option>
        </select>
        <input
          type="date"
          className="input-field"
          value={fromDate}
          onChange={e => { setFromDate(e.target.value); setPage(1); }}
          title="Journey From Date"
        />
        <input
          type="date"
          className="input-field"
          value={toDate}
          onChange={e => { setToDate(e.target.value); setPage(1); }}
          title="Journey To Date"
        />
      </div>

      {/* Sales Table */}
      <div className="card overflow-x-auto">
        <table className="w-full text-sm text-left">
          <thead className="bg-slate-50 border-b border-slate-100 text-xs uppercase text-slate-500">
            <tr>
              <th className="px-4 py-3">PNR / Booking ID</th>
              <th className="px-4 py-3">Customer</th>
              <th className="px-4 py-3">Bus &amp; Route</th>
              <th className="px-4 py-3">Journey Date</th>
              <th className="px-4 py-3">Seats</th>
              <th className="px-4 py-3">Payment Method</th>
              <th className="px-4 py-3">Fare</th>
              <th className="px-4 py-3">Status</th>
            </tr>
          </thead>
          <tbody className="divide-y divide-slate-100">
            {loading ? (
              <tr><td colSpan={8} className="px-4 py-8 text-center text-slate-400">Loading sales report…</td></tr>
            ) : paged.length === 0 ? (
              <tr><td colSpan={8} className="px-4 py-8 text-center text-slate-400">No bookings match the selected criteria.</td></tr>
            ) : paged.map(bk => {
              const bus = buses[bk.busId];
              const pay = paymentMap[bk.bookingId];
              return (
                <tr key={bk.bookingId}>
                  <td className="px-4 py-3">
                    <div className="font-semibold text-navy">{bk.pnr}</div>
                    <div className="text-xs text-slate-400">{bk.bookingId}</div>
                  </td>
                  <td className="px-4 py-3">{bk.username}</td>
                  <td className="px-4 py-3">
                    <div className="font-medium">{bk.busId}</div>
                    {bus && <div className="text-xs text-slate-400">{bus.source} → {bus.destination}</div>}
                  </td>
                  <td className="px-4 py-3 text-xs">{bk.date}</td>
                  <td className="px-4 py-3 text-xs">{bk.seatNumbers.join(', ')}</td>
                  <td className="px-4 py-3 text-xs">
                    <div>{pay?.method || '—'}</div>
                    <div className="text-slate-400">{bk.paymentStatus}</div>
                  </td>
                  <td className="px-4 py-3 font-medium">₹{bk.farePaid.toFixed(2)}</td>
                  <td className="px-4 py-3">
                    <span className={`badge ${bk.status === 'BOOKED' ? 'badge-success' : 'badge-danger'}`}>
                      {bk.status}
                    </span>
                  </td>
                </tr>
              );
            })}
          </tbody>
        </table>
        <div className="px-4 py-3 border-t border-slate-100 flex items-center justify-between text-xs text-slate-500">
          <span>Page {page} of {totalPages} ({filtered.length} records)</span>
          <div className="flex gap-2">
            <button disabled={page <= 1} onClick={() => setPage(p => p - 1)} className="btn-secondary px-3 py-1 text-xs">Prev</button>
            <button disabled={page >= totalPages} onClick={() => setPage(p => p + 1)} className="btn-secondary px-3 py-1 text-xs">Next</button>
          </div>
        </div>
      </div>
    </div>
  );
}
