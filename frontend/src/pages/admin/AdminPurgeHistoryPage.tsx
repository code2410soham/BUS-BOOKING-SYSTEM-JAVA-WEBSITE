import React, { useState, useEffect } from 'react';
import { adminApi } from '../../services/api';
import { Booking } from '../../types';
import { Trash2, ShieldAlert, AlertTriangle, CheckCircle2 } from 'lucide-react';

const REQUIRED_PHRASE = 'PURGE BOOKING HISTORY';

export function AdminPurgeHistoryPage() {
  const [bookings, setBookings] = useState<Booking[]>([]);
  const [loading, setLoading] = useState(true);

  const [scope, setScope] = useState<'CANCELLED_ONLY' | 'COMPLETED_PAST' | 'ALL_BOOKINGS'>('CANCELLED_ONLY');
  const [reason, setReason] = useState('');
  const [confirmOpen, setConfirmOpen] = useState(false);
  const [confirmPhrase, setConfirmPhrase] = useState('');
  const [purging, setPurging] = useState(false);
  const [result, setResult] = useState<any>(null);
  const [error, setError] = useState('');

  const load = () => {
    setLoading(true);
    adminApi.allBookings()
      .then(r => setBookings(r.data))
      .catch(() => setError('Failed to load booking counts.'))
      .finally(() => setLoading(false));
  };

  useEffect(() => { load(); }, []);

  const today = new Date().toISOString().slice(0, 10);
  const cancelledCount = bookings.filter(b => b.status === 'CANCELLED').length;
  const pastCount = bookings.filter(b => b.date && b.date < today).length;
  const targetCount = scope === 'ALL_BOOKINGS' ? bookings.length : scope === 'CANCELLED_ONLY' ? cancelledCount : pastCount;

  const handlePurge = async (e: React.FormEvent) => {
    e.preventDefault();
    if (confirmPhrase.trim() !== REQUIRED_PHRASE) {
      setError(`Please type "${REQUIRED_PHRASE}" exactly to confirm.`);
      return;
    }
    setPurging(true);
    setError('');
    setResult(null);
    try {
      const res = await adminApi.purgeHistory({
        scope,
        confirmPhrase: confirmPhrase.trim(),
        reason: reason.trim() || 'Admin maintenance purge',
      });
      setResult(res.data);
      setConfirmOpen(false);
      setConfirmPhrase('');
      setReason('');
      load();
    } catch (err: any) {
      setError(err.response?.data?.error || 'Purge operation failed.');
    } finally {
      setPurging(false);
    }
  };

  return (
    <div className="space-y-6">
      <div>
        <h2 className="page-title">Purge All Booking History</h2>
        <p className="text-sm text-slate-500 mt-1">
          Safely archive and purge historical booking records. A timestamped backup is automatically created on the server before any data is removed.
        </p>
      </div>

      {/* Safety Notice */}
      <div className="p-4 bg-amber-50 border border-amber-200 rounded-lg flex items-start gap-3 text-sm text-amber-900">
        <ShieldAlert className="w-5 h-5 text-amber-600 shrink-0 mt-0.5" />
        <div>
          <div className="font-semibold">Automatic Backup &amp; Audit Protection</div>
          <p className="text-xs mt-1 text-amber-800">
            Before purging, the backend copies <code className="bg-white/70 px-1 rounded">bookings.txt</code>,{' '}
            <code className="bg-white/70 px-1 rounded">payments.txt</code>,{' '}
            <code className="bg-white/70 px-1 rounded">cancellations.txt</code>, and{' '}
            <code className="bg-white/70 px-1 rounded">whatsapp_deliveries.txt</code> to a timestamped backup directory and logs the action in the Security Audit Log.
          </p>
        </div>
      </div>

      {result && (
        <div className="p-4 bg-emerald-50 border border-emerald-200 text-emerald-900 rounded-lg text-sm space-y-1">
          <div className="flex items-center gap-2 font-semibold">
            <CheckCircle2 className="w-5 h-5 text-emerald-600" />
            <span>{result.message}</span>
          </div>
          <div className="text-xs text-emerald-800">
            Scope: <strong>{result.scope}</strong> · Purged Bookings: <strong>{result.purgedBookings}</strong> ·
            Purged Payments: <strong>{result.purgedPayments}</strong> · Remaining Bookings: <strong>{result.remainingBookings}</strong>
          </div>
          <div className="text-xs font-mono text-emerald-700 break-all">Backup: {result.backupPath}</div>
        </div>
      )}

      {error && !confirmOpen && (
        <div className="p-3 bg-red-50 border border-red-200 text-red-700 rounded-lg text-sm">{error}</div>
      )}

      <div className="card p-6 space-y-5">
        <div className="grid grid-cols-1 sm:grid-cols-3 gap-4">
          <div className="p-4 bg-slate-50 rounded-lg border border-slate-200">
            <div className="text-xs text-slate-500 uppercase">Total Bookings</div>
            <div className="text-2xl font-bold text-charcoal mt-1">{loading ? '…' : bookings.length}</div>
          </div>
          <div className="p-4 bg-slate-50 rounded-lg border border-slate-200">
            <div className="text-xs text-slate-500 uppercase">Cancelled Bookings</div>
            <div className="text-2xl font-bold text-red-600 mt-1">{loading ? '…' : cancelledCount}</div>
          </div>
          <div className="p-4 bg-slate-50 rounded-lg border border-slate-200">
            <div className="text-xs text-slate-500 uppercase">Past-Date Bookings</div>
            <div className="text-2xl font-bold text-navy mt-1">{loading ? '…' : pastCount}</div>
          </div>
        </div>

        <div>
          <label className="label">Select Purge Scope *</label>
          <div className="grid grid-cols-1 sm:grid-cols-3 gap-3 mt-1">
            {[
              { id: 'CANCELLED_ONLY', title: 'Cancelled Bookings Only', desc: `${cancelledCount} cancelled record(s)` },
              { id: 'COMPLETED_PAST', title: 'Past-Date Journeys', desc: `${pastCount} record(s) before ${today}` },
              { id: 'ALL_BOOKINGS', title: 'All Booking History', desc: `All ${bookings.length} booking record(s)` },
            ].map(opt => (
              <button
                key={opt.id}
                type="button"
                onClick={() => setScope(opt.id as any)}
                className={`p-4 rounded-lg border text-left transition-colors ${
                  scope === opt.id
                    ? 'border-red-500 bg-red-50/60'
                    : 'border-slate-200 bg-white hover:bg-slate-50'
                }`}
              >
                <div className="font-semibold text-sm text-charcoal">{opt.title}</div>
                <div className="text-xs text-slate-500 mt-1">{opt.desc}</div>
              </button>
            ))}
          </div>
        </div>

        <div>
          <label className="label">Audit Reason (optional)</label>
          <input
            className="input-field max-w-lg"
            placeholder="e.g. End-of-semester cleanup"
            value={reason}
            onChange={e => setReason(e.target.value)}
          />
        </div>

        <button
          type="button"
          disabled={targetCount === 0}
          onClick={() => { setError(''); setConfirmPhrase(''); setConfirmOpen(true); }}
          className="btn-danger inline-flex items-center gap-2"
        >
          <Trash2 className="w-4 h-4" />
          Purge {targetCount} Record(s) ({scope})
        </button>
      </div>

      {/* Strong Confirmation Modal */}
      {confirmOpen && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/50 p-4">
          <form onSubmit={handlePurge} className="bg-white rounded-lg max-w-md w-full p-6 shadow-xl space-y-4">
            <div className="flex items-center gap-3">
              <div className="p-2 rounded-full bg-red-100 text-red-600">
                <AlertTriangle className="w-5 h-5" />
              </div>
              <div>
                <h3 className="text-lg font-semibold text-charcoal">Confirm Destructive Purge</h3>
                <p className="text-xs text-slate-500">Scope: {scope} ({targetCount} booking(s))</p>
              </div>
            </div>

            {error && <div className="p-2.5 bg-red-50 border border-red-200 text-red-700 rounded text-xs">{error}</div>}

            <p className="text-sm text-slate-600">
              A server-side backup will be created first. To proceed, type{' '}
              <strong className="font-mono text-red-700">{REQUIRED_PHRASE}</strong> below:
            </p>

            <input
              required
              className="input-field font-mono"
              placeholder={REQUIRED_PHRASE}
              value={confirmPhrase}
              onChange={e => setConfirmPhrase(e.target.value)}
            />

            <div className="flex justify-end gap-2 pt-2">
              <button type="button" onClick={() => setConfirmOpen(false)} className="btn-secondary text-sm" disabled={purging}>
                Cancel
              </button>
              <button
                type="submit"
                disabled={purging || confirmPhrase.trim() !== REQUIRED_PHRASE}
                className="btn-danger text-sm"
              >
                {purging ? 'Backing up & Purging…' : 'Execute Purge'}
              </button>
            </div>
          </form>
        </div>
      )}
    </div>
  );
}
