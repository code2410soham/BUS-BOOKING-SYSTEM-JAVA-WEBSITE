import React, { useState, useEffect } from 'react';
import { routeRequestApi } from '../../services/api';
import { RouteRequest } from '../../types';
import { Route, Send, CheckCircle2, AlertCircle, RefreshCw } from 'lucide-react';

export function CustomerRouteRequestsPage() {
  const [requests, setRequests] = useState<RouteRequest[]>([]);
  const [loading, setLoading] = useState(true);
  const [submitting, setSubmitting] = useState(false);
  const [msg, setMsg] = useState('');
  const [err, setErr] = useState('');
  const [statusFilter, setStatusFilter] = useState('ALL');

  const [form, setForm] = useState({
    source: '',
    destination: '',
    preferredTime: '',
    notes: '',
  });

  const load = () => {
    setLoading(true);
    routeRequestApi.myRequests()
      .then(r => setRequests(r.data))
      .catch(() => setErr('Failed to load your route requests.'))
      .finally(() => setLoading(false));
  };

  useEffect(() => { load(); }, []);

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setMsg('');
    setErr('');
    if (!form.source.trim() || !form.destination.trim()) {
      setErr('Source and destination cities are required.');
      return;
    }
    setSubmitting(true);
    try {
      const res = await routeRequestApi.submit(form);
      setMsg(`Route request ${res.data.requestId} submitted. An Administrator will review it shortly.`);
      setForm({ source: '', destination: '', preferredTime: '', notes: '' });
      load();
    } catch (e: any) {
      setErr(e.response?.data?.error || 'Failed to submit route request.');
    } finally {
      setSubmitting(false);
    }
  };

  const filtered = requests.filter(r => statusFilter === 'ALL' || r.status === statusFilter);

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h2 className="page-title">Request a New Bus Route</h2>
          <p className="text-sm text-slate-500 mt-1">
            Suggest new routes or timings. Track Administrator review status and replies in real time.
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
        <div className="p-3 bg-red-50 border border-red-200 text-red-700 rounded-lg text-sm flex items-center gap-2">
          <AlertCircle className="w-4 h-4 shrink-0" />
          <span>{err}</span>
        </div>
      )}

      {/* Submit Form */}
      <form onSubmit={handleSubmit} className="card p-6 space-y-4">
        <div className="flex items-center gap-2 font-semibold text-charcoal border-b border-slate-100 pb-3">
          <Route className="w-4 h-4 text-accent" />
          <span>Propose a New Route</span>
        </div>
        <div className="grid grid-cols-1 sm:grid-cols-3 gap-4">
          <div>
            <label className="label">Source City *</label>
            <input
              className="input-field"
              required
              placeholder="e.g. Pune"
              value={form.source}
              onChange={e => setForm({ ...form, source: e.target.value })}
            />
          </div>
          <div>
            <label className="label">Destination City *</label>
            <input
              className="input-field"
              required
              placeholder="e.g. Goa"
              value={form.destination}
              onChange={e => setForm({ ...form, destination: e.target.value })}
            />
          </div>
          <div>
            <label className="label">Preferred Departure Time</label>
            <input
              className="input-field"
              placeholder="e.g. 08:00 PM"
              value={form.preferredTime}
              onChange={e => setForm({ ...form, preferredTime: e.target.value })}
            />
          </div>
        </div>
        <div>
          <label className="label">Additional Notes</label>
          <textarea
            className="input-field h-20 resize-none"
            placeholder="Preferred bus type, intermediate stops, or frequency…"
            value={form.notes}
            onChange={e => setForm({ ...form, notes: e.target.value })}
          />
        </div>
        <button type="submit" disabled={submitting} className="btn-primary inline-flex items-center gap-2 text-sm">
          <Send className="w-4 h-4" />
          {submitting ? 'Submitting…' : 'Submit Route Request'}
        </button>
      </form>

      {/* Submitted Requests */}
      <div className="card p-6 space-y-4 overflow-x-auto">
        <div className="flex flex-wrap items-center justify-between gap-3">
          <h3 className="section-title">My Submitted Route Requests ({filtered.length})</h3>
          <select
            className="input-field max-w-[160px] py-1.5 text-xs"
            value={statusFilter}
            onChange={e => setStatusFilter(e.target.value)}
          >
            <option value="ALL">All Statuses</option>
            <option value="PENDING">PENDING</option>
            <option value="APPROVED">APPROVED</option>
            <option value="REJECTED">REJECTED</option>
          </select>
        </div>

        <table className="w-full text-sm text-left">
          <thead className="bg-slate-50 border-b border-slate-100 text-xs uppercase text-slate-500">
            <tr>
              <th className="px-4 py-2.5">Request ID</th>
              <th className="px-4 py-2.5">Route</th>
              <th className="px-4 py-2.5">Preferred Time</th>
              <th className="px-4 py-2.5">Status</th>
              <th className="px-4 py-2.5">Admin Reply</th>
              <th className="px-4 py-2.5">Submitted</th>
            </tr>
          </thead>
          <tbody className="divide-y divide-slate-100">
            {loading ? (
              <tr><td colSpan={6} className="px-4 py-6 text-center text-slate-400">Loading route requests…</td></tr>
            ) : filtered.length === 0 ? (
              <tr><td colSpan={6} className="px-4 py-6 text-center text-slate-400">No route requests found.</td></tr>
            ) : filtered.map(r => (
              <tr key={r.requestId}>
                <td className="px-4 py-2.5 font-mono text-xs font-semibold text-navy">{r.requestId}</td>
                <td className="px-4 py-2.5 font-medium">{r.source} → {r.destination}</td>
                <td className="px-4 py-2.5 text-xs text-slate-600">{r.preferredTime || 'Flexible'}</td>
                <td className="px-4 py-2.5">
                  <span className={`badge ${
                    r.status === 'APPROVED' ? 'badge-success' :
                    r.status === 'REJECTED' ? 'badge-danger' : 'badge-warning'
                  }`}>{r.status}</span>
                </td>
                <td className="px-4 py-2.5 text-xs text-slate-600">{r.adminReply || 'Awaiting review'}</td>
                <td className="px-4 py-2.5 text-xs text-slate-400">{r.timestamp}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </div>
  );
}
