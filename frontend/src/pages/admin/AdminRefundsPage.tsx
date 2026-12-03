import React, { useState, useEffect } from 'react';
import { adminApi } from '../../services/api';
import { CancellationRecord } from '../../types';
import { Search, RotateCcw, CheckCircle2, AlertCircle, RefreshCw } from 'lucide-react';

export function AdminRefundsPage() {
  const [cancels, setCancels] = useState<CancellationRecord[]>([]);
  const [loading, setLoading] = useState(true);
  const [query, setQuery] = useState('');
  const [statusFilter, setStatusFilter] = useState('ALL');
  const [page, setPage] = useState(1);
  const pageSize = 12;

  const [selected, setSelected] = useState<CancellationRecord | null>(null);
  const [refundAmount, setRefundAmount] = useState(0);
  const [transactionRef, setTransactionRef] = useState('');
  const [status, setStatus] = useState('PROCESSED');
  const [notes, setNotes] = useState('');
  const [saving, setSaving] = useState(false);
  const [msg, setMsg] = useState('');
  const [error, setError] = useState('');

  const load = () => {
    setLoading(true);
    adminApi.allCancellations()
      .then(r => setCancels(r.data))
      .catch(() => setError('Failed to load cancellation refund records.'))
      .finally(() => setLoading(false));
  };

  useEffect(() => { load(); }, []);

  const openModal = (cr: CancellationRecord) => {
    setSelected(cr);
    setRefundAmount(cr.refundAmount);
    setTransactionRef(`RFD-${Date.now().toString().slice(-6)}`);
    setStatus('PROCESSED');
    setNotes('');
    setError('');
  };

  const handleProcess = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!selected) return;
    setSaving(true);
    setMsg('');
    setError('');
    try {
      await adminApi.processRefund(selected.cancelRef, {
        refundAmount,
        transactionRef,
        status,
        notes,
      });
      setMsg(`Refund ${selected.cancelRef} updated (${status}, TXN: ${transactionRef}). Payment & Customer history synced.`);
      setSelected(null);
      load();
    } catch (err: any) {
      setError(err.response?.data?.error || 'Failed to process refund.');
    } finally {
      setSaving(false);
    }
  };

  const filtered = cancels.filter(c => {
    const matchStatus = statusFilter === 'ALL' || c.refundStatus === statusFilter;
    const q = query.trim().toLowerCase();
    const matchQ = !q ||
      c.cancelRef.toLowerCase().includes(q) ||
      c.bookingId.toLowerCase().includes(q) ||
      c.username.toLowerCase().includes(q) ||
      (c.reason && c.reason.toLowerCase().includes(q));
    return matchStatus && matchQ;
  });

  const pendingCount = cancels.filter(c => c.refundStatus === 'PENDING').length;
  const totalPages = Math.max(1, Math.ceil(filtered.length / pageSize));
  const paged = filtered.slice((page - 1) * pageSize, page * pageSize);

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h2 className="page-title">Process Pending Cancellation Refunds</h2>
          <p className="text-sm text-slate-500 mt-1">
            Record refund amounts, transaction references, and processing status. Updates reflect in Payment records &amp; Customer history.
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
      {error && !selected && (
        <div className="p-3 bg-red-50 border border-red-200 text-red-700 rounded-lg text-sm flex items-center gap-2">
          <AlertCircle className="w-4 h-4 shrink-0" />
          <span>{error}</span>
        </div>
      )}

      <div className="grid grid-cols-1 sm:grid-cols-3 gap-4">
        <div className="card p-4">
          <span className="text-xs text-slate-400 uppercase">Total Cancellation Records</span>
          <div className="text-2xl font-bold text-charcoal mt-1">{cancels.length}</div>
        </div>
        <div className="card p-4">
          <span className="text-xs text-slate-400 uppercase">Pending Refunds</span>
          <div className="text-2xl font-bold text-amber-600 mt-1">{pendingCount}</div>
        </div>
        <div className="card p-4">
          <span className="text-xs text-slate-400 uppercase">Total Refunded Amount</span>
          <div className="text-2xl font-bold text-emerald-700 mt-1">
            ₹{cancels.reduce((s, c) => s + c.refundAmount, 0).toFixed(2)}
          </div>
        </div>
      </div>

      <div className="card p-4 flex flex-col sm:flex-row gap-3 justify-between">
        <div className="relative flex-1 max-w-md">
          <Search className="w-4 h-4 text-slate-400 absolute left-3 top-1/2 -translate-y-1/2" />
          <input
            className="input-field pl-9"
            placeholder="Search Cancel Ref, Booking ID, Username, TXN…"
            value={query}
            onChange={e => { setQuery(e.target.value); setPage(1); }}
          />
        </div>
        <select
          className="input-field max-w-[180px]"
          value={statusFilter}
          onChange={e => { setStatusFilter(e.target.value); setPage(1); }}
        >
          <option value="ALL">All Statuses</option>
          <option value="PENDING">PENDING</option>
          <option value="PROCESSED">PROCESSED</option>
          <option value="REJECTED">REJECTED</option>
        </select>
      </div>

      <div className="card overflow-x-auto">
        <table className="w-full text-sm text-left">
          <thead className="bg-slate-50 border-b border-slate-100 text-xs uppercase text-slate-500">
            <tr>
              <th className="px-4 py-3">Cancel Ref</th>
              <th className="px-4 py-3">Booking / User</th>
              <th className="px-4 py-3">Original Fare</th>
              <th className="px-4 py-3">Refund Amount</th>
              <th className="px-4 py-3">Status</th>
              <th className="px-4 py-3">Reason &amp; History</th>
              <th className="px-4 py-3">Action</th>
            </tr>
          </thead>
          <tbody className="divide-y divide-slate-100">
            {loading ? (
              <tr><td colSpan={7} className="px-4 py-8 text-center text-slate-400">Loading refunds…</td></tr>
            ) : paged.length === 0 ? (
              <tr><td colSpan={7} className="px-4 py-8 text-center text-slate-400">No cancellation records found.</td></tr>
            ) : paged.map(c => (
              <tr key={c.cancelRef}>
                <td className="px-4 py-3 font-mono text-xs font-semibold text-navy">{c.cancelRef}</td>
                <td className="px-4 py-3">
                  <div className="font-medium">{c.bookingId}</div>
                  <div className="text-xs text-slate-400">{c.username} · {c.timestamp}</div>
                </td>
                <td className="px-4 py-3">₹{c.originalFare.toFixed(2)}</td>
                <td className="px-4 py-3 font-semibold text-emerald-700">₹{c.refundAmount.toFixed(2)}</td>
                <td className="px-4 py-3">
                  <span className={`badge ${
                    c.refundStatus === 'PROCESSED' ? 'badge-success' :
                    c.refundStatus === 'PENDING' ? 'badge-warning' : 'badge-danger'
                  }`}>
                    {c.refundStatus}
                  </span>
                </td>
                <td className="px-4 py-3 text-xs text-slate-600 max-w-xs">{c.reason}</td>
                <td className="px-4 py-3">
                  <button
                    onClick={() => openModal(c)}
                    className="btn-secondary text-xs px-3 py-1.5 inline-flex items-center gap-1.5"
                  >
                    <RotateCcw className="w-3.5 h-3.5" /> Process / Update
                  </button>
                </td>
              </tr>
            ))}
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

      {/* Process Refund Modal */}
      {selected && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/50 p-4">
          <form onSubmit={handleProcess} className="bg-white rounded-lg max-w-md w-full p-6 shadow-xl space-y-4">
            <h3 className="text-lg font-semibold text-charcoal">Process Refund — {selected.cancelRef}</h3>
            <div className="text-xs text-slate-500">
              Booking: <strong>{selected.bookingId}</strong> · Original Fare: <strong>₹{selected.originalFare.toFixed(2)}</strong>
            </div>

            {error && <div className="p-2.5 bg-red-50 border border-red-200 text-red-700 rounded text-xs">{error}</div>}

            <div>
              <label className="label">Refund Amount (₹) *</label>
              <input
                type="number"
                step="0.01"
                min={0}
                max={selected.originalFare}
                required
                className="input-field"
                value={refundAmount}
                onChange={e => setRefundAmount(Number(e.target.value))}
              />
            </div>
            <div>
              <label className="label">Transaction Reference *</label>
              <input
                required
                className="input-field"
                value={transactionRef}
                onChange={e => setTransactionRef(e.target.value)}
                placeholder="e.g. RFD-998877"
              />
            </div>
            <div>
              <label className="label">Refund Status *</label>
              <select className="input-field" value={status} onChange={e => setStatus(e.target.value)}>
                <option value="PROCESSED">PROCESSED</option>
                <option value="PENDING">PENDING</option>
                <option value="REJECTED">REJECTED</option>
              </select>
            </div>
            <div>
              <label className="label">Processing Notes</label>
              <input
                className="input-field"
                value={notes}
                onChange={e => setNotes(e.target.value)}
                placeholder="Optional bank/gateway note…"
              />
            </div>

            <div className="flex justify-end gap-2 pt-2">
              <button type="button" onClick={() => setSelected(null)} className="btn-secondary text-sm" disabled={saving}>Cancel</button>
              <button type="submit" disabled={saving} className="btn-primary text-sm">
                {saving ? 'Saving…' : 'Save Refund'}
              </button>
            </div>
          </form>
        </div>
      )}
    </div>
  );
}
