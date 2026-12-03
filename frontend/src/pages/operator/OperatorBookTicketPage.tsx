import React, { useState, useEffect } from 'react';
import { bookingApi, busApi, operatorApi, ticketApi, whatsappApi } from '../../services/api';
import { Booking, Bus, SeatAvailability } from '../../types';
import { Ticket, Search, CheckCircle2, AlertCircle, Download, Send } from 'lucide-react';

interface PassengerAccount {
  username: string;
  fullName: string;
  phone: string;
}

export function OperatorBookTicketPage() {
  const today = new Date().toISOString().slice(0, 10);

  const [buses, setBuses] = useState<Bus[]>([]);
  const [accounts, setAccounts] = useState<PassengerAccount[]>([]);
  const [from, setFrom] = useState('');
  const [to, setTo] = useState('');
  const [date, setDate] = useState(today);
  const [selectedBus, setSelectedBus] = useState<Bus | null>(null);
  const [seatMap, setSeatMap] = useState<SeatAvailability | null>(null);
  const [selectedSeats, setSelectedSeats] = useState<number[]>([]);
  const [bookingMode, setBookingMode] = useState<'REGISTERED' | 'WALKIN'>('REGISTERED');
  const [customerUsername, setCustomerUsername] = useState('');
  const [passengers, setPassengers] = useState<{ name: string; age: number; gender: 'M' | 'F' | 'O' }[]>([]);
  const [paymentMethod, setPaymentMethod] = useState('CASH');

  const [loadingBuses, setLoadingBuses] = useState(true);
  const [submitting, setSubmitting] = useState(false);
  const [createdBooking, setCreatedBooking] = useState<Booking | null>(null);
  const [msg, setMsg] = useState('');
  const [err, setErr] = useState('');

  const searchBuses = (f = from, t = to, d = date) => {
    setLoadingBuses(true);
    busApi.search(f.trim() || undefined, t.trim() || undefined, d || undefined)
      .then(r => setBuses(r.data))
      .catch(() => setErr('Failed to load active schedules.'))
      .finally(() => setLoadingBuses(false));
  };

  useEffect(() => {
    searchBuses('', '', today);
    operatorApi.passengers()
      .then(r => {
        setAccounts(r.data);
        if (r.data.length > 0) setCustomerUsername(r.data[0].username);
      })
      .catch(() => {});
  }, []);

  const pickBus = async (bus: Bus) => {
    setSelectedBus(bus);
    setSelectedSeats([]);
    setPassengers([]);
    setCreatedBooking(null);
    setErr('');
    try {
      const res = await busApi.getSeats(bus.busId, date);
      setSeatMap(res.data);
    } catch {
      setSeatMap(null);
    }
  };

  useEffect(() => {
    if (selectedBus && date) {
      busApi.getSeats(selectedBus.busId, date)
        .then(r => { setSeatMap(r.data); setSelectedSeats([]); setPassengers([]); })
        .catch(() => {});
    }
  }, [date]);

  const toggleSeat = (s: number) => {
    setSelectedSeats(prev => {
      const next = prev.includes(s) ? prev.filter(x => x !== s) : [...prev, s].sort((a, b) => a - b);
      setPassengers(old =>
        next.map((_, idx) => old[idx] || { name: '', age: 25, gender: 'M' })
      );
      return next;
    });
  };

  const handleBook = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!selectedBus || selectedSeats.length === 0) {
      setErr('Select a bus and at least one seat.');
      return;
    }
    if (passengers.some(p => !p.name.trim() || p.age < 1)) {
      setErr('Please enter valid name and age for every selected seat.');
      return;
    }
    setSubmitting(true);
    setErr('');
    setMsg('');
    try {
      const payload: any = {
        busId: selectedBus.busId,
        date,
        seatNumbers: selectedSeats,
        passengers,
        paymentMethod,
      };
      if (bookingMode === 'REGISTERED' && customerUsername) {
        payload.customerUsername = customerUsername;
      }
      const res = await bookingApi.create(payload);
      setCreatedBooking(res.data);
      setMsg(`Ticket booked! PNR: ${res.data.pnr} (Booking ID: ${res.data.bookingId})`);
      const seatRes = await busApi.getSeats(selectedBus.busId, date);
      setSeatMap(seatRes.data);
      setSelectedSeats([]);
      setPassengers([]);
    } catch (e: any) {
      setErr(e.response?.data?.error || 'Booking failed.');
    } finally {
      setSubmitting(false);
    }
  };

  const handleDownloadPdf = async (bookingId: string) => {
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

  const handleWhatsApp = async (bookingId: string) => {
    try {
      const r = await whatsappApi.send(bookingId, undefined, false);
      setMsg(`WhatsApp delivery queued (${r.data.deliveryId}) — status: ${r.data.status}`);
    } catch (e: any) {
      setErr(e.response?.data?.error || 'Failed to queue WhatsApp dispatch.');
    }
  };

  return (
    <div className="space-y-6">
      <div>
        <h2 className="page-title">Book Ticket (Walk-in / Passenger)</h2>
        <p className="text-sm text-slate-500 mt-1">
          Issue counter reservations for registered passengers or walk-in travelers with real-time seat locking and PNR generation.
        </p>
      </div>

      {msg && (
        <div className="p-4 bg-emerald-50 border border-emerald-200 text-emerald-900 rounded-lg text-sm flex flex-wrap items-center justify-between gap-3">
          <div className="flex items-center gap-2">
            <CheckCircle2 className="w-5 h-5 text-emerald-600 shrink-0" />
            <span>{msg}</span>
          </div>
          {createdBooking && (
            <div className="flex gap-2">
              <button onClick={() => handleDownloadPdf(createdBooking.bookingId)} className="btn-secondary text-xs px-3 py-1.5 inline-flex items-center gap-1">
                <Download className="w-3.5 h-3.5" /> PDF Ticket
              </button>
              <button onClick={() => handleWhatsApp(createdBooking.bookingId)} className="btn-primary text-xs px-3 py-1.5 inline-flex items-center gap-1">
                <Send className="w-3.5 h-3.5" /> Send WhatsApp
              </button>
            </div>
          )}
        </div>
      )}
      {err && (
        <div className="p-3 bg-red-50 border border-red-200 text-red-700 rounded-lg text-sm flex items-center gap-2">
          <AlertCircle className="w-4 h-4 shrink-0" />
          <span>{err}</span>
        </div>
      )}

      {/* Search Active Schedules */}
      <div className="card p-4 grid grid-cols-1 sm:grid-cols-4 gap-3 items-end">
        <div>
          <label className="label">From</label>
          <input className="input-field" placeholder="Source city" value={from} onChange={e => setFrom(e.target.value)} />
        </div>
        <div>
          <label className="label">To</label>
          <input className="input-field" placeholder="Destination city" value={to} onChange={e => setTo(e.target.value)} />
        </div>
        <div>
          <label className="label">Journey Date</label>
          <input type="date" min={today} className="input-field" value={date} onChange={e => setDate(e.target.value)} />
        </div>
        <button type="button" onClick={() => searchBuses()} className="btn-primary inline-flex items-center justify-center gap-2">
          <Search className="w-4 h-4" /> Find Buses
        </button>
      </div>

      <div className="grid grid-cols-1 lg:grid-cols-12 gap-6">
        {/* Bus List */}
        <div className="lg:col-span-5 card p-5 space-y-3">
          <h3 className="section-title">Active Schedules ({buses.length})</h3>
          {loadingBuses ? (
            <p className="text-sm text-slate-400 py-6 text-center">Loading schedules…</p>
          ) : buses.length === 0 ? (
            <p className="text-sm text-slate-400 py-6 text-center">No active schedules match.</p>
          ) : (
            <div className="space-y-2.5 max-h-[520px] overflow-y-auto">
              {buses.map(b => (
                <button
                  key={b.busId}
                  type="button"
                  onClick={() => pickBus(b)}
                  className={`w-full text-left p-3.5 rounded-lg border transition-colors ${
                    selectedBus?.busId === b.busId ? 'border-accent bg-blue-50/50' : 'border-slate-200 hover:bg-slate-50'
                  }`}
                >
                  <div className="flex items-center justify-between">
                    <span className="font-semibold text-sm text-charcoal">{b.busName}</span>
                    <span className="font-bold text-navy text-sm">₹{b.fare.toFixed(0)}</span>
                  </div>
                  <div className="text-xs text-slate-600 mt-1">{b.source} → {b.destination}</div>
                  <div className="text-[11px] text-slate-400 mt-0.5">{b.busId} · {b.depTime} – {b.arrTime} · {b.busType}</div>
                </button>
              ))}
            </div>
          )}
        </div>

        {/* Seat Selection & Passenger Form */}
        <div className="lg:col-span-7 card p-6">
          {!selectedBus ? (
            <div className="py-20 text-center text-slate-400 text-sm">
              Select a bus schedule on the left to choose seats and issue a ticket.
            </div>
          ) : (
            <form onSubmit={handleBook} className="space-y-5">
              <div className="flex items-center justify-between border-b border-slate-100 pb-3">
                <div>
                  <h3 className="section-title">{selectedBus.busName}</h3>
                  <p className="text-xs text-slate-500">{selectedBus.source} → {selectedBus.destination} · {date}</p>
                </div>
                <div className="text-right">
                  <div className="text-xs text-slate-400">Total Fare</div>
                  <div className="text-xl font-bold text-navy">₹{(selectedBus.fare * selectedSeats.length).toFixed(2)}</div>
                </div>
              </div>

              {/* Passenger Account Mode */}
              <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
                <div>
                  <label className="label">Booking Type</label>
                  <select className="input-field" value={bookingMode} onChange={e => setBookingMode(e.target.value as any)}>
                    <option value="REGISTERED">Registered Passenger Account</option>
                    <option value="WALKIN">Walk-in Counter Passenger</option>
                  </select>
                </div>
                {bookingMode === 'REGISTERED' && (
                  <div>
                    <label className="label">Select Passenger Account</label>
                    <select className="input-field" value={customerUsername} onChange={e => setCustomerUsername(e.target.value)}>
                      {accounts.map(a => (
                        <option key={a.username} value={a.username}>@{a.username} ({a.fullName})</option>
                      ))}
                    </select>
                  </div>
                )}
              </div>

              {/* Seat Map */}
              <div>
                <label className="label mb-2">Select Seats ({selectedSeats.length} selected)</label>
                {seatMap && (
                  <div className="grid grid-cols-8 gap-1.5">
                    {Array.from({ length: seatMap.totalSeats }, (_, i) => i + 1).map(s => {
                      const occ = seatMap.occupied.includes(s);
                      const picked = selectedSeats.includes(s);
                      return (
                        <button
                          key={s}
                          type="button"
                          disabled={occ}
                          onClick={() => toggleSeat(s)}
                          className={`py-1.5 rounded text-xs font-semibold border transition-colors ${
                            occ
                              ? 'bg-slate-100 text-slate-300 border-slate-100 cursor-not-allowed'
                              : picked
                                ? 'bg-accent text-white border-accent'
                                : 'bg-white text-charcoal border-slate-200 hover:border-accent'
                          }`}
                        >
                          {s}
                        </button>
                      );
                    })}
                  </div>
                )}
              </div>

              {/* Passenger Manifest */}
              {selectedSeats.length > 0 && (
                <div className="space-y-3">
                  <label className="label">Passenger Details</label>
                  {selectedSeats.map((seatNum, idx) => (
                    <div key={seatNum} className="grid grid-cols-12 gap-2 items-center">
                      <span className="col-span-2 text-xs font-semibold text-navy">Seat {seatNum}</span>
                      <input
                        className="col-span-5 input-field py-1.5 text-xs"
                        required
                        placeholder="Full Name"
                        value={passengers[idx]?.name || ''}
                        onChange={e => {
                          const next = [...passengers];
                          next[idx] = { ...next[idx], name: e.target.value };
                          setPassengers(next);
                        }}
                      />
                      <input
                        type="number"
                        min={1}
                        max={120}
                        className="col-span-2 input-field py-1.5 text-xs"
                        required
                        value={passengers[idx]?.age || 25}
                        onChange={e => {
                          const next = [...passengers];
                          next[idx] = { ...next[idx], age: Number(e.target.value) };
                          setPassengers(next);
                        }}
                      />
                      <select
                        className="col-span-3 input-field py-1.5 text-xs"
                        value={passengers[idx]?.gender || 'M'}
                        onChange={e => {
                          const next = [...passengers];
                          next[idx] = { ...next[idx], gender: e.target.value as any };
                          setPassengers(next);
                        }}
                      >
                        <option value="M">Male</option>
                        <option value="F">Female</option>
                        <option value="O">Other</option>
                      </select>
                    </div>
                  ))}
                </div>
              )}

              <div className="flex flex-wrap items-end justify-between gap-3 pt-2 border-t border-slate-100">
                <div className="w-48">
                  <label className="label">Payment Method</label>
                  <select className="input-field" value={paymentMethod} onChange={e => setPaymentMethod(e.target.value)}>
                    <option value="CASH">CASH (Counter)</option>
                    <option value="UPI">UPI</option>
                    <option value="CARD">CARD</option>
                  </select>
                </div>
                <button
                  type="submit"
                  disabled={submitting || selectedSeats.length === 0}
                  className="btn-primary inline-flex items-center gap-2"
                >
                  <Ticket className="w-4 h-4" />
                  {submitting ? 'Issuing Ticket…' : 'Issue Ticket'}
                </button>
              </div>
            </form>
          )}
        </div>
      </div>
    </div>
  );
}
