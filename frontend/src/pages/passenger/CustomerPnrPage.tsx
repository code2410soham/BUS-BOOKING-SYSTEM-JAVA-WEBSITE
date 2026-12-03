import React, { useState } from 'react';
import { bookingApi } from '../../services/api';
import { QrCode, Search, CheckCircle2, XCircle, Bus as BusIcon } from 'lucide-react';

interface PnrLookupResp {
  pnr: string;
  bookingId: string;
  status: string;
  paymentStatus: string;
  date: string;
  busId: string;
  busName: string;
  source: string;
  destination: string;
  depTime: string;
  seatNumbers: number[];
  passengerCount: number;
}

export function CustomerPnrPage() {
  const [pnr, setPnr] = useState('');
  const [loading, setLoading] = useState(false);
  const [result, setResult] = useState<PnrLookupResp | null>(null);
  const [error, setError] = useState('');

  const handleLookup = async (e: React.FormEvent) => {
    e.preventDefault();
    const key = pnr.trim();
    if (!key) return;
    setLoading(true);
    setError('');
    setResult(null);
    try {
      const res = await bookingApi.lookupPnr(key);
      setResult(res.data);
    } catch {
      setError(`No ticket found for PNR "${key}". Please check the number and try again.`);
    } finally {
      setLoading(false);
    }
  };

  return (
    <div className="space-y-6">
      <div>
        <h2 className="page-title">Verify Ticket Status by PNR</h2>
        <p className="text-sm text-slate-500 mt-1">
          Check live reservation and payment status using your PNR. Only permitted non-private ticket details are displayed.
        </p>
      </div>

      <form onSubmit={handleLookup} className="card p-5 flex flex-col sm:flex-row gap-3 items-stretch sm:items-end">
        <div className="flex-1 max-w-md">
          <label className="label">Enter PNR Number</label>
          <div className="relative">
            <QrCode className="w-4 h-4 text-slate-400 absolute left-3 top-1/2 -translate-y-1/2" />
            <input
              className="input-field pl-9 uppercase"
              required
              placeholder="e.g. PNR-123456"
              value={pnr}
              onChange={e => setPnr(e.target.value)}
            />
          </div>
        </div>
        <button type="submit" disabled={loading} className="btn-primary inline-flex items-center justify-center gap-2">
          <Search className="w-4 h-4" />
          {loading ? 'Checking…' : 'Check Status'}
        </button>
      </form>

      {error && (
        <div className="p-4 bg-red-50 border border-red-200 text-red-700 rounded-lg text-sm flex items-center gap-2">
          <XCircle className="w-5 h-5 shrink-0" />
          <span>{error}</span>
        </div>
      )}

      {result && (
        <div className="card p-6 space-y-5">
          <div className={`p-4 rounded-lg border flex items-center gap-3 ${
            result.status === 'BOOKED'
              ? 'bg-emerald-50 border-emerald-200 text-emerald-900'
              : 'bg-red-50 border-red-200 text-red-900'
          }`}>
            {result.status === 'BOOKED' ? (
              <CheckCircle2 className="w-6 h-6 text-emerald-600 shrink-0" />
            ) : (
              <XCircle className="w-6 h-6 text-red-600 shrink-0" />
            )}
            <div>
              <div className="font-bold text-base">Ticket Status: {result.status}</div>
              <div className="text-xs opacity-80">PNR: <strong>{result.pnr}</strong> · Booking ID: <strong>{result.bookingId}</strong></div>
            </div>
          </div>

          <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 gap-4 text-sm">
            <div className="p-3 bg-slate-50 rounded-lg">
              <span className="text-xs text-slate-400 uppercase block">Bus</span>
              <span className="font-semibold text-charcoal inline-flex items-center gap-1.5 mt-0.5">
                <BusIcon className="w-4 h-4 text-accent" />
                {result.busName ? `${result.busName} (${result.busId})` : result.busId}
              </span>
            </div>
            <div className="p-3 bg-slate-50 rounded-lg">
              <span className="text-xs text-slate-400 uppercase block">Route</span>
              <span className="font-semibold text-navy mt-0.5 block">
                {result.source && result.destination ? `${result.source} → ${result.destination}` : '—'}
              </span>
            </div>
            <div className="p-3 bg-slate-50 rounded-lg">
              <span className="text-xs text-slate-400 uppercase block">Journey Date &amp; Departure</span>
              <span className="font-semibold text-charcoal mt-0.5 block">
                {result.date} {result.depTime ? `at ${result.depTime}` : ''}
              </span>
            </div>
            <div className="p-3 bg-slate-50 rounded-lg">
              <span className="text-xs text-slate-400 uppercase block">Assigned Seats</span>
              <span className="font-semibold text-navy mt-0.5 block">{result.seatNumbers.join(', ')}</span>
            </div>
            <div className="p-3 bg-slate-50 rounded-lg">
              <span className="text-xs text-slate-400 uppercase block">Passengers</span>
              <span className="font-semibold text-charcoal mt-0.5 block">{result.passengerCount}</span>
            </div>
            <div className="p-3 bg-slate-50 rounded-lg">
              <span className="text-xs text-slate-400 uppercase block">Payment Status</span>
              <span className="badge badge-info mt-1">{result.paymentStatus}</span>
            </div>
          </div>
        </div>
      )}
    </div>
  );
}
