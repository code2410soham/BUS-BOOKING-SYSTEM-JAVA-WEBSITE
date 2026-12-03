import React, { useState, useEffect } from 'react';
import { adminApi } from '../../services/api';
import { RouteRequest } from '../../types';
import { CheckCircle, XCircle, MessageSquare, Search, RefreshCw, CheckCircle2, AlertCircle } from 'lucide-react';

export function AdminRouteRequestsPage() {
  const [requests, setRequests] = useState<RouteRequest[]>([]);
  const [loading, setLoading] = useState(true);
  const [query, setQuery] = useState('');
  const [statusFilter, setStatusFilter] = useState('ALL');
  const [page, setPage] = useState(1);
  const pageSize = 12;

  const [replyState, setReplyState] = useState<Record<string, { text: string; open: boolean }>>({});
  const [msg, setMsg] = useState('');
  const [error, setError] = useState('');

  const load = () => {
    setLoading(true);
    adminApi.routeRequests()
      .then(r => setRequests(r.data))
      .catch(() => setError('Failed to load route requests.'))
      .finally(() => setLoading(false));
  };

  useEffect(() => { load(); }, []);

  const handleAction = async (requestId: string, status: 'APPROVED' | 'REJECTED') => {
    const reply = replyState[requestId]?.text || '';
    setMsg('');
    setError('');
    try {
      await adminApi.replyRouteRequest(requestId, { status, adminReply: reply });
      setMsg(`Route request ${requestId} marked as ${status}. Customer dashboard updated.`);
      setReplyState(prev => ({ ...prev, [requestId]: { text: '', open: false } }));
      load();
    } catch {
      setError('Failed to update route request.');
    }
  };

  const toggleReply = (requestId: string) => {
    setReplyState(prev => ({
      ...prev,
      [requestId]: { text: prev[requestId]?.text || '', open: !prev[requestId]?.open },
    }));
  };

  const filtered = requests.filter(r => {
    const matchStatus = statusFilter === 'ALL' || r.status === statusFilter;
    const q = query.trim().toLowerCase();
    const matchQ = !q ||
      r.requestId.toLowerCase().includes(q) ||
      r.username.toLowerCase().includes(q) ||
      r.source.toLowerCase().includes(q) ||
      r.destination.toLowerCase().includes(q);
    return matchStatus && matchQ;
  });

  const totalPages = Math.max(1, Math.ceil(filtered.length / pageSize));
  const paged = filtered.slice((page - 1) * pageSize, page * pageSize);

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h2 className="page-title">Review &amp; Approve Route Requests</h2>
          <p className="text-sm text-slate-500 mt-1">
            Review passenger-submitted route proposals. Approvals and replies immediately reflect on the requesting Customer's dashboard.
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
      {error && (
        <div className="p-3 bg-red-50 border border-red-200 text-red-700 rounded-lg text-sm flex items-center gap-2">
          <AlertCircle className="w-4 h-4 shrink-0" />
          <span>{error}</span>
        </div>
      )}

      <div className="card p-4 flex flex-col sm:flex-row gap-3 justify-between">
        <div className="relative flex-1 max-w-md">
          <Search className="w-4 h-4 text-slate-400 absolute left-3 top-1/2 -translate-y-1/2" />
          <input
            className="input-field pl-9"
            placeholder="Search Request ID, Username, Source, Destination…"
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
          <option value="APPROVED">APPROVED</option>
          <option value="REJECTED">REJECTED</option>
        </select>
      </div>

      <div className="card overflow-x-auto">
        <table className="w-full text-sm text-left">
          <thead className="bg-slate-50 border-b border-slate-100 text-xs uppercase text-slate-500">
            <tr>
              <th className="px-4 py-3">Request ID</th>
              <th className="px-4 py-3">Customer</th>
              <th className="px-4 py-3">Requested Route</th>
              <th className="px-4 py-3">Preferred Time &amp; Notes</th>
              <th className="px-4 py-3">Status</th>
              <th className="px-4 py-3">Admin Reply</th>
              <th className="px-4 py-3">Actions</th>
            </tr>
          </thead>
          <tbody className="divide-y divide-slate-100">
            {loading ? (
              <tr><td colSpan={7} className="px-4 py-8 text-center text-slate-400">Loading route requests…</td></tr>
            ) : paged.length === 0 ? (
              <tr><td colSpan={7} className="px-4 py-8 text-center text-slate-400">No route requests found.</td></tr>
            ) : paged.map(r => (
              <React.Fragment key={r.requestId}>
                <tr>
                  <td className="px-4 py-3 font-mono text-xs font-semibold text-navy">{r.requestId}</td>
                  <td className="px-4 py-3 font-medium">{r.username}</td>
                  <td className="px-4 py-3">{r.source} → {r.destination}</td>
                  <td className="px-4 py-3 text-xs text-slate-600 max-w-xs">
                    <div>Time: {r.preferredTime || 'Flexible'}</div>
                    {r.notes && <div className="text-slate-400 truncate">{r.notes}</div>}
                  </td>
                  <td className="px-4 py-3">
                    <span className={`badge ${
                      r.status === 'APPROVED' ? 'badge-success' :
                      r.status === 'REJECTED' ? 'badge-danger' : 'badge-warning'
                    }`}>{r.status}</span>
                  </td>
                  <td className="px-4 py-3 text-xs text-slate-500 max-w-[200px] truncate">{r.adminReply || '—'}</td>
                  <td className="px-4 py-3">
                    {r.status === 'PENDING' ? (
                      <div className="flex items-center gap-1.5">
                        <button
                          onClick={() => handleAction(r.requestId, 'APPROVED')}
                          className="p-1.5 rounded bg-emerald-50 hover:bg-emerald-100 text-emerald-700"
                          title="Approve"
                        >
                          <CheckCircle className="w-4 h-4" />
                        </button>
                        <button
                          onClick={() => handleAction(r.requestId, 'REJECTED')}
                          className="p-1.5 rounded bg-red-50 hover:bg-red-100 text-red-700"
                          title="Reject"
                        >
                          <XCircle className="w-4 h-4" />
                        </button>
                        <button
                          onClick={() => toggleReply(r.requestId)}
                          className="p-1.5 rounded bg-slate-100 hover:bg-slate-200 text-slate-600"
                          title="Add Admin Reply"
                        >
                          <MessageSquare className="w-4 h-4" />
                        </button>
                      </div>
                    ) : (
                      <span className="text-xs text-slate-400">Reviewed</span>
                    )}
                  </td>
                </tr>
                {replyState[r.requestId]?.open && (
                  <tr>
                    <td colSpan={7} className="px-4 pb-3 bg-slate-50/70">
                      <div className="flex gap-2 items-start pt-2">
                        <textarea
                          className="input-field text-sm flex-1 h-16 resize-none"
                          placeholder="Enter admin reply for the customer…"
                          value={replyState[r.requestId]?.text || ''}
                          onChange={e => setReplyState(prev => ({
                            ...prev,
                            [r.requestId]: { ...prev[r.requestId], text: e.target.value },
                          }))}
                        />
                        <div className="flex flex-col gap-1">
                          <button
                            onClick={() => handleAction(r.requestId, 'APPROVED')}
                            className="text-xs px-3 py-1.5 bg-emerald-600 text-white rounded hover:bg-emerald-700"
                          >
                            Approve
                          </button>
                          <button
                            onClick={() => handleAction(r.requestId, 'REJECTED')}
                            className="text-xs px-3 py-1.5 bg-red-600 text-white rounded hover:bg-red-700"
                          >
                            Reject
                          </button>
                        </div>
                      </div>
                    </td>
                  </tr>
                )}
              </React.Fragment>
            ))}
          </tbody>
        </table>
        <div className="px-4 py-3 border-t border-slate-100 flex items-center justify-between text-xs text-slate-500">
          <span>Page {page} of {totalPages} ({filtered.length} requests)</span>
          <div className="flex gap-2">
            <button disabled={page <= 1} onClick={() => setPage(p => p - 1)} className="btn-secondary px-3 py-1 text-xs">Prev</button>
            <button disabled={page >= totalPages} onClick={() => setPage(p => p + 1)} className="btn-secondary px-3 py-1 text-xs">Next</button>
          </div>
        </div>
      </div>
    </div>
  );
}
