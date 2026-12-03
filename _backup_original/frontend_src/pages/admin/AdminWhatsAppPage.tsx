import React, { useState, useEffect } from 'react';
import { Link } from 'react-router-dom';
import { whatsappApi } from '../../services/api';
import { WhatsAppDelivery } from '../../types';
import { RefreshCw, Send } from 'lucide-react';

export function AdminWhatsAppPage() {
  const [deliveries, setDeliveries] = useState<WhatsAppDelivery[]>([]);
  const [loading, setLoading] = useState(true);
  const [notice, setNotice] = useState('');

  const load = () => {
    setLoading(true);
    whatsappApi.allDeliveries().then(r => setDeliveries(r.data)).finally(() => setLoading(false));
  };

  useEffect(() => { load(); }, []);

  const handleRetry = async (d: WhatsAppDelivery) => {
    setNotice('');
    try {
      const res = await whatsappApi.send(d.bookingId, d.phone, true);
      setNotice(`Re-queued delivery ${res.data.deliveryId} for ${d.bookingId}.`);
      load();
    } catch {
      setNotice('Failed to re-queue delivery.');
    }
  };

  return (
    <div className="max-w-7xl mx-auto px-4 py-10">
      <div className="flex items-center justify-between mb-6">
        <div>
          <Link to="/admin" className="text-xs text-slate-400 hover:text-accent">← Back</Link>
          <h1 className="page-title mt-1">WhatsApp Desktop Delivery Queue</h1>
          <p className="text-xs text-slate-500">
            Tasks queued here are picked up by the authorized local WhatsApp Bridge Agent (wa-bridge.jar).
          </p>
        </div>
        <button onClick={load} className="btn-secondary text-xs inline-flex items-center gap-1.5">
          <RefreshCw className="w-3.5 h-3.5" /> Refresh
        </button>
      </div>

      {notice && <div className="mb-4 p-3 bg-blue-50 border border-blue-100 rounded text-blue-800 text-sm">{notice}</div>}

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
            ) : deliveries.length === 0 ? (
              <tr><td colSpan={8} className="px-4 py-8 text-center text-slate-400">No WhatsApp deliveries recorded.</td></tr>
            ) : deliveries.map(d => (
              <tr key={d.deliveryId}>
                <td className="px-4 py-3 font-medium">{d.deliveryId}</td>
                <td className="px-4 py-3">{d.bookingId}</td>
                <td className="px-4 py-3">{d.phone}</td>
                <td className="px-4 py-3">
                  <span className={`badge ${d.status === 'SENT' ? 'badge-success' : d.status === 'QUEUED' ? 'badge-info' : d.status === 'FAILED' ? 'badge-danger' : 'badge-neutral'}`}>
                    {d.status}
                  </span>
                </td>
                <td className="px-4 py-3">{d.attemptCount}</td>
                <td className="px-4 py-3 text-xs text-slate-500">{d.lastAttempt}</td>
                <td className="px-4 py-3 text-xs text-slate-500">{d.notes}</td>
                <td className="px-4 py-3">
                  <button onClick={() => handleRetry(d)} className="btn-secondary text-xs px-2.5 py-1 inline-flex items-center gap-1">
                    <Send className="w-3 h-3" /> Retry
                  </button>
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </div>
  );
}
