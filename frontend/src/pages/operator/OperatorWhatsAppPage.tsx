import React, { useState, useEffect } from 'react';
import { whatsappApi } from '../../services/api';
import { WhatsAppDelivery } from '../../types';
import { RefreshCw, Send, Search, CheckCircle2, AlertCircle } from 'lucide-react';

export function OperatorWhatsAppPage() {
  const [deliveries, setDeliveries] = useState<WhatsAppDelivery[]>([]);
  const [loading, setLoading] = useState(true);
  const [notice, setNotice] = useState('');
  const [error, setError] = useState('');

  const [query, setQuery] = useState('');
  const [statusFilter, setStatusFilter] = useState('ALL');
  const [page, setPage] = useState(1);
  const pageSize = 12;

  const [bookingIdInput, setBookingIdInput] = useState('');
  const [phoneInput, setPhoneInput] = useState('');
  const [sending, setSending] = useState(false);

  const load = () => {
    setLoading(true);
    whatsappApi.allDeliveries()
      .then(r => setDeliveries(r.data))
      .catch(() => setError('Failed to load WhatsApp delivery logs.'))
      .finally(() => setLoading(false));
  };

  useEffect(() => { load(); }, []);

  const handleRetry = async (d: WhatsAppDelivery) => {
    setNotice('');
    setError('');
    if (d.status === 'QUEUED') {
      setNotice(`Delivery ${d.deliveryId} is already QUEUED (duplicate prevented).`);
      return;
    }
    try {
      const res = await whatsappApi.send(d.bookingId, d.phone, true);
      setNotice(`Retry queued (${res.data.deliveryId}) for ${d.bookingId}. Audit log updated.`);
      load();
    } catch (e: any) {
      setError(e.response?.data?.error || 'Failed to queue retry.');
    }
  };

  const handleManualDispatch = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!bookingIdInput.trim()) return;
    setSending(true);
    setNotice('');
    setError('');
    try {
      const res = await whatsappApi.send(bookingIdInput.trim(), phoneInput.trim() || undefined, false);
      setNotice(`Delivery ${res.data.deliveryId} status: ${res.data.status} for ${bookingIdInput.trim()}.`);
      setBookingIdInput('');
      setPhoneInput('');
      load();
    } catch (e: any) {
      setError(e.response?.data?.error || 'Booking not found or dispatch failed.');
    } finally {
      setSending(false);
    }
  };

  const filtered = deliveries.filter(d => {
    const matchStatus = statusFilter === 'ALL' || d.status === statusFilter;
    const q = query.trim().toLowerCase();
    const matchQ = !q ||
      d.deliveryId.toLowerCase().includes(q) ||
      d.bookingId.toLowerCase().includes(q) ||
      d.phone.toLowerCase().includes(q);
    return matchStatus && matchQ;
  });

  const totalPages = Math.max(1, Math.ceil(filtered.length / pageSize));
  const paged = filtered.slice((page - 1) * pageSize, page * pageSize);

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h2 className="page-title">WhatsApp Delivery Audit &amp; Manual Retry</h2>
          <p className="text-sm text-slate-500 mt-1">
            Monitor <code className="text-xs bg-slate-100 px-1 rounded">wa-bridge.jar</code> dispatches and trigger duplicate-safe retries.
          </p>
        </div>
        <button onClick={load} className="btn-secondary text-xs inline-flex items-center gap-1.5">
          <RefreshCw className="w-3.5 h-3.5" /> Refresh
        </button>
      </div>

      {notice && (
        <div className="p-3 bg-emerald-50 border border-emerald-200 text-emerald-800 rounded-lg text-sm flex items-center gap-2">
          <CheckCircle2 className="w-4 h-4 shrink-0" />
          <span>{notice}</span>
        </div>
      )}
      {error && (
        <div className="p-3 bg-red-50 border border-red-200 text-red-700 rounded-lg text-sm flex items-center gap-2">
          <AlertCircle className="w-4 h-4 shrink-0" />
          <span>{error}</span>
        </div>
      )}

      <form onSubmit={handleManualDispatch} className="card p-4 flex flex-col sm:flex-row items-end gap-3">
        <div className="flex-1 w-full">
          <label className="label">Booking ID</label>
          <input className="input-field" required placeholder="e.g. TXN-12345" value={bookingIdInput} onChange={e => setBookingIdInput(e.target.value)} />
        </div>
        <div className="flex-1 w-full">
          <label className="label">Phone Override (optional)</label>
          <input className="input-field" placeholder="Defaults to passenger phone" value={phoneInput} onChange={e => setPhoneInput(e.target.value)} />
        </div>
        <button type="submit" disabled={sending} className="btn-primary text-xs px-4 py-2.5 inline-flex items-center gap-1.5 shrink-0">
          <Send className="w-3.5 h-3.5" /> {sending ? 'Queuing…' : 'Queue Ticket'}
        </button>
      </form>

      <div className="card p-4 flex flex-col sm:flex-row gap-3 justify-between">
        <div className="relative flex-1 max-w-md">
          <Search className="w-4 h-4 text-slate-400 absolute left-3 top-1/2 -translate-y-1/2" />
          <input className="input-field pl-9" placeholder="Search Delivery ID, Booking ID, Phone…" value={query} onChange={e => { setQuery(e.target.value); setPage(1); }} />
        </div>
        <select className="input-field max-w-[180px]" value={statusFilter} onChange={e => { setStatusFilter(e.target.value); setPage(1); }}>
          <option value="ALL">All Statuses</option>
          <option value="QUEUED">QUEUED</option>
          <option value="SENT">SENT</option>
          <option value="FAILED">FAILED</option>
        </select>
      </div>

      <div className="card overflow-x-auto">
        <table className="w-full text-sm text-left">
          <thead className="bg-slate-50 border-b border-slate-100 text-xs uppercase text-slate-500">
            <tr>
              <th className="px-4 py-3">Delivery ID</th>
              <th className="px-4 py-3">Booking ID</th>
              <th className="px-4 py-3">Phone</th>
              <th className="px-4 py-3">Status</th>
              <th className="px-4 py-3">Attempts</th>
              <th className="px-4 py-3">Last Attempt</th>
              <th className="px-4 py-3">Notes</th>
              <th className="px-4 py-3">Action</th>
            </tr>
          </thead>
          <tbody className="divide-y divide-slate-100">
            {loading ? (
              <tr><td colSpan={8} className="px-4 py-8 text-center text-slate-400">Loading deliveries…</td></tr>
            ) : paged.length === 0 ? (
              <tr><td colSpan={8} className="px-4 py-8 text-center text-slate-400">No deliveries recorded.</td></tr>
            ) : paged.map(d => (
              <tr key={d.deliveryId}>
                <td className="px-4 py-3 font-mono text-xs font-medium text-navy">{d.deliveryId}</td>
                <td className="px-4 py-3 font-medium">{d.bookingId}</td>
                <td className="px-4 py-3">{d.phone}</td>
                <td className="px-4 py-3">
                  <span className={`badge ${d.status === 'SENT' ? 'badge-success' : d.status === 'QUEUED' ? 'badge-info' : d.status === 'FAILED' ? 'badge-danger' : 'badge-neutral'}`}>
                    {d.status}
                  </span>
                </td>
                <td className="px-4 py-3">{d.attemptCount}</td>
                <td className="px-4 py-3 text-xs text-slate-500">{d.lastAttempt}</td>
                <td className="px-4 py-3 text-xs text-slate-500 max-w-xs truncate">{d.notes}</td>
                <td className="px-4 py-3">
                  <button
                    onClick={() => handleRetry(d)}
                    disabled={d.status === 'QUEUED'}
                    className="btn-secondary text-xs px-2.5 py-1 inline-flex items-center gap-1 disabled:opacity-50"
                  >
                    <Send className="w-3 h-3" /> {d.status === 'QUEUED' ? 'Queued' : 'Retry'}
                  </button>
                </td>
              </tr>
            ))}
          </tbody>
        </table>
        <div className="px-4 py-3 border-t border-slate-100 flex items-center justify-between text-xs text-slate-500">
          <span>Page {page} of {totalPages} ({filtered.length} deliveries)</span>
          <div className="flex gap-2">
            <button disabled={page <= 1} onClick={() => setPage(p => p - 1)} className="btn-secondary px-3 py-1 text-xs">Prev</button>
            <button disabled={page >= totalPages} onClick={() => setPage(p => p + 1)} className="btn-secondary px-3 py-1 text-xs">Next</button>
          </div>
        </div>
      </div>
    </div>
  );
}
