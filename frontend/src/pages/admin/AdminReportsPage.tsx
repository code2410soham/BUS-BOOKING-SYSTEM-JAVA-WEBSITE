import React, { useState, useEffect } from 'react';
import { Link } from 'react-router-dom';
import { adminApi } from '../../services/api';
import { CancellationRecord, Payment, RouteRequest } from '../../types';
import { CheckCircle, XCircle, MessageSquare } from 'lucide-react';

export function AdminReportsPage() {
  const [rev, setRev] = useState<{ revenueByBus: Record<string, number>; totalGross: number; totalCancels: number; totalRefunds: number } | null>(null);
  const [payments, setPayments] = useState<Payment[]>([]);
  const [cancels, setCancels] = useState<CancellationRecord[]>([]);
  const [routeReqs, setRouteReqs] = useState<RouteRequest[]>([]);
  const [replyState, setReplyState] = useState<Record<string, { text: string; open: boolean }>>({});
  const [actionMsg, setActionMsg] = useState('');

  const loadAll = () => {
    Promise.all([
      adminApi.revenueReport(),
      adminApi.allPayments(),
      adminApi.allCancellations(),
      adminApi.routeRequests(),
    ]).then(([r1, r2, r3, r4]) => {
      setRev(r1.data);
      setPayments(r2.data);
      setCancels(r3.data);
      setRouteReqs(r4.data);
    });
  };

  useEffect(() => { loadAll(); }, []);

  const handleRouteAction = async (requestId: string, status: 'APPROVED' | 'REJECTED') => {
    const reply = replyState[requestId]?.text || '';
    try {
      await adminApi.replyRouteRequest(requestId, { status, adminReply: reply });
      setActionMsg(`Request ${requestId} marked as ${status}.`);
      setReplyState(prev => ({ ...prev, [requestId]: { text: '', open: false } }));
      loadAll();
      setTimeout(() => setActionMsg(''), 3000);
    } catch {
      setActionMsg('Action failed. Please try again.');
    }
  };

  const toggleReply = (requestId: string) => {
    setReplyState(prev => ({
      ...prev,
      [requestId]: { text: prev[requestId]?.text || '', open: !prev[requestId]?.open }
    }));
  };

  return (
    <div className="max-w-7xl mx-auto px-4 py-10 space-y-8">
      <div>
        <Link to="/admin" className="text-xs text-slate-400 hover:text-accent">← Admin Console</Link>
        <h1 className="page-title mt-1">Financial Reports &amp; Logs</h1>
      </div>

      {actionMsg && (
        <div className="p-3 bg-green-50 border border-green-200 text-green-700 rounded text-sm">{actionMsg}</div>
      )}

      {rev && (
        <div className="grid grid-cols-1 sm:grid-cols-3 gap-4">
          <div className="card p-5">
            <span className="text-xs text-slate-400 uppercase">Total Gross Revenue</span>
            <div className="text-2xl font-bold text-charcoal mt-1">₹{rev.totalGross.toFixed(2)}</div>
          </div>
          <div className="card p-5">
            <span className="text-xs text-slate-400 uppercase">Total Cancellations</span>
            <div className="text-2xl font-bold text-charcoal mt-1">{rev.totalCancels}</div>
          </div>
          <div className="card p-5">
            <span className="text-xs text-slate-400 uppercase">Total Refunds Issued</span>
            <div className="text-2xl font-bold text-red-600 mt-1">₹{rev.totalRefunds.toFixed(2)}</div>
          </div>
        </div>
      )}

      {rev && (
        <div className="card p-6">
          <h2 className="section-title mb-4">Revenue by Bus</h2>
          <table className="w-full text-sm text-left">
            <thead className="bg-slate-50 border-b border-slate-100 text-xs uppercase text-slate-500">
              <tr><th className="px-4 py-2">Bus ID</th><th className="px-4 py-2">Confirmed Revenue</th></tr>
            </thead>
            <tbody className="divide-y divide-slate-100">
              {Object.entries(rev.revenueByBus).map(([busId, amt]) => (
                <tr key={busId}><td className="px-4 py-2 font-medium">{busId}</td><td className="px-4 py-2">₹{amt.toFixed(2)}</td></tr>
              ))}
            </tbody>
          </table>
        </div>
      )}

      <div className="card p-6 overflow-x-auto">
        <h2 className="section-title mb-4">Recent Payments ({payments.length})</h2>
        <table className="w-full text-sm text-left">
          <thead className="bg-slate-50 border-b border-slate-100 text-xs uppercase text-slate-500">
            <tr><th className="px-4 py-2">Ref</th><th className="px-4 py-2">Booking</th><th className="px-4 py-2">User</th><th className="px-4 py-2">Method</th><th className="px-4 py-2">Amount</th><th className="px-4 py-2">Status</th></tr>
          </thead>
          <tbody className="divide-y divide-slate-100">
            {payments.slice(0, 20).map(p => (
              <tr key={p.paymentRef}>
                <td className="px-4 py-2 font-medium">{p.paymentRef}</td>
                <td className="px-4 py-2">{p.bookingId}</td>
                <td className="px-4 py-2">{p.username}</td>
                <td className="px-4 py-2">{p.method}</td>
                <td className="px-4 py-2">₹{p.amount.toFixed(2)}</td>
                <td className="px-4 py-2"><span className="badge badge-info">{p.status}</span></td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>

      <div className="card p-6 overflow-x-auto">
        <h2 className="section-title mb-4">Cancellation Records ({cancels.length})</h2>
        <table className="w-full text-sm text-left">
          <thead className="bg-slate-50 border-b border-slate-100 text-xs uppercase text-slate-500">
            <tr><th className="px-4 py-2">Ref</th><th className="px-4 py-2">Booking</th><th className="px-4 py-2">Refund</th><th className="px-4 py-2">Status</th><th className="px-4 py-2">Reason</th></tr>
          </thead>
          <tbody className="divide-y divide-slate-100">
            {cancels.slice(0, 20).map(c => (
              <tr key={c.cancelRef}>
                <td className="px-4 py-2 font-medium">{c.cancelRef}</td>
                <td className="px-4 py-2">{c.bookingId}</td>
                <td className="px-4 py-2">₹{c.refundAmount.toFixed(2)}</td>
                <td className="px-4 py-2"><span className="badge badge-success">{c.refundStatus}</span></td>
                <td className="px-4 py-2 text-slate-500">{c.reason}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>

      {/* Route Requests – with approve/reject + admin reply */}
      <div className="card p-6">
        <h2 className="section-title mb-4">Route Requests ({routeReqs.length})</h2>
        <div className="overflow-x-auto">
          <table className="w-full text-sm text-left">
            <thead className="bg-slate-50 border-b border-slate-100 text-xs uppercase text-slate-500">
              <tr>
                <th className="px-4 py-2">ID</th>
                <th className="px-4 py-2">User</th>
                <th className="px-4 py-2">Route</th>
                <th className="px-4 py-2">Time</th>
                <th className="px-4 py-2">Status</th>
                <th className="px-4 py-2">Admin Reply</th>
                <th className="px-4 py-2">Actions</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100">
              {routeReqs.map(r => (
                <React.Fragment key={r.requestId}>
                  <tr>
                    <td className="px-4 py-2 font-medium text-xs">{r.requestId}</td>
                    <td className="px-4 py-2">{r.username}</td>
                    <td className="px-4 py-2">{r.source} → {r.destination}</td>
                    <td className="px-4 py-2 text-slate-500 text-xs">{r.preferredTime || '—'}</td>
                    <td className="px-4 py-2">
                      <span className={`badge ${
                        r.status === 'APPROVED' ? 'badge-success' :
                        r.status === 'REJECTED' ? 'badge-danger'  : 'badge-neutral'
                      }`}>{r.status}</span>
                    </td>
                    <td className="px-4 py-2 text-slate-500 text-xs max-w-[180px] truncate">
                      {(r as any).adminReply || '—'}
                    </td>
                    <td className="px-4 py-2">
                      {r.status === 'PENDING' && (
                        <div className="flex items-center gap-2">
                          <button
                            onClick={() => handleRouteAction(r.requestId, 'APPROVED')}
                            className="p-1.5 rounded bg-green-50 hover:bg-green-100 text-green-700"
                            title="Approve"
                          >
                            <CheckCircle className="w-4 h-4" />
                          </button>
                          <button
                            onClick={() => handleRouteAction(r.requestId, 'REJECTED')}
                            className="p-1.5 rounded bg-red-50 hover:bg-red-100 text-red-700"
                            title="Reject"
                          >
                            <XCircle className="w-4 h-4" />
                          </button>
                          <button
                            onClick={() => toggleReply(r.requestId)}
                            className="p-1.5 rounded bg-slate-100 hover:bg-slate-200 text-slate-600"
                            title="Add reply"
                          >
                            <MessageSquare className="w-4 h-4" />
                          </button>
                        </div>
                      )}
                    </td>
                  </tr>
                  {/* Admin reply input row */}
                  {replyState[r.requestId]?.open && (
                    <tr>
                      <td colSpan={7} className="px-4 pb-3">
                        <div className="flex gap-2 items-start">
                          <textarea
                            className="input-field text-sm flex-1 h-16 resize-none"
                            placeholder="Optional admin reply message..."
                            value={replyState[r.requestId]?.text || ''}
                            onChange={e => setReplyState(prev => ({
                              ...prev,
                              [r.requestId]: { ...prev[r.requestId], text: e.target.value }
                            }))}
                          />
                          <div className="flex flex-col gap-1">
                            <button
                              onClick={() => handleRouteAction(r.requestId, 'APPROVED')}
                              className="text-xs px-3 py-1.5 bg-green-600 text-white rounded hover:bg-green-700"
                            >Approve</button>
                            <button
                              onClick={() => handleRouteAction(r.requestId, 'REJECTED')}
                              className="text-xs px-3 py-1.5 bg-red-600 text-white rounded hover:bg-red-700"
                            >Reject</button>
                          </div>
                        </div>
                      </td>
                    </tr>
                  )}
                </React.Fragment>
              ))}
            </tbody>
          </table>
        </div>
      </div>
    </div>
  );
}
