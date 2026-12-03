import React, { useState, useEffect } from 'react';
import { useSearchParams } from 'react-router-dom';
import { bookingApi } from '../services/api';
import { Search, Ticket } from 'lucide-react';

interface PnrResult {
  pnr: string;
  bookingId: string;
  status: string;
  paymentStatus: string;
  date: string;
  busId: string;
  seatNumbers: number[];
  passengerCount: number;
}

export function PNRLookupPage() {
  const [searchParams] = useSearchParams();
  const [pnr, setPnr] = useState(searchParams.get('code') || '');
  const [result, setResult] = useState<PnrResult | null>(null);
  const [error, setError] = useState('');
  const [loading, setLoading] = useState(false);

  const performLookup = async (code: string) => {
    const cleaned = code.trim().toUpperCase();
    if (!cleaned) {
      setError('Please enter a valid PNR (e.g. PNR-20261124-48291).');
      return;
    }
    setLoading(true);
    setError('');
    setResult(null);
    try {
      const res = await bookingApi.lookupPnr(cleaned);
      setResult(res.data);
    } catch {
      setError('No reservation found for this PNR. Please verify the number and try again.');
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    const initial = searchParams.get('code');
    if (initial) performLookup(initial);
  }, []);

  const handleLookup = (e: React.FormEvent) => {
    e.preventDefault();
    performLookup(pnr);
  };

  return (
    <div className="max-w-2xl mx-auto px-4 py-12">
      <div className="text-center mb-8">
        <div className="inline-flex p-3 bg-navy rounded-lg mb-3">
          <Ticket className="w-6 h-6 text-white" />
        </div>
        <h1 className="page-title">PNR & Ticket Verification</h1>
        <p className="text-slate-500 text-sm mt-1">
          Enter your PNR number to verify booking status and seat allocation.
        </p>
      </div>

      <div className="card p-6 mb-6">
        <form onSubmit={handleLookup} className="flex flex-col sm:flex-row gap-3">
          <input
            type="text"
            className="input-field flex-1 uppercase"
            placeholder="PNR-YYYYMMDD-NNNNN"
            value={pnr}
            onChange={e => setPnr(e.target.value)}
          />
          <button type="submit" className="btn-primary flex items-center justify-center gap-2" disabled={loading}>
            <Search className="w-4 h-4" />
            {loading ? 'Checking…' : 'Check Status'}
          </button>
        </form>
        {error && <p className="text-red-600 text-sm mt-3">{error}</p>}
      </div>

      {result && (
        <div className="card p-6">
          <div className="flex items-center justify-between mb-4 pb-4 border-b border-slate-100">
            <div>
              <span className="text-xs text-slate-400 uppercase tracking-wide block">PNR</span>
              <span className="text-lg font-bold text-navy">{result.pnr}</span>
            </div>
            <span className={`badge ${result.status === 'BOOKED' ? 'badge-success' : 'badge-danger'}`}>
              {result.status}
            </span>
          </div>
          <div className="grid grid-cols-2 gap-4 text-sm">
            <div><span className="text-slate-400 block text-xs">Booking ID</span><span className="font-medium">{result.bookingId}</span></div>
            <div><span className="text-slate-400 block text-xs">Bus ID</span><span className="font-medium">{result.busId}</span></div>
            <div><span className="text-slate-400 block text-xs">Journey Date</span><span className="font-medium">{result.date}</span></div>
            <div><span className="text-slate-400 block text-xs">Payment Status</span><span className="font-medium">{result.paymentStatus}</span></div>
            <div><span className="text-slate-400 block text-xs">Seats</span><span className="font-medium">{result.seatNumbers.join(', ')}</span></div>
            <div><span className="text-slate-400 block text-xs">Passengers</span><span className="font-medium">{result.passengerCount}</span></div>
          </div>
        </div>
      )}
    </div>
  );
}
