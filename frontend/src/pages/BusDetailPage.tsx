import React, { useState, useEffect } from 'react';
import { useParams, useNavigate, Link } from 'react-router-dom';
import { busApi } from '../services/api';
import { Bus, SeatAvailability } from '../types';
import { ArrowRight, Clock, Info } from 'lucide-react';

export function BusDetailPage() {
  const { busId } = useParams();
  const navigate  = useNavigate();
  const [bus, setBus]   = useState<Bus | null>(null);
  const [date, setDate] = useState(new Date().toISOString().split('T')[0]);
  const [seats, setSeats] = useState<SeatAvailability | null>(null);
  const [loading, setLoading]  = useState(true);

  useEffect(() => {
    if (!busId) return;
    busApi.getOne(busId).then(r => setBus(r.data)).catch(() => navigate('/search'));
    setLoading(false);
  }, [busId]);

  useEffect(() => {
    if (!busId || !date) return;
    busApi.getSeats(busId, date).then(r => setSeats(r.data)).catch(() => setSeats(null));
  }, [busId, date]);

  if (loading || !bus) {
    return <div className="text-center py-24 text-slate-400">Loading…</div>;
  }

  const today = new Date().toISOString().split('T')[0];
  const availableCount = seats ? bus.totalSeats - seats.occupied.length : bus.totalSeats;

  return (
    <div className="max-w-4xl mx-auto px-4 py-10">
      <div className="mb-6">
        <Link to="/search" className="text-sm text-slate-400 hover:text-accent">← Back to Search</Link>
      </div>

      <div className="card p-6 mb-6">
        <div className="flex flex-col md:flex-row md:items-start gap-6">
          <div className="flex-1">
            <h1 className="text-2xl font-bold text-charcoal mb-1">{bus.busName}</h1>
            <span className="badge badge-info mb-4 inline-block">{bus.busType}</span>

            <div className="flex items-center gap-4 mb-4">
              <div>
                <div className="text-2xl font-bold text-charcoal">{bus.source}</div>
                <div className="text-slate-400 text-sm">{bus.depTime}</div>
              </div>
              <ArrowRight className="w-6 h-6 text-slate-300 flex-shrink-0" />
              <div>
                <div className="text-2xl font-bold text-charcoal">{bus.destination}</div>
                <div className="text-slate-400 text-sm">{bus.arrTime}</div>
              </div>
            </div>

            <div className="grid grid-cols-2 gap-4 text-sm">
              <div><span className="text-slate-400">Bus ID:</span> <span className="font-medium">{bus.busId}</span></div>
              <div><span className="text-slate-400">Total Seats:</span> <span className="font-medium">{bus.totalSeats}</span></div>
              <div><span className="text-slate-400">Base Fare:</span> <span className="font-medium">₹{bus.fare}</span></div>
              <div><span className="text-slate-400">Status:</span> <span className={`badge ${bus.status === 'ACTIVE' ? 'badge-success' : 'badge-danger'}`}>{bus.status}</span></div>
            </div>
          </div>

          <div className="text-center border-l border-slate-100 pl-6">
            <div className="text-3xl font-bold text-charcoal">₹{(bus.fare * 1.05).toFixed(0)}</div>
            <div className="text-slate-400 text-xs mb-4">per seat (incl. 5% GST)</div>
            <Link to={`/book/${bus.busId}?date=${date}`} className="btn-primary block">
              Book Seats
            </Link>
          </div>
        </div>
      </div>

      {/* Seat Availability */}
      <div className="card p-6">
        <h2 className="section-title mb-4">Seat Availability</h2>

        <div className="mb-4">
          <label className="label">Select Date</label>
          <input
            type="date" className="input-field max-w-xs" min={today} value={date}
            onChange={e => setDate(e.target.value)}
          />
        </div>

        {seats && (
          <>
            <div className="flex items-center gap-6 mb-4 text-sm">
              <div className="flex items-center gap-2"><div className="w-4 h-4 rounded bg-slate-100 border border-slate-200" /> Available</div>
              <div className="flex items-center gap-2"><div className="w-4 h-4 rounded bg-red-200 border border-red-300" /> Occupied</div>
            </div>
            <div className="text-sm text-slate-500 mb-3 flex items-center gap-1">
              <Info className="w-4 h-4" />
              {availableCount} of {bus.totalSeats} seats available on {date}
            </div>
            <SeatMap totalSeats={bus.totalSeats} occupied={seats.occupied} />
          </>
        )}
      </div>
    </div>
  );
}

function SeatMap({ totalSeats, occupied }: { totalSeats: number; occupied: number[] }) {
  const occupiedSet = new Set(occupied);
  const rows = Math.ceil(totalSeats / 4);
  const seats = Array.from({ length: rows }, (_, r) =>
    [r * 4 + 1, r * 4 + 2, null, r * 4 + 3, r * 4 + 4].filter(s => s === null || (s as number) <= totalSeats)
  );

  return (
    <div className="bg-slate-50 rounded p-4 inline-block">
      <div className="flex flex-col gap-1.5">
        {seats.map((row, ri) => (
          <div key={ri} className="flex gap-1.5 items-center">
            <span className="text-xs text-slate-400 w-5 text-right">{ri + 1}</span>
            {row.map((seat, si) =>
              seat === null ? (
                <div key={si} className="w-8" />
              ) : (
                <div
                  key={si}
                  className={`w-8 h-8 rounded text-xs flex items-center justify-center font-medium border
                    ${occupiedSet.has(seat as number)
                      ? 'bg-red-100 border-red-200 text-red-500 cursor-not-allowed'
                      : 'bg-white border-slate-200 text-slate-600'}`}
                >
                  {seat}
                </div>
              )
            )}
          </div>
        ))}
      </div>
    </div>
  );
}
