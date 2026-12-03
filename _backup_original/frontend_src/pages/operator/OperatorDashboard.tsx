import React, { useState, useEffect } from 'react';
import { Link } from 'react-router-dom';
import { bookingApi, busApi, whatsappApi, ticketApi } from '../../services/api';
import { Booking, Bus, WhatsAppDelivery } from '../../types';
import { Search, Send, Printer, XCircle, RefreshCw } from 'lucide-react';

export function OperatorDashboard() {
  const [bookings, setBookings] = useState<Booking[]>([]);
  const [buses, setBuses] = useState<Bus[]>([]);
  const [deliveries, setDeliveries] = useState<WhatsAppDelivery[]>([]);
  const [query, setQuery] = useState('');
  const [page, setPage] = useState(1);
  const [loading, setLoading] = useState(true);
  const [notice, setNotice] = useState('');
  const pageSize = 10;

  const loadData = async () => {
    setLoading(true);
    try {
      const [bkRes, busRes, waRes] = await Promise.all([
        bookingApi.getAll(),
        busApi.getAll(),
        whatsappApi.allDeliveries(),
      ]);
      setBookings(bkRes.data);
      setBuses(busRes.data);
      setDeliveries(waRes.data);
    } catch {}
    setLoading(false);
  };

  useEffect(() => { loadData(); }, []);

  const handleSendWhatsApp = async (bookingId: string, force = false) => {
    setNotice('');
    try {
      const res = await whatsappApi.send(bookingId, undefined, force);
      setNotice(`WhatsApp delivery queued (${res.data.deliveryId}) — status: ${res.data.status}`);
      loadData();
    } catch (e: any) {
      setNotice(e.response?.data?.error || 'Failed to queue WhatsApp delivery.');
    }
  };

  const handleCancel = async (bookingId: string) => {
    if (!window.confirm(`Cancel booking ${bookingId}?`)) return;
    try {
      await bookingApi.cancel(bookingId, 'Cancelled by operator');
      setNotice(`Booking ${bookingId} cancelled.`);
      loadData();
    } catch (e: any) {
      setNotice(e.response?.data?.error || 'Unable to cancel booking.');
    }
  };

  const handleOpenTicket = async (bookingId: string) => {
    const token = localStorage.getItem('accessToken');
    const resp = await fetch(ticketApi.viewUrl(bookingId), { headers: { Authorization: `Bearer ${token}` } });
    if (!resp.ok) { alert('Ticket unavailable'); return; }
    const blob = await resp.blob();
    window.open(URL.createObjectURL(blob), '_blank');
  };

  const filtered = bookings.filter(b =>
    !query.trim() ||
    b.bookingId.toLowerCase().includes(query.toLowerCase()) ||
    b.pnr.toLowerCase().includes(query.toLowerCase()) ||
    b.username.toLowerCase().includes(query.toLowerCase()) ||
    b.busId.toLowerCase().includes(query.toLowerCase())
  );

  const totalPages = Math.max(1, Math.ceil(filtered.length / pageSize));
  const paged = filtered.slice((page - 1) * pageSize, page * pageSize);

  const getDeliveryStatus = (bookingId: string) => {
    return deliveries.find(d => d.bookingId === bookingId)?.status || 'NOT SENT';
  };

  return (
    <div className="max-w-7xl mx-auto px-4 py-10">
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4 mb-8">
        <div>
          <h1 className="page-title">Booking Operator Dashboard</h1>
          <p className="text-sm text-slate-500">Manage counter reservations, tickets, and WhatsApp Desktop dispatches.</p>
        </div>
        <div className="flex flex-wrap gap-3">
          <Link to="/search" className="btn-primary text-sm inline-flex items-center gap-2">
            <Search className="w-4 h-4" /> New Booking
          </Link>
          <Link to="/pnr" className="btn-secondary text-sm">Verify PNR</Link>
          <Link to="/register" className="btn-secondary text-sm">Register Passenger</Link>
          <Link to="/admin/whatsapp" className="btn-secondary text-sm">WhatsApp Queue</Link>
        </div>
      </div>

      {/* Metrics */}
      <div className="grid grid-cols-1 sm:grid-cols-4 gap-4 mb-6">
        <div className="card p-4">
          <span className="text-xs text-slate-400 uppercase">Active Buses</span>
          <div className="text-2xl font-bold mt-1">{buses.filter(b => b.status === 'ACTIVE').length}</div>
        </div>
        <div className="card p-4">
          <span className="text-xs text-slate-400 uppercase">Total Bookings</span>
          <div className="text-2xl font-bold mt-1">{bookings.length}</div>
        </div>
        <div className="card p-4">
          <span className="text-xs text-slate-400 uppercase">Confirmed</span>
          <div className="text-2xl font-bold text-emerald-600 mt-1">{bookings.filter(b => b.status === 'BOOKED').length}</div>
        </div>
        <div className="card p-4">
          <span className="text-xs text-slate-400 uppercase">WA Sent</span>
          <div className="text-2xl font-bold text-accent mt-1">{deliveries.filter(d => d.status === 'SENT').length}</div>
        </div>
      </div>

      {notice && <div className="mb-4 p-3 bg-blue-50 border border-blue-100 rounded text-blue-800 text-sm">{notice}</div>}

      {/* Search Bar */}
      <div className="card p-4 mb-4 flex flex-col sm:flex-row gap-3 justify-between items-center">
        <div className="relative w-full sm:w-80">
          <Search className="w-4 h-4 text-slate-400 absolute left-3 top-1/2 -translate-y-1/2" />
          <input
            className="input-field pl-9"
            placeholder="Filter by PNR, Booking ID, User, Bus…"
            value={query}
            onChange={e => { setQuery(e.target.value); setPage(1); }}
          />
        </div>
        <button onClick={loadData} className="btn-secondary text-xs inline-flex items-center gap-1.5">
          <RefreshCw className="w-3.5 h-3.5" /> Refresh
        </button>
      </div>

      {/* Table */}
      <div className="card overflow-x-auto">
        <table className="w-full text-sm text-left">
          <thead className="bg-slate-50 border-b border-slate-100 text-xs uppercase text-slate-500">
            <tr>
              <th className="px-4 py-3">Booking / PNR</th>
              <th className="px-4 py-3">Passenger</th>
              <th className="px-4 py-3">Bus & Date</th>
              <th className="px-4 py-3">Seats</th>
              <th className="px-4 py-3">Fare</th>
              <th className="px-4 py-3">Status</th>
              <th className="px-4 py-3">WhatsApp</th>
              <th className="px-4 py-3">Actions</th>
            </tr>
          </thead>
          <tbody className="divide-y divide-slate-100">
            {loading ? (
              <tr><td colSpan={8} className="px-4 py-10 text-center text-slate-400">Loading bookings…</td></tr>
            ) : paged.length === 0 ? (
              <tr><td colSpan={8} className="px-4 py-10 text-center text-slate-400">No matching bookings.</td></tr>
            ) : paged.map(bk => {
              const waStatus = getDeliveryStatus(bk.bookingId);
              return (
                <tr key={bk.bookingId}>
                  <td className="px-4 py-3">
                    <div className="font-semibold text-navy">{bk.pnr}</div>
                    <div className="text-xs text-slate-400">{bk.bookingId}</div>
                  </td>
                  <td className="px-4 py-3">{bk.username}</td>
                  <td className="px-4 py-3">
                    <div className="font-medium">{bk.busId}</div>
                    <div className="text-xs text-slate-400">{bk.date}</div>
                  </td>
                  <td className="px-4 py-3">{bk.seatNumbers.join(', ')}</td>
                  <td className="px-4 py-3">₹{bk.farePaid.toFixed(2)}</td>
                  <td className="px-4 py-3">
                    <span className={`badge ${bk.status === 'BOOKED' ? 'badge-success' : 'badge-danger'}`}>{bk.status}</span>
                  </td>
                  <td className="px-4 py-3">
                    <span className={`badge ${waStatus === 'SENT' ? 'badge-success' : waStatus === 'QUEUED' ? 'badge-info' : 'badge-neutral'}`}>
                      {waStatus}
                    </span>
                  </td>
                  <td className="px-4 py-3">
                    <div className="flex gap-1.5">
                      <button onClick={() => handleOpenTicket(bk.bookingId)} title="View Ticket" className="p-1.5 border border-slate-200 rounded hover:bg-slate-50">
                        <Printer className="w-3.5 h-3.5 text-slate-600" />
                      </button>
                      <button onClick={() => handleSendWhatsApp(bk.bookingId, waStatus !== 'NOT SENT')} title="Send WhatsApp" className="p-1.5 border border-slate-200 rounded hover:bg-slate-50">
                        <Send className="w-3.5 h-3.5 text-accent" />
                      </button>
                      {bk.status === 'BOOKED' && (
                        <button onClick={() => handleCancel(bk.bookingId)} title="Cancel Booking" className="p-1.5 border border-slate-200 rounded hover:bg-red-50">
                          <XCircle className="w-3.5 h-3.5 text-red-600" />
                        </button>
                      )}
                    </div>
                  </td>
                </tr>
              );
            })}
          </tbody>
        </table>

        {/* Pagination */}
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
