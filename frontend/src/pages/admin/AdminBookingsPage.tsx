import React, { useState, useEffect } from 'react';
import { Link } from 'react-router-dom';
import { adminApi, bookingApi } from '../../services/api';
import { Booking } from '../../types';
import { Search, XCircle, Download } from 'lucide-react';
import { ticketApi } from '../../services/api';

export function AdminBookingsPage() {
  const [bookings, setBookings] = useState<Booking[]>([]);
  const [query, setQuery] = useState('');
  const [statusFilter, setStatusFilter] = useState('ALL');
  const [page, setPage] = useState(1);
  const [loading, setLoading] = useState(true);
  const pageSize = 15;

  const load = () => {
    setLoading(true);
    adminApi.allBookings().then(r => setBookings(r.data)).finally(() => setLoading(false));
  };

  useEffect(() => { load(); }, []);

  const handleCancel = async (bookingId: string) => {
    if (!window.confirm(`Admin override cancel for ${bookingId}?`)) return;
    await bookingApi.cancel(bookingId, 'Cancelled by Admin');
    load();
  };

  const handleDownloadPdf = async (bookingId: string) => {
    const token = localStorage.getItem('accessToken');
    try {
      const resp = await fetch(ticketApi.pdfUrl(bookingId), {
        headers: { Authorization: `Bearer ${token}` },
      });
      if (!resp.ok) throw new Error();
      const blob = await resp.blob();
      const url = URL.createObjectURL(blob);
      const a = document.createElement('a');
      a.href = url;
      a.download = `AerolineTicket_${bookingId}.pdf`;
      a.click();
      setTimeout(() => URL.revokeObjectURL(url), 5000);
    } catch {
      alert('Failed to download PDF ticket.');
    }
  };

  const handleExportCsv = async () => {
    const token = localStorage.getItem('accessToken');
    const resp = await fetch(adminApi.exportBookingsCsv(), {
      headers: { Authorization: `Bearer ${token}` },
    });
    if (!resp.ok) { alert('Export failed.'); return; }
    const blob = await resp.blob();
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = 'aeroline_bookings.csv';
    a.click();
    setTimeout(() => URL.revokeObjectURL(url), 5000);
  };

  const filtered = bookings.filter(b => {
    const matchStatus = statusFilter === 'ALL' || b.status === statusFilter;
    const matchQ = !query.trim() ||
      b.bookingId.toLowerCase().includes(query.toLowerCase()) ||
      b.pnr.toLowerCase().includes(query.toLowerCase()) ||
      b.username.toLowerCase().includes(query.toLowerCase());
    return matchStatus && matchQ;
  });

  const totalPages = Math.max(1, Math.ceil(filtered.length / pageSize));
  const paged = filtered.slice((page - 1) * pageSize, page * pageSize);

  return (
    <div className="max-w-7xl mx-auto px-4 py-10">
      <div className="mb-6 flex items-center justify-between">
        <div>
          <Link to="/admin" className="text-xs text-slate-400 hover:text-accent">← Admin Console</Link>
          <h1 className="page-title mt-1">All Bookings</h1>
        </div>
        <button onClick={handleExportCsv} className="btn-secondary text-sm inline-flex items-center gap-2">
          <Download className="w-4 h-4" /> Export CSV
        </button>
      </div>

      <div className="card p-4 mb-4 flex flex-col sm:flex-row gap-3 justify-between">
        <div className="relative flex-1 max-w-sm">
          <Search className="w-4 h-4 text-slate-400 absolute left-3 top-1/2 -translate-y-1/2" />
          <input className="input-field pl-9" placeholder="Search PNR, ID, Username…" value={query} onChange={e => { setQuery(e.target.value); setPage(1); }} />
        </div>
        <select className="input-field max-w-[180px]" value={statusFilter} onChange={e => { setStatusFilter(e.target.value); setPage(1); }}>
          <option value="ALL">All Statuses</option>
          <option value="BOOKED">BOOKED</option>
          <option value="CANCELLED">CANCELLED</option>
        </select>
      </div>

      <div className="card overflow-x-auto">
        <table className="w-full text-sm text-left">
          <thead className="bg-slate-50 border-b border-slate-100 text-xs uppercase text-slate-500">
            <tr>
              <th className="px-4 py-3">PNR / ID</th>
              <th className="px-4 py-3">User</th>
              <th className="px-4 py-3">Bus & Date</th>
              <th className="px-4 py-3">Seats</th>
              <th className="px-4 py-3">Fare</th>
              <th className="px-4 py-3">Status</th>
              <th className="px-4 py-3">Action</th>
            </tr>
          </thead>
          <tbody className="divide-y divide-slate-100">
            {loading ? (
              <tr><td colSpan={7} className="px-4 py-8 text-center text-slate-400">Loading…</td></tr>
            ) : paged.map(bk => (
              <tr key={bk.bookingId}>
                <td className="px-4 py-3">
                  <div className="font-semibold text-navy">{bk.pnr}</div>
                  <div className="text-xs text-slate-400">{bk.bookingId}</div>
                </td>
                <td className="px-4 py-3">{bk.username}</td>
                <td className="px-4 py-3">{bk.busId} · <span className="text-slate-500">{bk.date}</span></td>
                <td className="px-4 py-3">{bk.seatNumbers.join(', ')}</td>
                <td className="px-4 py-3">₹{bk.farePaid.toFixed(2)}</td>
                <td className="px-4 py-3"><span className={`badge ${bk.status === 'BOOKED' ? 'badge-success' : 'badge-danger'}`}>{bk.status}</span></td>
                <td className="px-4 py-3 flex items-center gap-3">
                  <button onClick={() => handleDownloadPdf(bk.bookingId)} className="text-accent hover:underline text-xs inline-flex items-center gap-1" title="Download PDF Ticket">
                    <Download className="w-3.5 h-3.5" /> PDF
                  </button>
                  {bk.status === 'BOOKED' && (
                    <button onClick={() => handleCancel(bk.bookingId)} className="text-red-600 hover:underline text-xs inline-flex items-center gap-1">
                      <XCircle className="w-3.5 h-3.5" /> Cancel
                    </button>
                  )}
                </td>
              </tr>
            ))}
          </tbody>
        </table>
        <div className="px-4 py-3 border-t border-slate-100 flex items-center justify-between text-xs text-slate-500">
          <span>Page {page} of {totalPages} ({filtered.length} records)</span>
          <div className="flex gap-2">
            <button disabled={page <= 1} onClick={() => setPage(p => p - 1)} className="btn-secondary px-3 py-1 text-xs">Prev</button>
            <button disabled={page >= totalPages} onClick={() => setPage(p => p + 1)} className="btn-secondary px-3 py-1 text-xs">Next</button>
          </div>
        </div>
      </div>
    </div>
  );
}
