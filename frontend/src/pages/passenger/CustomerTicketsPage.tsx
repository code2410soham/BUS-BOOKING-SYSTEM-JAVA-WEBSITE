import React, { useState, useEffect } from 'react';
import { Link } from 'react-router-dom';
import { bookingApi, ticketApi } from '../../services/api';
import { Booking } from '../../types';
import { Calendar, Ticket, Download, Printer, ExternalLink, Search, RefreshCw } from 'lucide-react';

export function CustomerTicketsPage() {
  const [bookings, setBookings] = useState<Booking[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [query, setQuery] = useState('');
  const [statusFilter, setStatusFilter] = useState('ALL');
  const [page, setPage] = useState(1);
  const pageSize = 10;

  const load = () => {
    setLoading(true);
    setError('');
    bookingApi.myBookings()
      .then(r => setBookings(r.data))
      .catch(() => setError('Failed to load your bookings.'))
      .finally(() => setLoading(false));
  };

  useEffect(() => { load(); }, []);

  const handleTicket = async (bookingId: string, mode: 'view' | 'pdf' | 'print') => {
    const token = localStorage.getItem('accessToken');
    const url = mode === 'pdf' ? ticketApi.pdfUrl(bookingId) : ticketApi.viewUrl(bookingId);
    try {
      const resp = await fetch(url, { headers: { Authorization: `Bearer ${token}` } });
      if (!resp.ok) throw new Error();
      const blob = await resp.blob();
      const blobUrl = URL.createObjectURL(blob);
      if (mode === 'pdf') {
        const a = document.createElement('a');
        a.href = blobUrl;
        a.download = `AerolineTicket_${bookingId}.pdf`;
        a.click();
        setTimeout(() => URL.revokeObjectURL(blobUrl), 5000);
      } else if (mode === 'print') {
        const win = window.open(blobUrl, '_blank');
        if (win) {
          win.addEventListener('load', () => win.print());
        }
      } else {
        window.open(blobUrl, '_blank');
      }
    } catch {
      alert('Unable to load ticket.');
    }
  };

  const filtered = bookings.filter(bk => {
    const matchStatus = statusFilter === 'ALL' || bk.status === statusFilter;
    const q = query.trim().toLowerCase();
    const matchQ = !q ||
      bk.pnr.toLowerCase().includes(q) ||
      bk.bookingId.toLowerCase().includes(q) ||
      bk.busId.toLowerCase().includes(q) ||
      bk.date.includes(q);
    return matchStatus && matchQ;
  });

  const totalPages = Math.max(1, Math.ceil(filtered.length / pageSize));
  const paged = filtered.slice((page - 1) * pageSize, page * pageSize);

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h2 className="page-title">View My Tickets &amp; Print E-Ticket</h2>
          <p className="text-sm text-slate-500 mt-1">
            Your confirmed and historical reservations. View HTML e-tickets, download PDFs, or print directly.
          </p>
        </div>
        <div className="flex gap-2">
          <button onClick={load} className="btn-secondary text-xs inline-flex items-center gap-1.5">
            <RefreshCw className="w-3.5 h-3.5" /> Refresh
          </button>
          <Link to="/dashboard/search" className="btn-primary text-xs inline-flex items-center gap-1.5">
            <Search className="w-3.5 h-3.5" /> Book New Ticket
          </Link>
        </div>
      </div>

      {error && <div className="p-3 bg-red-50 border border-red-200 text-red-700 rounded-lg text-sm">{error}</div>}

      <div className="card p-4 flex flex-col sm:flex-row gap-3 justify-between">
        <div className="relative flex-1 max-w-md">
          <Search className="w-4 h-4 text-slate-400 absolute left-3 top-1/2 -translate-y-1/2" />
          <input
            className="input-field pl-9"
            placeholder="Search by PNR, Booking ID, Bus ID, Date…"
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
          <option value="BOOKED">BOOKED</option>
          <option value="CANCELLED">CANCELLED</option>
        </select>
      </div>

      {loading ? (
        <div className="card p-12 text-center text-slate-400">Loading your tickets…</div>
      ) : paged.length === 0 ? (
        <div className="card p-12 text-center text-slate-500">
          <Ticket className="w-8 h-8 mx-auto mb-2 text-slate-300" />
          <p className="font-medium text-charcoal">No tickets found</p>
          <p className="text-xs mt-1">Search for a bus to book your next journey.</p>
        </div>
      ) : (
        <div className="space-y-4">
          {paged.map(bk => (
            <div key={bk.bookingId} className="card p-5 flex flex-col lg:flex-row lg:items-center justify-between gap-4">
              <div className="space-y-1.5">
                <div className="flex flex-wrap items-center gap-2.5">
                  <span className="font-bold text-navy text-base">{bk.pnr}</span>
                  <span className="text-xs font-mono text-slate-400">{bk.bookingId}</span>
                  <span className={`badge ${bk.status === 'BOOKED' ? 'badge-success' : 'badge-danger'}`}>
                    {bk.status}
                  </span>
                  <span className={`badge ${bk.paymentStatus === 'SUCCESSFUL' ? 'badge-info' : bk.paymentStatus === 'REFUNDED' ? 'badge-warning' : 'badge-neutral'}`}>
                    {bk.paymentStatus}
                  </span>
                </div>
                <div className="text-sm text-slate-600 flex flex-wrap gap-x-5 gap-y-1">
                  <span className="inline-flex items-center gap-1.5">
                    <Calendar className="w-3.5 h-3.5 text-slate-400" /> {bk.date}
                  </span>
                  <span>Bus: <strong>{bk.busId}</strong></span>
                  <span>Seats: <strong>{bk.seatNumbers.join(', ')}</strong></span>
                  <span>Passengers: <strong>{bk.passengers.map(p => p.name).join(', ')}</strong></span>
                  <span>Fare: <strong>₹{bk.farePaid.toFixed(2)}</strong></span>
                </div>
              </div>

              <div className="flex flex-wrap gap-2 shrink-0">
                <button
                  onClick={() => handleTicket(bk.bookingId, 'view')}
                  className="btn-secondary text-xs px-3 py-1.5 inline-flex items-center gap-1.5"
                >
                  <ExternalLink className="w-3.5 h-3.5" /> View E-Ticket
                </button>
                <button
                  onClick={() => handleTicket(bk.bookingId, 'print')}
                  className="btn-secondary text-xs px-3 py-1.5 inline-flex items-center gap-1.5"
                >
                  <Printer className="w-3.5 h-3.5" /> Print
                </button>
                <button
                  onClick={() => handleTicket(bk.bookingId, 'pdf')}
                  className="btn-primary text-xs px-3 py-1.5 inline-flex items-center gap-1.5"
                >
                  <Download className="w-3.5 h-3.5" /> PDF
                </button>
              </div>
            </div>
          ))}

          <div className="flex items-center justify-between text-xs text-slate-500 pt-2">
            <span>Page {page} of {totalPages} ({filtered.length} tickets)</span>
            <div className="flex gap-2">
              <button disabled={page <= 1} onClick={() => setPage(p => p - 1)} className="btn-secondary px-3 py-1 text-xs">Prev</button>
              <button disabled={page >= totalPages} onClick={() => setPage(p => p + 1)} className="btn-secondary px-3 py-1 text-xs">Next</button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
}
