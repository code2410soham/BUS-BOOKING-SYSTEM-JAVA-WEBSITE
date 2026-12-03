import React, { useState, useEffect } from 'react';
import { adminApi } from '../../services/api';
import { Booking } from '../../types';
import { Download, Search, FileSpreadsheet, CheckCircle2, AlertCircle } from 'lucide-react';

export function AdminExportCsvPage() {
  const [bookings, setBookings] = useState<Booking[]>([]);
  const [loading, setLoading] = useState(true);
  const [exporting, setExporting] = useState(false);
  const [query, setQuery] = useState('');
  const [statusFilter, setStatusFilter] = useState('ALL');
  const [msg, setMsg] = useState('');
  const [error, setError] = useState('');

  useEffect(() => {
    adminApi.allBookings()
      .then(r => setBookings(r.data))
      .catch(() => setError('Failed to load booking records.'))
      .finally(() => setLoading(false));
  }, []);

  const handleExportCsv = async () => {
    setExporting(true);
    setMsg('');
    setError('');
    try {
      const token = localStorage.getItem('accessToken');
      const resp = await fetch(adminApi.exportBookingsCsv(), {
        headers: { Authorization: `Bearer ${token}` },
      });
      if (!resp.ok) {
        throw new Error(`Export denied or failed (HTTP ${resp.status})`);
      }
      const blob = await resp.blob();
      const url = URL.createObjectURL(blob);
      const a = document.createElement('a');
      a.href = url;
      a.download = `aeroline_bookings_${new Date().toISOString().slice(0, 10)}.csv`;
      a.click();
      setTimeout(() => URL.revokeObjectURL(url), 5000);
      setMsg(`Exported ${bookings.length} booking record(s) with PNR to CSV.`);
    } catch (err: any) {
      setError(err.message || 'CSV export failed.');
    } finally {
      setExporting(false);
    }
  };

  const filtered = bookings.filter(b => {
    const matchStatus = statusFilter === 'ALL' || b.status === statusFilter;
    const q = query.trim().toLowerCase();
    const matchQ = !q ||
      b.bookingId.toLowerCase().includes(q) ||
      b.pnr.toLowerCase().includes(q) ||
      b.username.toLowerCase().includes(q) ||
      b.busId.toLowerCase().includes(q);
    return matchStatus && matchQ;
  });

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h2 className="page-title">Export All Bookings to CSV (with PNR)</h2>
          <p className="text-sm text-slate-500 mt-1">
            Authorized Admin-only export of all booking records including PNR, seat assignments, fare, and payment status.
          </p>
        </div>
        <button
          onClick={handleExportCsv}
          disabled={exporting || loading}
          className="btn-primary inline-flex items-center gap-2 text-sm"
        >
          <Download className="w-4 h-4" />
          {exporting ? 'Generating CSV…' : `Download Full CSV (${bookings.length})`}
        </button>
      </div>

      {msg && (
        <div className="p-3 bg-emerald-50 border border-emerald-200 text-emerald-800 rounded-lg text-sm flex items-center gap-2">
          <CheckCircle2 className="w-4 h-4 shrink-0" />
          <span>{msg}</span>
        </div>
      )}
      {error && (
        <div className="p-3 bg-red-50 border border-red-200 text-red-700 rounded-lg text-sm flex items-center gap-2">
          <AlertCircle className="w-4 h-4 shrink-0" />
          <span>{error}</span>
        </div>
      )}

      <div className="card p-4 flex items-center gap-3 bg-slate-50/70">
        <FileSpreadsheet className="w-5 h-5 text-accent shrink-0" />
        <div className="text-xs text-slate-600">
          <strong>CSV Columns Included:</strong>{' '}
          <code className="bg-white px-1.5 py-0.5 rounded border border-slate-200">
            BookingID, PNR, Username, BusID, Date, Seats, FarePaid, PaymentStatus, Status, Timestamp
          </code>
        </div>
      </div>

      <div className="card p-4 flex flex-col sm:flex-row gap-3 justify-between">
        <div className="relative flex-1 max-w-md">
          <Search className="w-4 h-4 text-slate-400 absolute left-3 top-1/2 -translate-y-1/2" />
          <input
            className="input-field pl-9"
            placeholder="Preview filter by PNR, Booking ID, User…"
            value={query}
            onChange={e => setQuery(e.target.value)}
          />
        </div>
        <select
          className="input-field max-w-[180px]"
          value={statusFilter}
          onChange={e => setStatusFilter(e.target.value)}
        >
          <option value="ALL">All Statuses</option>
          <option value="BOOKED">BOOKED</option>
          <option value="CANCELLED">CANCELLED</option>
        </select>
      </div>

      <div className="card overflow-x-auto">
        <table className="w-full text-sm text-left">
          <thead className="bg-slate-50 border-b border-slate-100 text-xs uppercase text-slate-500">
            <tr>
              <th className="px-4 py-3">Booking ID</th>
              <th className="px-4 py-3">PNR</th>
              <th className="px-4 py-3">Username</th>
              <th className="px-4 py-3">Bus &amp; Date</th>
              <th className="px-4 py-3">Seats</th>
              <th className="px-4 py-3">Fare</th>
              <th className="px-4 py-3">Payment</th>
              <th className="px-4 py-3">Status</th>
            </tr>
          </thead>
          <tbody className="divide-y divide-slate-100">
            {loading ? (
              <tr><td colSpan={8} className="px-4 py-8 text-center text-slate-400">Loading preview…</td></tr>
            ) : filtered.slice(0, 25).map(bk => (
              <tr key={bk.bookingId}>
                <td className="px-4 py-2.5 text-xs font-mono">{bk.bookingId}</td>
                <td className="px-4 py-2.5 font-semibold text-navy">{bk.pnr}</td>
                <td className="px-4 py-2.5">{bk.username}</td>
                <td className="px-4 py-2.5 text-xs">{bk.busId} · {bk.date}</td>
                <td className="px-4 py-2.5 text-xs">{bk.seatNumbers.join(', ')}</td>
                <td className="px-4 py-2.5">₹{bk.farePaid.toFixed(2)}</td>
                <td className="px-4 py-2.5 text-xs">{bk.paymentStatus}</td>
                <td className="px-4 py-2.5">
                  <span className={`badge ${bk.status === 'BOOKED' ? 'badge-success' : 'badge-danger'}`}>{bk.status}</span>
                </td>
              </tr>
            ))}
          </tbody>
        </table>
        {filtered.length > 25 && (
          <div className="px-4 py-2.5 border-t border-slate-100 text-xs text-slate-500">
            Showing first 25 of {filtered.length} rows in preview. The downloaded CSV contains all {bookings.length} records.
          </div>
        )}
      </div>
    </div>
  );
}
