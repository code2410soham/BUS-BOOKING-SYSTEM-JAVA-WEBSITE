import React, { useState, useEffect } from 'react';
import { useSearchParams } from 'react-router-dom';
import { busApi } from '../../services/api';
import { Bus } from '../../types';
import { PowerOff, Trash2, CheckCircle2, AlertTriangle, Search, RotateCw } from 'lucide-react';

export function AdminDeactivateBusPage() {
  const [searchParams] = useSearchParams();
  const highlightId = searchParams.get('busId') || '';

  const [buses, setBuses] = useState<Bus[]>([]);
  const [bookingCounts, setBookingCounts] = useState<Record<string, number>>({});
  const [loading, setLoading] = useState(true);
  const [query, setQuery] = useState(highlightId);
  const [msg, setMsg] = useState('');
  const [error, setError] = useState('');
  const [confirmBus, setConfirmBus] = useState<Bus | null>(null);
  const [processing, setProcessing] = useState(false);

  const load = () => {
    setLoading(true);
    Promise.all([busApi.getAll(), busApi.bookingCounts().catch(() => ({ data: {} }))])
      .then(([bRes, cRes]) => {
        setBuses(bRes.data);
        setBookingCounts(cRes.data || {});
      })
      .catch(() => setError('Failed to load fleet data.'))
      .finally(() => setLoading(false));
  };

  useEffect(() => { load(); }, []);

  const handleConfirmAction = async () => {
    if (!confirmBus) return;
    setProcessing(true);
    setMsg('');
    setError('');
    try {
      const res = await busApi.delete(confirmBus.busId);
      setMsg(res.data?.message || `Action completed for ${confirmBus.busId}.`);
      setConfirmBus(null);
      load();
    } catch (err: any) {
      setError(err.response?.data?.error || 'Action failed.');
    } finally {
      setProcessing(false);
    }
  };

  const handleReactivate = async (busId: string) => {
    setMsg('');
    setError('');
    try {
      await busApi.activate(busId);
      setMsg(`Bus ${busId} reactivated (ACTIVE).`);
      load();
    } catch {
      setError('Failed to reactivate bus.');
    }
  };

  const filtered = buses.filter(b => {
    const q = query.trim().toLowerCase();
    return !q ||
      b.busId.toLowerCase().includes(q) ||
      b.busName.toLowerCase().includes(q) ||
      b.source.toLowerCase().includes(q) ||
      b.destination.toLowerCase().includes(q);
  });

  return (
    <div className="space-y-6">
      <div>
        <h2 className="page-title">Delete / Deactivate Bus Schedule</h2>
        <p className="text-sm text-slate-500 mt-1">
          Buses with existing booking references are never physically deleted—they are safely deactivated (<code className="text-xs bg-slate-100 px-1 rounded">INACTIVE</code>) to preserve booking &amp; ticket history.
        </p>
      </div>

      {msg && (
        <div className="p-3 bg-emerald-50 border border-emerald-200 text-emerald-800 rounded-lg text-sm flex items-center gap-2">
          <CheckCircle2 className="w-4 h-4 shrink-0" />
          <span>{msg}</span>
        </div>
      )}
      {error && (
        <div className="p-3 bg-red-50 border border-red-200 text-red-700 rounded-lg text-sm">{error}</div>
      )}

      <div className="card p-4">
        <div className="relative max-w-md">
          <Search className="w-4 h-4 text-slate-400 absolute left-3 top-1/2 -translate-y-1/2" />
          <input
            className="input-field pl-9"
            placeholder="Filter by Bus ID, name, or route…"
            value={query}
            onChange={e => setQuery(e.target.value)}
          />
        </div>
      </div>

      <div className="card overflow-x-auto">
        <table className="w-full text-sm text-left">
          <thead className="bg-slate-50 border-b border-slate-100 text-xs uppercase text-slate-500">
            <tr>
              <th className="px-4 py-3">Bus ID</th>
              <th className="px-4 py-3">Name</th>
              <th className="px-4 py-3">Route</th>
              <th className="px-4 py-3">Status</th>
              <th className="px-4 py-3">Booking Refs</th>
              <th className="px-4 py-3">Safe Action</th>
            </tr>
          </thead>
          <tbody className="divide-y divide-slate-100">
            {loading ? (
              <tr><td colSpan={6} className="px-4 py-8 text-center text-slate-400">Loading buses…</td></tr>
            ) : filtered.length === 0 ? (
              <tr><td colSpan={6} className="px-4 py-8 text-center text-slate-400">No matching buses found.</td></tr>
            ) : filtered.map(b => {
              const refs = bookingCounts[b.busId] || 0;
              return (
                <tr key={b.busId}>
                  <td className="px-4 py-3 font-mono text-xs font-semibold text-navy">{b.busId}</td>
                  <td className="px-4 py-3 font-medium">{b.busName}</td>
                  <td className="px-4 py-3">{b.source} → {b.destination}</td>
                  <td className="px-4 py-3">
                    <span className={`badge ${b.status === 'ACTIVE' ? 'badge-success' : 'badge-danger'}`}>
                      {b.status}
                    </span>
                  </td>
                  <td className="px-4 py-3">
                    {refs > 0 ? (
                      <span className="badge badge-info">{refs} booking(s)</span>
                    ) : (
                      <span className="text-xs text-slate-400">0 refs</span>
                    )}
                  </td>
                  <td className="px-4 py-3">
                    <div className="flex items-center gap-2">
                      {b.status === 'INACTIVE' ? (
                        <button
                          onClick={() => handleReactivate(b.busId)}
                          className="btn-secondary text-xs px-3 py-1.5 inline-flex items-center gap-1.5"
                        >
                          <RotateCw className="w-3.5 h-3.5 text-emerald-600" /> Reactivate
                        </button>
                      ) : (
                        <button
                          onClick={() => setConfirmBus(b)}
                          className={`text-xs px-3 py-1.5 rounded font-semibold inline-flex items-center gap-1.5 ${
                            refs > 0
                              ? 'bg-amber-50 text-amber-800 border border-amber-200 hover:bg-amber-100'
                              : 'bg-red-50 text-red-700 border border-red-200 hover:bg-red-100'
                          }`}
                        >
                          {refs > 0 ? (
                            <><PowerOff className="w-3.5 h-3.5" /> Deactivate Safely</>
                          ) : (
                            <><Trash2 className="w-3.5 h-3.5" /> Delete Schedule</>
                          )}
                        </button>
                      )}
                    </div>
                  </td>
                </tr>
              );
            })}
          </tbody>
        </table>
      </div>

      {/* Confirmation Modal */}
      {confirmBus && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/50 p-4">
          <div className="bg-white rounded-lg max-w-md w-full p-6 shadow-xl space-y-4">
            <div className="flex items-center gap-3">
              <div className="p-2 rounded-full bg-amber-100 text-amber-700">
                <AlertTriangle className="w-5 h-5" />
              </div>
              <h3 className="text-lg font-semibold text-charcoal">
                {(bookingCounts[confirmBus.busId] || 0) > 0
                  ? 'Confirm Safe Deactivation'
                  : 'Confirm Schedule Deletion'}
              </h3>
            </div>
            <p className="text-sm text-slate-600">
              {(bookingCounts[confirmBus.busId] || 0) > 0 ? (
                <>
                  Bus <strong>{confirmBus.busId} ({confirmBus.busName})</strong> has{' '}
                  <strong>{bookingCounts[confirmBus.busId]}</strong> existing booking reference(s).
                  It will be marked <strong>INACTIVE</strong> so it no longer appears in Customer search or Operator availability, while preserving all historical bookings.
                </>
              ) : (
                <>
                  Bus <strong>{confirmBus.busId} ({confirmBus.busName})</strong> has 0 booking references and will be permanently deleted.
                </>
              )}
            </p>
            <div className="flex justify-end gap-2 pt-2">
              <button
                type="button"
                onClick={() => setConfirmBus(null)}
                className="btn-secondary text-sm"
                disabled={processing}
              >
                Cancel
              </button>
              <button
                type="button"
                onClick={handleConfirmAction}
                disabled={processing}
                className="btn-danger text-sm"
              >
                {processing ? 'Processing…' : 'Confirm'}
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
}
