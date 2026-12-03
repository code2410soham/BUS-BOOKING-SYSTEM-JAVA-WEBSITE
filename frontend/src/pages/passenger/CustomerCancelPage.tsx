import React, { useState, useEffect } from 'react';
import { bookingApi } from '../../services/api';
import { Booking, CancellationRecord, RefundPreview } from '../../types';
import { XCircle, AlertTriangle, CheckCircle2, RefreshCw } from 'lucide-react';

export function CustomerCancelPage() {
  const [bookings, setBookings] = useState<Booking[]>([]);
  const [cancels, setCancels] = useState<CancellationRecord[]>([]);
  const [loading, setLoading] = useState(true);
  const [msg, setMsg] = useState('');
  const [err, setErr] = useState('');

  const [target, setTarget] = useState<Booking | null>(null);
  const [preview, setPreview] = useState<RefundPreview | null>(null);
  const [reason, setReason] = useState('');
  const [submitting, setSubmitting] = useState(false);

  const load = () => {
    setLoading(true);
    Promise.all([bookingApi.myBookings(), bookingApi.myCancellations()])
      .then(([bRes, cRes]) => {
        setBookings(bRes.data);
        setCancels(cRes.data);
      })
      .catch(() => setErr('Failed to load booking or cancellation records.'))
      .finally(() => setLoading(false));
  };

  useEffect(() => { load(); }, []);

  const openModal = async (bk: Booking) => {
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
    setSubmitting(true);
    setMsg('');
    setErr('');
    try {
      const res = await bookingApi.cancel(target.bookingId, reason.trim() || 'Customer request');
      setMsg(`Booking ${target.bookingId} (PNR: ${target.pnr}) cancelled. Seats released. Refund: ₹${res.data.refundAmount.toFixed(2)} (${res.data.cancelRef}).`);
      setTarget(null);
      load();
    } catch (e: any) {
      setErr(e.response?.data?.error || 'Cancellation is not permitted within the cutoff window.');
      setTarget(null);
    } finally {
      setSubmitting(false);
    }
  };

  const activeBookings = bookings.filter(b => b.status === 'BOOKED');

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h2 className="page-title">Cancel a Booking (with Refund)</h2>
          <p className="text-sm text-slate-500 mt-1">
            Tiered refund policy applies based on hours remaining before departure. Released seats become available immediately.
          </p>
        </div>
        <button onClick={load} className="btn-secondary text-xs inline-flex items-center gap-1.5">
          <RefreshCw className="w-3.5 h-3.5" /> Refresh
        </button>
      </div>

      {msg && (
        <div className="p-3 bg-emerald-50 border border-emerald-200 text-emerald-800 rounded-lg text-sm flex items-center gap-2">
          <CheckCircle2 className="w-4 h-4 shrink-0" />
          <span>{msg}</span>
        </div>
      )}
      {err && (
        <div className="p-3 bg-red-50 border border-red-200 text-red-700 rounded-lg text-sm">{err}</div>
      )}

      {/* Active Bookings Eligible for Cancellation */}
      <div className="card p-6 space-y-4">
        <h3 className="section-title">Active Reservations</h3>
        {loading ? (
          <p className="text-sm text-slate-400 py-6 text-center">Loading active bookings…</p>
        ) : activeBookings.length === 0 ? (
          <p className="text-sm text-slate-500 py-6 text-center">You have no active bookings to cancel.</p>
        ) : (
          <div className="divide-y divide-slate-100">
            {activeBookings.map(bk => (
              <div key={bk.bookingId} className="py-4 flex flex-col sm:flex-row sm:items-center justify-between gap-3">
                <div>
                  <div className="flex items-center gap-2.5">
                    <span className="font-bold text-navy">{bk.pnr}</span>
                    <span className="text-xs font-mono text-slate-400">{bk.bookingId}</span>
                  </div>
                  <div className="text-xs text-slate-600 mt-1">
                    Date: <strong>{bk.date}</strong> · Bus: <strong>{bk.busId}</strong> · Seats: <strong>{bk.seatNumbers.join(', ')}</strong> · Fare: <strong>₹{bk.farePaid.toFixed(2)}</strong>
                  </div>
                </div>
                <button
                  onClick={() => openModal(bk)}
                  className="btn-danger text-xs px-3 py-1.5 inline-flex items-center gap-1.5 self-start sm:self-auto"
                >
                  <XCircle className="w-3.5 h-3.5" /> Cancel Booking
                </button>
              </div>
            ))}
          </div>
        )}
      </div>

      {/* Cancellation & Refund History */}
      <div className="card p-6 space-y-4 overflow-x-auto">
        <h3 className="section-title">Cancellation &amp; Refund History ({cancels.length})</h3>
        <table className="w-full text-sm text-left">
          <thead className="bg-slate-50 border-b border-slate-100 text-xs uppercase text-slate-500">
            <tr>
              <th className="px-4 py-2.5">Cancel Ref</th>
              <th className="px-4 py-2.5">Booking ID</th>
              <th className="px-4 py-2.5">Original Fare</th>
              <th className="px-4 py-2.5">Refund Amount</th>
              <th className="px-4 py-2.5">Refund Status</th>
              <th className="px-4 py-2.5">Reason &amp; TXN History</th>
            </tr>
          </thead>
          <tbody className="divide-y divide-slate-100">
            {cancels.length === 0 ? (
              <tr><td colSpan={6} className="px-4 py-6 text-center text-slate-400">No cancellation records.</td></tr>
            ) : cancels.map(c => (
              <tr key={c.cancelRef}>
                <td className="px-4 py-2.5 font-mono text-xs font-semibold text-navy">{c.cancelRef}</td>
                <td className="px-4 py-2.5">{c.bookingId}</td>
                <td className="px-4 py-2.5">₹{c.originalFare.toFixed(2)}</td>
                <td className="px-4 py-2.5 font-semibold text-emerald-700">₹{c.refundAmount.toFixed(2)}</td>
                <td className="px-4 py-2.5">
                  <span className={`badge ${c.refundStatus === 'PROCESSED' ? 'badge-success' : c.refundStatus === 'PENDING' ? 'badge-warning' : 'badge-danger'}`}>
                    {c.refundStatus}
                  </span>
                </td>
                <td className="px-4 py-2.5 text-xs text-slate-600">{c.reason}</td>
              </tr>
            ))}
          </tbody>
        </table>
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
                <h3 className="text-lg font-semibold text-charcoal">Confirm Cancellation</h3>
                <p className="text-xs text-slate-500">PNR: {target.pnr} · Booking: {target.bookingId}</p>
              </div>
            </div>

            {preview && (
              <div className={`p-3 rounded-lg text-xs space-y-1 border ${
                preview.allowed ? 'bg-slate-50 border-slate-200' : 'bg-red-50 border-red-200 text-red-800'
              }`}>
                <div>Original Fare: <strong>₹{preview.originalFare.toFixed(2)}</strong></div>
                <div>Refund ({preview.refundPercent}%): <strong className="text-emerald-700">₹{preview.refundAmount.toFixed(2)}</strong></div>
                <div className="text-slate-500">{preview.reason}</div>
              </div>
            )}

            <div>
              <label className="label">Reason for Cancellation</label>
              <input
                className="input-field"
                placeholder="e.g. Change of travel plans"
                value={reason}
                onChange={e => setReason(e.target.value)}
              />
            </div>

            <div className="flex justify-end gap-2 pt-2">
              <button type="button" onClick={() => setTarget(null)} className="btn-secondary text-sm" disabled={submitting}>
                Keep Booking
              </button>
              <button
                type="submit"
                disabled={submitting || (preview !== null && !preview.allowed)}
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
