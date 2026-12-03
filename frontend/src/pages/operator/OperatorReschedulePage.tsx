import React, { useState, useEffect } from 'react';
import { bookingApi, busApi } from '../../services/api';
import { Booking, SeatAvailability } from '../../types';
import { Search, RefreshCw, Calendar, CheckCircle2, AlertCircle } from 'lucide-react';

export function OperatorReschedulePage() {
  const today = new Date().toISOString().slice(0, 10);
  const [bookings, setBookings] = useState<Booking[]>([]);
  const [loading, setLoading] = useState(true);
  const [query, setQuery] = useState('');

  const [selected, setSelected] = useState<Booking | null>(null);
  const [newDate, setNewDate] = useState('');
  const [seatMap, setSeatMap] = useState<SeatAvailability | null>(null);
  const [selectedSeats, setSelectedSeats] = useState<number[]>([]);
  const [loadingSeats, setLoadingSeats] = useState(false);
  const [submitting, setSubmitting] = useState(false);
  const [msg, setMsg] = useState('');
  const [err, setErr] = useState('');

  const load = () => {
    setLoading(true);
    bookingApi.getAll()
      .then(r => setBookings(r.data))
      .catch(() => setErr('Failed to load bookings.'))
      .finally(() => setLoading(false));
  };

  useEffect(() => { load(); }, []);

  const startReschedule = (bk: Booking) => {
    setSelected(bk);
    setNewDate(bk.date);
    setSelectedSeats([...bk.seatNumbers]);
    setMsg('');
    setErr('');
    fetchSeats(bk.busId, bk.date);
  };

  const fetchSeats = async (busId: string, d: string) => {
    if (!d) return;
    setLoadingSeats(true);
    try {
      const res = await busApi.getSeats(busId, d);
      setSeatMap(res.data);
    } catch {
      setSeatMap(null);
    } finally {
      setLoadingSeats(false);
    }
  };

  const toggleSeat = (s: number) => {
    if (!selected) return;
    const req = selected.seatNumbers.length;
    if (selectedSeats.includes(s)) {
      setSelectedSeats(prev => prev.filter(x => x !== s));
    } else if (selectedSeats.length < req) {
      setSelectedSeats(prev => [...prev, s].sort((a, b) => a - b));
    }
  };

  const handleConfirm = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!selected || !newDate) return;
    if (selectedSeats.length !== selected.seatNumbers.length) {
      setErr(`Please select exactly ${selected.seatNumbers.length} seat(s).`);
      return;
    }
    setSubmitting(true);
    setMsg('');
    setErr('');
    try {
      await bookingApi.reschedule(selected.bookingId, newDate, selectedSeats);
      setMsg(`Booking ${selected.bookingId} (PNR: ${selected.pnr}) rescheduled to ${newDate} [Seats: ${selectedSeats.join(', ')}]. Customer & Admin records synced.`);
      setSelected(null);
      load();
    } catch (e: any) {
      setErr(e.response?.data?.error || 'Rescheduling not permitted.');
    } finally {
      setSubmitting(false);
    }
  };

  const activeBookings = bookings.filter(b => b.status === 'BOOKED').filter(b => {
    const q = query.trim().toLowerCase();
    return !q ||
      b.pnr.toLowerCase().includes(q) ||
      b.bookingId.toLowerCase().includes(q) ||
      b.username.toLowerCase().includes(q) ||
      b.busId.toLowerCase().includes(q);
  });

  return (
    <div className="space-y-6">
      <div>
        <h2 className="page-title">Reschedule a Booking</h2>
        <p className="text-sm text-slate-500 mt-1">
          Move eligible reservations to a new journey date and available seats, regenerating the passenger e-ticket.
        </p>
      </div>

      {msg && (
        <div className="p-3 bg-emerald-50 border border-emerald-200 text-emerald-800 rounded-lg text-sm flex items-center gap-2">
          <CheckCircle2 className="w-4 h-4 shrink-0" />
          <span>{msg}</span>
        </div>
      )}
      {err && (
        <div className="p-3 bg-red-50 border border-red-200 text-red-700 rounded-lg text-sm flex items-center gap-2">
          <AlertCircle className="w-4 h-4 shrink-0" />
          <span>{err}</span>
        </div>
      )}

      <div className="grid grid-cols-1 lg:grid-cols-2 gap-6">
        <div className="card p-6 space-y-4">
          <div className="flex items-center justify-between gap-2">
            <h3 className="section-title">Active Bookings</h3>
            <div className="relative w-52">
              <Search className="w-3.5 h-3.5 text-slate-400 absolute left-2.5 top-1/2 -translate-y-1/2" />
              <input className="input-field pl-8 py-1.5 text-xs" placeholder="Search PNR, ID…" value={query} onChange={e => setQuery(e.target.value)} />
            </div>
          </div>

          <div className="space-y-2.5 max-h-[480px] overflow-y-auto">
            {loading ? (
              <p className="text-sm text-slate-400 py-6 text-center">Loading bookings…</p>
            ) : activeBookings.length === 0 ? (
              <p className="text-sm text-slate-400 py-6 text-center">No active bookings match.</p>
            ) : activeBookings.map(bk => (
              <div key={bk.bookingId} className={`p-3.5 rounded-lg border flex items-center justify-between gap-3 ${selected?.bookingId === bk.bookingId ? 'border-accent bg-blue-50/40' : 'border-slate-200'}`}>
                <div>
                  <div className="font-bold text-navy text-sm">{bk.pnr} <span className="text-xs font-normal text-slate-400">({bk.bookingId})</span></div>
                  <div className="text-xs text-slate-600 mt-0.5 flex flex-wrap gap-x-3">
                    <span>@{bk.username}</span>
                    <span className="inline-flex items-center gap-1"><Calendar className="w-3 h-3" /> {bk.date}</span>
                    <span>Bus: <strong>{bk.busId}</strong></span>
                    <span>Seats: <strong>{bk.seatNumbers.join(', ')}</strong></span>
                  </div>
                </div>
                <button type="button" onClick={() => startReschedule(bk)} className="btn-secondary text-xs px-3 py-1.5 inline-flex items-center gap-1 shrink-0">
                  <RefreshCw className="w-3.5 h-3.5" /> Select
                </button>
              </div>
            ))}
          </div>
        </div>

        <div className="card p-6">
          {!selected ? (
            <div className="py-20 text-center text-slate-400 text-sm">
              Select a booking on the left to choose a new date and seats.
            </div>
          ) : (
            <form onSubmit={handleConfirm} className="space-y-5">
              <div className="border-b border-slate-100 pb-3">
                <h3 className="section-title">Reschedule {selected.pnr}</h3>
                <p className="text-xs text-slate-500 mt-0.5">
                  Bus {selected.busId} · Keep {selected.seatNumbers.length} seat(s) · Selected: <strong>{selectedSeats.join(', ') || 'None'}</strong>
                </p>
              </div>

              <div>
                <label className="label">New Journey Date *</label>
                <input
                  type="date"
                  min={today}
                  required
                  className="input-field"
                  value={newDate}
                  onChange={e => { setNewDate(e.target.value); fetchSeats(selected.busId, e.target.value); }}
                />
              </div>

              <div>
                <label className="label mb-2">Select {selected.seatNumbers.length} Seat(s) for {newDate}</label>
                {loadingSeats ? (
                  <p className="text-xs text-slate-400">Loading seat map…</p>
                ) : seatMap ? (
                  <div className="grid grid-cols-6 sm:grid-cols-8 gap-1.5">
                    {Array.from({ length: seatMap.totalSeats }, (_, i) => i + 1).map(s => {
                      const isOwn = newDate === selected.date && selected.seatNumbers.includes(s);
                      const isOcc = seatMap.occupied.includes(s) && !isOwn;
                      const isPicked = selectedSeats.includes(s);
                      return (
                        <button
                          key={s}
                          type="button"
                          disabled={isOcc}
                          onClick={() => toggleSeat(s)}
                          className={`py-1.5 rounded text-xs font-semibold border transition-colors ${
                            isOcc ? 'bg-slate-100 text-slate-300 border-slate-100 cursor-not-allowed' :
                            isPicked ? 'bg-accent text-white border-accent' :
                            'bg-white text-charcoal border-slate-200 hover:border-accent'
                          }`}
                        >
                          {s}
                        </button>
                      );
                    })}
                  </div>
                ) : null}
              </div>

              <div className="flex gap-2 pt-2">
                <button type="submit" disabled={submitting || selectedSeats.length !== selected.seatNumbers.length} className="btn-primary text-sm">
                  {submitting ? 'Rescheduling…' : 'Confirm Reschedule'}
                </button>
                <button type="button" onClick={() => setSelected(null)} className="btn-secondary text-sm">Cancel</button>
              </div>
            </form>
          )}
        </div>
      </div>
    </div>
  );
}
