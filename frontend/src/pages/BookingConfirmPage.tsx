import React, { useState, useEffect } from 'react';
import { useParams, Link } from 'react-router-dom';
import { bookingApi, busApi, ticketApi } from '../services/api';
import { Booking, Bus } from '../types';
import { CheckCircle2, Download, ExternalLink, ArrowRight, Printer, FileText } from 'lucide-react';

export function BookingConfirmPage() {
  const { bookingId } = useParams();
  const [booking, setBooking] = useState<Booking | null>(null);
  const [bus, setBus] = useState<Bus | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  useEffect(() => {
    if (!bookingId) return;
    bookingApi.getOne(bookingId)
      .then(async (res) => {
        setBooking(res.data);
        try {
          const bRes = await busApi.getOne(res.data.busId);
          setBus(bRes.data);
        } catch {}
      })
      .catch(() => setError('Booking not found or access denied.'))
      .finally(() => setLoading(false));
  }, [bookingId]);

  const handleTicketAction = async (mode: 'view' | 'pdf' | 'html') => {
    if (!booking) return;
    const token = localStorage.getItem('accessToken');
    const url = mode === 'pdf'
      ? ticketApi.pdfUrl(booking.bookingId)
      : mode === 'html'
        ? ticketApi.downloadUrl(booking.bookingId)
        : ticketApi.viewUrl(booking.bookingId);

    try {
      const resp = await fetch(url, { headers: { Authorization: `Bearer ${token}` } });
      if (!resp.ok) throw new Error();
      const blob = await resp.blob();
      const blobUrl = URL.createObjectURL(blob);
      if (mode === 'view') {
        window.open(blobUrl, '_blank');
      } else {
        const ext = mode === 'pdf' ? 'pdf' : 'html';
        const a = document.createElement('a');
        a.href = blobUrl;
        a.download = `AerolineTicket_${booking.bookingId}.${ext}`;
        a.click();
        setTimeout(() => URL.revokeObjectURL(blobUrl), 5000);
      }
    } catch {
      alert('Unable to retrieve ticket. Please try again in a moment.');
    }
  };

  if (loading) return <div className="text-center py-24 text-slate-400">Loading confirmation…</div>;
  if (error || !booking) {
    return (
      <div className="max-w-xl mx-auto px-4 py-16 text-center">
        <p className="text-red-600 mb-4">{error || 'Booking not found.'}</p>
        <Link to="/dashboard" className="btn-primary">Go to Dashboard</Link>
      </div>
    );
  }

  return (
    <div className="max-w-2xl mx-auto px-4 py-12">
      <div className="card p-8">
        <div className="flex items-center gap-3 mb-6 pb-6 border-b border-slate-100">
          <div className="p-2.5 bg-emerald-50 rounded-lg">
            <CheckCircle2 className="w-7 h-7 text-emerald-600" />
          </div>
          <div>
            <h1 className="text-2xl font-bold text-charcoal">Booking Confirmed</h1>
            <p className="text-sm text-slate-500">Your reservation is confirmed. A confirmation email has been sent if you registered an email address.</p>
          </div>
        </div>

        <div className="grid grid-cols-2 gap-4 mb-6 text-sm bg-offwhite p-4 rounded-lg border border-slate-100">
          <div>
            <span className="text-xs text-slate-400 uppercase tracking-wide block">PNR Number</span>
            <span className="font-bold text-navy text-base">{booking.pnr}</span>
          </div>
          <div>
            <span className="text-xs text-slate-400 uppercase tracking-wide block">Booking ID</span>
            <span className="font-semibold text-charcoal">{booking.bookingId}</span>
          </div>
          <div>
            <span className="text-xs text-slate-400 uppercase tracking-wide block">Status</span>
            <span className="badge badge-success mt-1">{booking.status}</span>
          </div>
          <div>
            <span className="text-xs text-slate-400 uppercase tracking-wide block">Payment</span>
            <span className="font-medium text-charcoal">{booking.paymentStatus} ({booking.paymentRef})</span>
          </div>
        </div>

        {bus && (
          <div className="mb-6 pb-6 border-b border-slate-100">
            <div className="flex items-center gap-3 text-lg font-semibold text-charcoal mb-1">
              <span>{bus.source}</span>
              <ArrowRight className="w-4 h-4 text-slate-400" />
              <span>{bus.destination}</span>
            </div>
            <p className="text-sm text-slate-500">
              {bus.busName} ({bus.busType}) · {booking.date} · Departs {bus.depTime}
            </p>
          </div>
        )}

        <div className="space-y-2 text-sm mb-6">
          <div className="flex justify-between">
            <span className="text-slate-500">Seats</span>
            <span className="font-medium text-charcoal">{booking.seatNumbers.join(', ')}</span>
          </div>
          <div className="flex justify-between">
            <span className="text-slate-500">Passengers</span>
            <span className="font-medium text-charcoal">{booking.passengers.map(p => `${p.name} (${p.age}/${p.gender})`).join(', ')}</span>
          </div>
          <div className="flex justify-between pt-2 border-t border-slate-100 text-base">
            <span className="font-semibold text-charcoal">Total Fare Paid (incl. 5% GST)</span>
            <span className="font-bold text-navy">₹{booking.farePaid.toFixed(2)}</span>
          </div>
        </div>

        {/* Ticket actions */}
        <div className="flex flex-col sm:flex-row gap-3">
          <button
            onClick={() => handleTicketAction('view')}
            className="btn-primary flex-1 flex items-center justify-center gap-2"
          >
            <Printer className="w-4 h-4" /> View &amp; Print
          </button>
          <button
            onClick={() => handleTicketAction('pdf')}
            className="btn-secondary flex-1 flex items-center justify-center gap-2"
          >
            <Download className="w-4 h-4" /> Download PDF
          </button>
          <button
            onClick={() => handleTicketAction('html')}
            className="btn-secondary flex-1 flex items-center justify-center gap-2"
          >
            <FileText className="w-4 h-4" /> HTML Ticket
          </button>
        </div>

        <div className="mt-6 pt-4 border-t border-slate-100 flex justify-between text-sm">
          <Link to="/dashboard" className="text-accent hover:underline flex items-center gap-1">
            View My Bookings <ExternalLink className="w-3.5 h-3.5" />
          </Link>
          <Link to="/search" className="text-slate-500 hover:text-charcoal">Book Another Journey</Link>
        </div>
      </div>
    </div>
  );
}
