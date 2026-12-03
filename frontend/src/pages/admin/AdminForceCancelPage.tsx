import React, { useState, useEffect } from 'react';
import { adminApi, bookingApi } from '../../services/api';
import { Booking, RefundPreview } from '../../types';
import { Search, XCircle, AlertTriangle, CheckCircle2 } from 'lucide-react';

export function AdminForceCancelPage() {
  const [bookings, setBookings] = useState<Booking[]>([]);
  const [loading, setLoading] = useState(true);
  const [query, setQuery] = useState('');
  const [page, setPage] = useState(1);
  const pageSize = 12;

  const [target, setTarget] = useState<Booking | null>(null);
  const [preview, setPreview] = useState<RefundPreview | null>(null);
  const [reason, setReason] = useState('');
  const [cancelling, setCancelling] = useState(false);
  const [msg, setMsg] = useState('');
  const [error, setError] = useState('');

  const load = () => {
    setLoading(true);
    adminApi.allBookings()
      .then(r => setBookings(r.data))
      .catch(() => setError('Failed to load bookings.'))
      .finally(() => setLoading(false));
  };

  useEffect(() => { load(); }, []);

  const openCancelModal = async (bk: Booking) => {
    setTarget(bk);
    setReason('');
    setPreview(null);
    setError('');
    try {
      const res = await bookingApi.refundPreview(bk.bookingId);
      setPreview(res.data);
    } catch {
      setPreview(null);
    }
  };

  const handleConfirmCancel = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!target) return;
    if (!reason.trim()) {
      setError('A cancellation reason is mandatory for Admin override.');
      return;
    }
    setCancelling(true);
    setMsg('');
    setError('');
    try {
      const res = await bookingApi.cancel(target.bookingId, `Admin Override: ${reason.trim()}`);
      setMsg(
        `Booking ${target.bookingId} (PNR: ${target.pnr}) force-cancelled. ` +
        `Seats [${target.seatNumbers.join(', ')}] released. Refund ₹${res.data.refundAmount.toFixed(2)} recorded (${res.data.cancelRef}).`
      );
      setTarget(null);
      load();
    } catch (err: any) {
      setError(err.response?.data?.error || 'Force cancellation failed.');
    } finally {
      setCancelling(false);
    }
  };

  const activeBookings = bookings.filter(b => b.status === 'BOOKED');
  const filtered = activeBookings.filter(b => {
    const q = query.trim().toLowerCase();
    return !q ||
      b.bookingId.toLowerCase().includes(q) ||
      b.pnr.toLowerCase().includes(q) ||
      b.username.toLowerCase().includes(q) ||
      b.busId.toLowerCase().includes(q) ||
      b.date.includes(q);
  });

  const totalPages = Math.max(1, Math.ceil(filtered.length / pageSize));
  const paged = filtered.slice((page - 1) * pageSize, page * pageSize);

  return (
    <div className="space-y-6">
      <div>
        <h2 className="page-title">Force Cancel Booking (Admin Override)</h2>
        <p className="text-sm text-slate-500 mt-1">
          Override cancellation cutoffs for active reservations. Atomically releases seats, updates ticket status, and creates a refund record.
        </p>
      </div>

      {msg && (
        <div className="p-3 bg-emerald-50 border border-emerald-200 text-emerald-800 rounded-lg text-sm flex items-center gap-2">
          <CheckCircle2 className="w-4 h-4 shrink-0" />
          <span>{msg}</span>
        </div>
      )}
      {error && !target && (
        <div className="p-3 bg-red-50 border border-red-200 text-red-700 rounded-lg text-sm">{error}</div>
      )}

      <div className="card p-4">
        <div className="relative max-w-md">
          <Search className="w-4 h-4 text-slate-400 absolute left-3 top-1/2 -translate-y-1/2" />
          <input
            className="input-field pl-9"
            placeholder="Search active bookings by PNR, Booking ID, User, Bus, Date…"
            value={query}
            onChange={e => { setQuery(e.target.value); setPage(1); }}
          />
        </div>
      </div>

      <div className="card overflow-x-auto">
        <table className="w-full text-sm text-left">
          <thead className="bg-slate-50 border-b border-slate-100 text-xs uppercase text-slate-500">
            <tr>
              <th className="px-4 py-3">PNR / Booking ID</th>
              <th className="px-4 py-3">Passenger Account</th>
              <th className="px-4 py-3">Bus &amp; Date</th>
              <th className="px-4 py-3">Seats</th>
              <th className="px-4 py-3">Fare Paid</th>
              <th className="px-4 py-3">Action</th>
            </tr>
          </thead>
          <tbody className="divide-y divide-slate-100">
            {loading ? (
              <tr><td colSpan={6} className="px-4 py-8 text-center text-slate-400">Loading active bookings…</td></tr>
            ) : paged.length === 0 ? (
              <tr><td colSpan={6} className="px-4 py-8 text-center text-slate-400">No active BOOKED reservations found.</td></tr>
            ) : paged.map(bk => (
              <tr key={bk.bookingId}>
                <td className="px-4 py-3">
                  <div className="font-semibold text-navy">{bk.pnr}</div>
                  <div className="text-xs text-slate-400">{bk.bookingId}</div>
                </td>
                <td className="px-4 py-3">{bk.username}</td>
                <td className="px-4 py-3">{bk.busId} · <span className="text-slate-500">{bk.date}</span></td>
                <td className="px-4 py-3">{bk.seatNumbers.join(', ')}</td>
                <td className="px-4 py-3 font-medium">₹{bk.farePaid.toFixed(2)}</td>
                <td className="px-4 py-3">
                  <button
                    onClick={() => openCancelModal(bk)}
                    className="bg-red-50 text-red-700 border border-red-200 hover:bg-red-100 text-xs font-semibold px-3 py-1.5 rounded inline-flex items-center gap-1.5"
                  >
                    <XCircle className="w-3.5 h-3.5" /> Force Cancel
                  </button>
                </td>
              </tr>
            ))}
          </tbody>
        </table>
        <div className="px-4 py-3 border-t border-slate-100 flex items-center justify-between text-xs text-slate-500">
          <span>Page {page} of {totalPages} ({filtered.length} active bookings)</span>
          <div className="flex gap-2">
            <button disabled={page <= 1} onClick={() => setPage(p => p - 1)} className="btn-secondary px-3 py-1 text-xs">Prev</button>
            <button disabled={page >= totalPages} onClick={() => setPage(p => p + 1)} className="btn-secondary px-3 py-1 text-xs">Next</button>
          </div>
        </div>
      </div>

      {/* Mandatory Reason + Confirmation Modal */}
      {target && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/50 p-4">
          <form onSubmit={handleConfirmCancel} className="bg-white rounded-lg max-w-lg w-full p-6 shadow-xl space-y-4">
            <div className="flex items-center gap-3">
              <div className="p-2 rounded-full bg-red-100 text-red-600">
                <AlertTriangle className="w-5 h-5" />
              </div>
              <div>
                <h3 className="text-lg font-semibold text-charcoal">Confirm Admin Force Cancellation</h3>
                <p className="text-xs text-slate-500">PNR: {target.pnr} · Booking: {target.bookingId}</p>
              </div>
            </div>

            {preview && (
              <div className="p-3 bg-slate-50 border border-slate-200 rounded text-xs space-y-1">
                <div>Original Fare: <strong>₹{preview.originalFare.toFixed(2)}</strong></div>
                <div>Calculated Refund ({preview.refundPercent}%): <strong className="text-emerald-700">₹{preview.refundAmount.toFixed(2)}</strong></div>
                <div className="text-slate-500">{preview.reason}</div>
              </div>
            )}

            {error && <div className="p-2.5 bg-red-50 border border-red-200 text-red-700 rounded text-xs">{error}</div>}

            <div>
              <label className="label">Mandatory Override Reason *</label>
              <textarea
                required
                className="input-field h-24 resize-none"
                placeholder="e.g. Schedule disruption, operator request, or passenger emergency…"
                value={reason}
                onChange={e => setReason(e.target.value)}
              />
            </div>

            <div className="flex justify-end gap-2 pt-2">
              <button type="button" onClick={() => setTarget(null)} className="btn-secondary text-sm" disabled={cancelling}>
                Back
              </button>
              <button type="submit" disabled={cancelling || !reason.trim()} className="btn-danger text-sm">
                {cancelling ? 'Cancelling…' : 'Confirm Force Cancel'}
              </button>
            </div>
          </form>
        </div>
      )}
    </div>
  );
}
