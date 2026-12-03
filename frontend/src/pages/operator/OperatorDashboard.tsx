import React, { useState, useEffect } from 'react';
import { Link } from 'react-router-dom';
import { bookingApi, busApi, whatsappApi, ticketApi } from '../../services/api';
import { Booking, Bus, WhatsAppDelivery } from '../../types';
import { Search, Send, Printer, Download, RefreshCw, Ticket } from 'lucide-react';

export function OperatorDashboard() {
  const [bookings, setBookings] = useState<Booking[]>([]);
  const [buses, setBuses] = useState<Record<string, Bus>>({});
  const [deliveries, setDeliveries] = useState<WhatsAppDelivery[]>([]);
  const [scope, setScope] = useState<'UPCOMING' | 'TODAY' | 'ALL'>('UPCOMING');
  const [statusFilter, setStatusFilter] = useState('ALL');
  const [query, setQuery] = useState('');
  const [page, setPage] = useState(1);
  const [loading, setLoading] = useState(true);
  const [notice, setNotice] = useState('');
  const pageSize = 10;

  const today = new Date().toISOString().slice(0, 10);

  const loadData = async () => {
    setLoading(true);
    try {
      const [bkRes, busRes, waRes] = await Promise.all([
        bookingApi.getAll(),
        busApi.getAll(),
        whatsappApi.allDeliveries(),
      ]);
      setBookings(bkRes.data);
      const map: Record<string, Bus> = {};
      for (const b of busRes.data as Bus[]) map[b.busId] = b;
      setBuses(map);
      setDeliveries(waRes.data);
    } catch {}
    setLoading(false);
  };

  useEffect(() => { loadData(); }, []);

  const handleSendWhatsApp = async (bookingId: string, force = false) => {
    setNotice('');
    try {
      const res = await whatsappApi.send(bookingId, undefined, force);
      setNotice(`WhatsApp delivery (${res.data.deliveryId}) — status: ${res.data.status}`);
      loadData();
    } catch (e: any) {
      setNotice(e.response?.data?.error || 'Failed to queue WhatsApp delivery.');
    }
  };

  const handleTicket = async (bookingId: string, mode: 'view' | 'pdf') => {
    const token = localStorage.getItem('accessToken');
    const url = mode === 'pdf' ? ticketApi.pdfUrl(bookingId) : ticketApi.viewUrl(bookingId);
    const resp = await fetch(url, { headers: { Authorization: `Bearer ${token}` } });
    if (!resp.ok) { alert('Ticket unavailable'); return; }
    const blob = await resp.blob();
    const blobUrl = URL.createObjectURL(blob);
    if (mode === 'pdf') {
      const a = document.createElement('a');
      a.href = blobUrl;
      a.download = `AerolineTicket_${bookingId}.pdf`;
      a.click();
      setTimeout(() => URL.revokeObjectURL(blobUrl), 5000);
    } else {
      window.open(blobUrl, '_blank');
    }
  };

  const filtered = bookings.filter(b => {
    const matchScope =
      scope === 'ALL' ? true :
      scope === 'TODAY' ? b.date === today :
      b.date >= today;
    const matchStatus = statusFilter === 'ALL' || b.status === statusFilter;
    const q = query.trim().toLowerCase();
    const bus = buses[b.busId];
    const matchQ = !q ||
      b.bookingId.toLowerCase().includes(q) ||
      b.pnr.toLowerCase().includes(q) ||
      b.username.toLowerCase().includes(q) ||
      b.busId.toLowerCase().includes(q) ||
      (bus && `${bus.source} ${bus.destination}`.toLowerCase().includes(q));
    return matchScope && matchStatus && matchQ;
  });

  const totalPages = Math.max(1, Math.ceil(filtered.length / pageSize));
  const paged = filtered.slice((page - 1) * pageSize, page * pageSize);

  const getDeliveryStatus = (bookingId: string) => {
    return deliveries.find(d => d.bookingId === bookingId)?.status || 'NOT SENT';
  };

  const todayCount = bookings.filter(b => b.date === today && b.status === 'BOOKED').length;
  const upcomingCount = bookings.filter(b => b.date >= today && b.status === 'BOOKED').length;

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h2 className="page-title">Today's &amp; Upcoming Bookings</h2>
          <p className="text-sm text-slate-500 mt-1">
            Live counter operations dashboard synchronized with Customer reservations and Admin schedules.
          </p>
        </div>
        <div className="flex gap-2">
          <button onClick={loadData} className="btn-secondary text-xs inline-flex items-center gap-1.5">
            <RefreshCw className="w-3.5 h-3.5" /> Refresh
          </button>
          <Link to="/operator/book" className="btn-primary text-xs inline-flex items-center gap-1.5">
            <Ticket className="w-3.5 h-3.5" /> Book Ticket
          </Link>
        </div>
      </div>

      {/* Metrics */}
      <div className="grid grid-cols-1 sm:grid-cols-4 gap-4">
        <div className="card p-4">
          <span className="text-xs text-slate-400 uppercase">Today's Confirmed</span>
          <div className="text-2xl font-bold text-navy mt-1">{todayCount}</div>
        </div>
        <div className="card p-4">
          <span className="text-xs text-slate-400 uppercase">Upcoming Confirmed</span>
          <div className="text-2xl font-bold text-emerald-700 mt-1">{upcomingCount}</div>
        </div>
        <div className="card p-4">
          <span className="text-xs text-slate-400 uppercase">Active Fleet</span>
          <div className="text-2xl font-bold text-charcoal mt-1">
            {Object.values(buses).filter(b => b.status === 'ACTIVE').length}
          </div>
        </div>
        <div className="card p-4">
          <span className="text-xs text-slate-400 uppercase">WhatsApp Sent</span>
          <div className="text-2xl font-bold text-accent mt-1">
            {deliveries.filter(d => d.status === 'SENT').length}
          </div>
        </div>
      </div>

      {notice && <div className="p-3 bg-blue-50 border border-blue-100 rounded-lg text-blue-800 text-sm">{notice}</div>}

      {/* Scope & Filters */}
      <div className="card p-4 flex flex-col sm:flex-row gap-3 justify-between items-stretch sm:items-center">
        <div className="flex gap-1.5">
          {(['UPCOMING', 'TODAY', 'ALL'] as const).map(s => (
            <button
              key={s}
              type="button"
              onClick={() => { setScope(s); setPage(1); }}
              className={`px-3 py-1.5 rounded text-xs font-semibold border transition-colors ${
                scope === s ? 'bg-navy text-white border-navy' : 'bg-white text-slate-600 border-slate-200'
              }`}
            >
              {s === 'UPCOMING' ? 'Today & Upcoming' : s === 'TODAY' ? 'Today Only' : 'All History'}
            </button>
          ))}
        </div>

        <div className="flex flex-wrap gap-2 items-center">
          <div className="relative w-64">
            <Search className="w-4 h-4 text-slate-400 absolute left-3 top-1/2 -translate-y-1/2" />
            <input
              className="input-field pl-9 py-1.5 text-xs"
              placeholder="Search PNR, ID, User, Route…"
              value={query}
              onChange={e => { setQuery(e.target.value); setPage(1); }}
            />
          </div>
          <select
            className="input-field w-36 py-1.5 text-xs"
            value={statusFilter}
            onChange={e => { setStatusFilter(e.target.value); setPage(1); }}
          >
            <option value="ALL">All Statuses</option>
            <option value="BOOKED">BOOKED</option>
            <option value="CANCELLED">CANCELLED</option>
          </select>
        </div>
      </div>

      {/* Table */}
      <div className="card overflow-x-auto">
        <table className="w-full text-sm text-left">
          <thead className="bg-slate-50 border-b border-slate-100 text-xs uppercase text-slate-500">
            <tr>
              <th className="px-4 py-3">PNR / Booking ID</th>
              <th className="px-4 py-3">Passenger</th>
              <th className="px-4 py-3">Bus &amp; Route</th>
              <th className="px-4 py-3">Date &amp; Seats</th>
              <th className="px-4 py-3">Fare &amp; Payment</th>
              <th className="px-4 py-3">Status</th>
              <th className="px-4 py-3">WhatsApp</th>
              <th className="px-4 py-3">Actions</th>
            </tr>
          </thead>
          <tbody className="divide-y divide-slate-100">
            {loading ? (
              <tr><td colSpan={8} className="px-4 py-10 text-center text-slate-400">Loading bookings…</td></tr>
            ) : paged.length === 0 ? (
              <tr><td colSpan={8} className="px-4 py-10 text-center text-slate-400">No bookings match your filters.</td></tr>
            ) : paged.map(bk => {
              const bus = buses[bk.busId];
              const waStatus = getDeliveryStatus(bk.bookingId);
              return (
                <tr key={bk.bookingId}>
                  <td className="px-4 py-3">
                    <div className="font-semibold text-navy">{bk.pnr}</div>
                    <div className="text-xs text-slate-400">{bk.bookingId}</div>
                  </td>
                  <td className="px-4 py-3">
                    <div className="font-medium">{bk.username}</div>
                    <div className="text-xs text-slate-400">{bk.passengers.map(p => p.name).join(', ')}</div>
                  </td>
                  <td className="px-4 py-3">
                    <div className="font-medium">{bk.busId}</div>
                    {bus && <div className="text-xs text-slate-400">{bus.source} → {bus.destination}</div>}
                  </td>
                  <td className="px-4 py-3 text-xs">
                    <div className="font-medium">{bk.date}</div>
                    <div className="text-slate-400">Seats: {bk.seatNumbers.join(', ')}</div>
                  </td>
                  <td className="px-4 py-3 text-xs">
                    <div className="font-semibold">₹{bk.farePaid.toFixed(2)}</div>
                    <div className="text-slate-400">{bk.paymentStatus}</div>
                  </td>
                  <td className="px-4 py-3">
                    <span className={`badge ${bk.status === 'BOOKED' ? 'badge-success' : 'badge-danger'}`}>{bk.status}</span>
                  </td>
                  <td className="px-4 py-3">
                    <span className={`badge ${waStatus === 'SENT' ? 'badge-success' : waStatus === 'QUEUED' ? 'badge-info' : waStatus === 'FAILED' ? 'badge-danger' : 'badge-neutral'}`}>
                      {waStatus}
                    </span>
                  </td>
                  <td className="px-4 py-3">
                    <div className="flex gap-1.5">
                      <button onClick={() => handleTicket(bk.bookingId, 'view')} title="View E-Ticket" className="p-1.5 border border-slate-200 rounded hover:bg-slate-50">
                        <Printer className="w-3.5 h-3.5 text-slate-600" />
                      </button>
                      <button onClick={() => handleTicket(bk.bookingId, 'pdf')} title="Download PDF" className="p-1.5 border border-slate-200 rounded hover:bg-slate-50">
                        <Download className="w-3.5 h-3.5 text-slate-600" />
                      </button>
                      <button onClick={() => handleSendWhatsApp(bk.bookingId, waStatus !== 'NOT SENT')} title="Send / Retry WhatsApp" className="p-1.5 border border-slate-200 rounded hover:bg-slate-50">
                        <Send className="w-3.5 h-3.5 text-accent" />
                      </button>
                    </div>
                  </td>
                </tr>
              );
            })}
          </tbody>
        </table>

        <div className="px-4 py-3 border-t border-slate-100 flex items-center justify-between text-xs text-slate-500">
          <span>Showing {paged.length} of {filtered.length} records (Page {page} of {totalPages})</span>
          <div className="flex gap-2">
            <button disabled={page <= 1} onClick={() => setPage(p => p - 1)} className="btn-secondary px-3 py-1 text-xs">Prev</button>
            <button disabled={page >= totalPages} onClick={() => setPage(p => p + 1)} className="btn-secondary px-3 py-1 text-xs">Next</button>
          </div>
        </div>
      </div>
    </div>
  );
}
