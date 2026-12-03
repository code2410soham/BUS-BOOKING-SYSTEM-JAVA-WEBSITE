import React, { useState, useEffect } from 'react';
import { bookingApi } from '../../services/api';
import { Booking, RefundPreview } from '../../types';
import { Search, XCircle, AlertTriangle, CheckCircle2 } from 'lucide-react';

export function OperatorCancelPage() {
  const [bookings, setBookings] = useState<Booking[]>([]);
  const [loading, setLoading] = useState(true);
  const [query, setQuery] = useState('');
  const [page, setPage] = useState(1);
  const pageSize = 12;

  const [target, setTarget] = useState<Booking | null>(null);
  const [preview, setPreview] = useState<RefundPreview | null>(null);
  const [reason, setReason] = useState('');
  const [submitting, setSubmitting] = useState(false);
  const [msg, setMsg] = useState('');
  const [err, setErr] = useState('');

  const load = () => {
    setLoading(true);
    bookingApi.getAll()
      .then(r => setBookings(r.data))
      .catch(() => setErr('Failed to load bookings.'))
      .finally(() => setLoading(false));
  };

  useEffect(() => { load(); }, []);

  const openCancelModal = async (bk: Booking) => {
    setTarget(bk);
    setReason('');
    setPreview(null);
    setErr('');
    try {
      const res = await bookingApi.refundPreview(bk.bookingId);
      setPreview(res.data);
    } catch {
      setPreview(null);
    }
  };

  const handleConfirm = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!target) return;
    if (!reason.trim()) {
      setErr('Cancellation reason is required.');
      return;
    }
    setSubmitting(true);
    setMsg('');
    setErr('');
    try {
      const res = await bookingApi.cancel(target.bookingId, `Operator: ${reason.trim()}`);
      setMsg(
        `Ticket ${target.bookingId} (PNR: ${target.pnr}) cancelled and seats released. ` +
        `Refund ₹${res.data.refundAmount.toFixed(2)} (${res.data.cancelRef}) queued as PENDING for Admin payout.`
      );
      setTarget(null);
      load();
    } catch (e: any) {
      setErr(e.response?.data?.error || 'Cancellation prohibited (check departure cutoff).');
      setTarget(null);
    } finally {
      setSubmitting(false);
    }
  };

  const activeBookings = bookings.filter(b => b.status === 'BOOKED');
  const filtered = activeBookings.filter(b => {
    const q = query.trim().toLowerCase();
    return !q ||
      b.bookingId.toLowerCase().includes(q) ||
      b.pnr.toLowerCase().includes(q) ||
      b.username.toLowerCase().includes(q) ||
      b.busId.toLowerCase().includes(q);
  });

  const totalPages = Math.max(1, Math.ceil(filtered.length / pageSize));
  const paged = filtered.slice((page - 1) * pageSize, page * pageSize);

  return (
    <div className="space-y-6">
      <div>
        <h2 className="page-title">Cancel Passenger Ticket</h2>
        <p className="text-sm text-slate-500 mt-1">
          Cancel eligible passenger tickets subject to departure cutoffs. Seats are released immediately and refunds are queued for Admin processing.
        </p>
      </div>

      {msg && (
        <div className="p-3 bg-emerald-50 border border-emerald-200 text-emerald-800 rounded-lg text-sm flex items-center gap-2">
          <CheckCircle2 className="w-4 h-4 shrink-0" />
          <span>{msg}</span>
        </div>
      )}
      {err && !target && (
        <div className="p-3 bg-red-50 border border-red-200 text-red-700 rounded-lg text-sm">{err}</div>
      )}

      <div className="card p-4">
        <div className="relative max-w-md">
          <Search className="w-4 h-4 text-slate-400 absolute left-3 top-1/2 -translate-y-1/2" />
          <input
            className="input-field pl-9"
            placeholder="Search active bookings by PNR, ID, User, Bus…"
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
              <th className="px-4 py-3">Passenger</th>
              <th className="px-4 py-3">Bus &amp; Date</th>
              <th className="px-4 py-3">Seats</th>
              <th className="px-4 py-3">Fare</th>
              <th className="px-4 py-3">Action</th>
            </tr>
          </thead>
          <tbody className="divide-y divide-slate-100">
            {loading ? (
              <tr><td colSpan={6} className="px-4 py-8 text-center text-slate-400">Loading active bookings…</td></tr>
            ) : paged.length === 0 ? (
              <tr><td colSpan={6} className="px-4 py-8 text-center text-slate-400">No active bookings found.</td></tr>
            ) : paged.map(bk => (
              <tr key={bk.bookingId}>
                <td className="px-4 py-3">
                  <div className="font-semibold text-navy">{bk.pnr}</div>
                  <div className="text-xs text-slate-400">{bk.bookingId}</div>
                </td>
                <td className="px-4 py-3">{bk.username}</td>
                <td className="px-4 py-3">{bk.busId} · <span className="text-slate-500">{bk.date}</span></td>
                <td className="px-4 py-3">{bk.seatNumbers.join(', ')}</td>
                <td className="px-4 py-3">₹{bk.farePaid.toFixed(2)}</td>
                <td className="px-4 py-3">
                  <button
                    onClick={() => openCancelModal(bk)}
                    className="bg-red-50 text-red-700 border border-red-200 hover:bg-red-100 text-xs font-semibold px-3 py-1.5 rounded inline-flex items-center gap-1.5"
                  >
                    <XCircle className="w-3.5 h-3.5" /> Cancel Ticket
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

      {/* Confirmation Modal */}
      {target && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/50 p-4">
          <form onSubmit={handleConfirm} className="bg-white rounded-lg max-w-md w-full p-6 shadow-xl space-y-4">
            <div className="flex items-center gap-3">
              <div className="p-2 rounded-full bg-red-100 text-red-600">
                <AlertTriangle className="w-5 h-5" />
              </div>
              <div>
                <h3 className="text-lg font-semibold text-charcoal">Confirm Ticket Cancellation</h3>
                <p className="text-xs text-slate-500">PNR: {target.pnr} · Booking: {target.bookingId}</p>
              </div>
            </div>

            {preview && (
              <div className={`p-3 rounded-lg text-xs space-y-1 border ${
                preview.allowed ? 'bg-slate-50 border-slate-200' : 'bg-red-50 border-red-200 text-red-800'
              }`}>
                <div>Original Fare: <strong>₹{preview.originalFare.toFixed(2)}</strong></div>
                <div>Estimated Refund ({preview.refundPercent}%): <strong className="text-emerald-700">₹{preview.refundAmount.toFixed(2)}</strong></div>
                <div className="text-slate-500">{preview.reason}</div>
                <div className="text-amber-700 font-medium">Refund status will be set to PENDING until Admin processes payout.</div>
              </div>
            )}

            {err && <div className="p-2.5 bg-red-50 border border-red-200 text-red-700 rounded text-xs">{err}</div>}

            <div>
              <label className="label">Cancellation Reason *</label>
              <input
                required
                className="input-field"
                placeholder="e.g. Passenger requested at counter"
                value={reason}
                onChange={e => setReason(e.target.value)}
              />
            </div>

            <div className="flex justify-end gap-2 pt-2">
              <button type="button" onClick={() => setTarget(null)} className="btn-secondary text-sm" disabled={submitting}>Back</button>
              <button
                type="submit"
                disabled={submitting || !reason.trim() || (preview !== null && !preview.allowed)}
                className="btn-danger text-sm"
              >
                {submitting ? 'Cancelling…' : 'Confirm Cancel'}
              </button>
            </div>
          </form>
        </div>
      )}
    </div>
  );
}
