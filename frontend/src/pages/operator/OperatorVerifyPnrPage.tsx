import React, { useState } from 'react';
import { operatorApi, ticketApi } from '../../services/api';
import { Booking, Bus, CancellationRecord } from '../../types';
import { QrCode, Search, CheckCircle2, XCircle, Clock, Download, Users, Bus as BusIcon } from 'lucide-react';

interface OperatorVerifyResp {
  booking: Booking;
  bus: Bus | null;
  cancellation: CancellationRecord | null;
  ticketState: 'VALID' | 'CANCELLED' | 'COMPLETED';
  validForTravel: boolean;
}

export function OperatorVerifyPnrPage() {
  const [pnrInput, setPnrInput] = useState('');
  const [loading, setLoading] = useState(false);
  const [result, setResult] = useState<OperatorVerifyResp | null>(null);
  const [error, setError] = useState('');

  const handleVerify = async (e: React.FormEvent) => {
    e.preventDefault();
    const key = pnrInput.trim();
    if (!key) return;
    setLoading(true);
    setError('');
    setResult(null);
    try {
      const res = await operatorApi.verifyPnr(key);
      setResult(res.data);
    } catch (err: any) {
      setError(err.response?.data?.error || `No ticket found for "${key}".`);
    } finally {
      setLoading(false);
    }
  };

  const handlePdf = async (bookingId: string) => {
    const token = localStorage.getItem('accessToken');
    const resp = await fetch(ticketApi.pdfUrl(bookingId), { headers: { Authorization: `Bearer ${token}` } });
    if (!resp.ok) return;
    const blob = await resp.blob();
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = `AerolineTicket_${bookingId}.pdf`;
    a.click();
    setTimeout(() => URL.revokeObjectURL(url), 5000);
  };

  return (
    <div className="space-y-6">
      <div>
        <h2 className="page-title">Verify Ticket by PNR</h2>
        <p className="text-sm text-slate-500 mt-1">
          Verify boarding eligibility, passenger manifest, and ticket state (VALID, CANCELLED, or COMPLETED).
        </p>
      </div>

      <form onSubmit={handleVerify} className="card p-5 flex flex-col sm:flex-row gap-3 items-stretch sm:items-end">
        <div className="flex-1 max-w-md">
          <label className="label">Enter PNR Number or Booking ID</label>
          <div className="relative">
            <QrCode className="w-4 h-4 text-slate-400 absolute left-3 top-1/2 -translate-y-1/2" />
            <input
              className="input-field pl-9 uppercase"
              required
              placeholder="e.g. PNR-123456 or TXN-12345"
              value={pnrInput}
              onChange={e => setPnrInput(e.target.value)}
            />
          </div>
        </div>
        <button type="submit" disabled={loading} className="btn-primary inline-flex items-center justify-center gap-2">
          <Search className="w-4 h-4" />
          {loading ? 'Verifying…' : 'Verify Ticket'}
        </button>
      </form>

      {error && (
        <div className="p-4 bg-red-50 border border-red-200 text-red-700 rounded-lg text-sm flex items-center gap-2">
          <XCircle className="w-5 h-5 shrink-0" />
          <span>{error}</span>
        </div>
      )}

      {result && (
        <div className="space-y-6">
          <div className={`p-4 rounded-lg border flex flex-wrap items-center justify-between gap-4 ${
            result.ticketState === 'VALID' ? 'bg-emerald-50 border-emerald-200 text-emerald-900' :
            result.ticketState === 'COMPLETED' ? 'bg-slate-50 border-slate-200 text-slate-800' :
            'bg-red-50 border-red-200 text-red-900'
          }`}>
            <div className="flex items-center gap-3">
              {result.ticketState === 'VALID' ? (
                <CheckCircle2 className="w-6 h-6 text-emerald-600 shrink-0" />
              ) : result.ticketState === 'COMPLETED' ? (
                <Clock className="w-6 h-6 text-slate-500 shrink-0" />
              ) : (
                <XCircle className="w-6 h-6 text-red-600 shrink-0" />
              )}
              <div>
                <div className="font-bold text-base">
                  {result.ticketState === 'VALID' ? 'VALID FOR BOARDING' :
                   result.ticketState === 'COMPLETED' ? 'COMPLETED JOURNEY (PAST DATE)' :
                   'CANCELLED — NOT VALID'}
                </div>
                <div className="text-xs opacity-80">
                  PNR: <strong>{result.booking.pnr}</strong> · Booking ID: <strong>{result.booking.bookingId}</strong>
                </div>
              </div>
            </div>
            <button onClick={() => handlePdf(result.booking.bookingId)} className="btn-secondary text-xs inline-flex items-center gap-1.5">
              <Download className="w-3.5 h-3.5" /> PDF Ticket
            </button>
          </div>

          <div className="grid grid-cols-1 lg:grid-cols-2 gap-6">
            <div className="card p-5 space-y-3">
              <div className="flex items-center gap-2 font-semibold text-charcoal border-b border-slate-100 pb-2">
                <BusIcon className="w-4 h-4 text-accent" />
                <span>Journey Details</span>
              </div>
              <div className="grid grid-cols-2 gap-y-2 text-sm">
                <span className="text-slate-500">Bus:</span>
                <span className="font-medium">{result.bus ? `${result.bus.busName} (${result.bus.busId})` : result.booking.busId}</span>
                <span className="text-slate-500">Route:</span>
                <span className="font-medium">{result.bus ? `${result.bus.source} → ${result.bus.destination}` : '—'}</span>
                <span className="text-slate-500">Date &amp; Time:</span>
                <span className="font-medium">{result.booking.date} ({result.bus?.depTime || '—'})</span>
                <span className="text-slate-500">Seats:</span>
                <span className="font-semibold text-navy">{result.booking.seatNumbers.join(', ')}</span>
                <span className="text-slate-500">Payment:</span>
                <span><span className="badge badge-info">{result.booking.paymentStatus}</span></span>
              </div>
            </div>

            <div className="card p-5 space-y-3">
              <div className="flex items-center gap-2 font-semibold text-charcoal border-b border-slate-100 pb-2">
                <Users className="w-4 h-4 text-accent" />
                <span>Passenger Manifest ({result.booking.passengers.length})</span>
              </div>
              <table className="w-full text-sm text-left">
                <thead className="bg-slate-50 text-xs uppercase text-slate-500">
                  <tr><th className="px-3 py-2">#</th><th className="px-3 py-2">Name</th><th className="px-3 py-2">Age</th><th className="px-3 py-2">Gender</th><th className="px-3 py-2">Seat</th></tr>
                </thead>
                <tbody className="divide-y divide-slate-100">
                  {result.booking.passengers.map((p, i) => (
                    <tr key={i}>
                      <td className="px-3 py-2 text-xs text-slate-400">{i + 1}</td>
                      <td className="px-3 py-2 font-medium">{p.name}</td>
                      <td className="px-3 py-2">{p.age}</td>
                      <td className="px-3 py-2">{p.gender}</td>
                      <td className="px-3 py-2 font-semibold text-navy">{result.booking.seatNumbers[i] ?? '—'}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
              {result.cancellation && (
                <div className="p-3 bg-red-50 border border-red-100 rounded text-xs text-red-800">
                  <strong>Cancellation ({result.cancellation.cancelRef}):</strong> Refund ₹{result.cancellation.refundAmount.toFixed(2)} ({result.cancellation.refundStatus})
                </div>
              )}
            </div>
          </div>
        </div>
      )}
    </div>
  );
}
