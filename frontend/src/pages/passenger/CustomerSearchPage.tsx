import React, { useState, useEffect } from 'react';
import { useNavigate } from 'react-router-dom';
import { busApi } from '../../services/api';
import { Bus } from '../../types';
import { Search, MapPin, Clock, Users, ArrowRight, Bus as BusIcon } from 'lucide-react';

export function CustomerSearchPage() {
  const navigate = useNavigate();
  const today = new Date().toISOString().slice(0, 10);

  const [from, setFrom] = useState('');
  const [to, setTo] = useState('');
  const [date, setDate] = useState(today);
  const [buses, setBuses] = useState<Bus[]>([]);
  const [seatInfo, setSeatInfo] = useState<Record<string, number>>({});
  const [cities, setCities] = useState<{ sources: string[]; destinations: string[] }>({ sources: [], destinations: [] });
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  const runSearch = async (f = from, t = to, d = date) => {
    setLoading(true);
    setError('');
    try {
      const res = await busApi.search(f.trim() || undefined, t.trim() || undefined, d || undefined);
      const list: Bus[] = res.data || [];
      setBuses(list);
      if (d) {
        const counts: Record<string, number> = {};
        await Promise.all(
          list.map(b =>
            busApi.getSeats(b.busId, d)
              .then(s => { counts[b.busId] = b.totalSeats - (s.data?.occupied?.length || 0); })
              .catch(() => { counts[b.busId] = b.totalSeats; })
          )
        );
        setSeatInfo(counts);
      }
    } catch {
      setError('Failed to search buses.');
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    busApi.cities().then(r => setCities(r.data)).catch(() => {});
    runSearch('', '', today);
  }, []);

  const handleSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    runSearch();
  };

  return (
    <div className="space-y-6">
      <div>
        <h2 className="page-title">Search Buses &amp; Book Tickets</h2>
        <p className="text-sm text-slate-500 mt-1">
          Browse active schedules and real-time seat availability. Changes made by Admin appear immediately.
        </p>
      </div>

      {/* Search Form */}
      <form onSubmit={handleSubmit} className="card p-5 grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4 items-end">
        <div>
          <label className="label">From City</label>
          <input
            list="cust-sources"
            className="input-field"
            placeholder="Any source city"
            value={from}
            onChange={e => setFrom(e.target.value)}
          />
          <datalist id="cust-sources">
            {cities.sources.map(c => <option key={c} value={c} />)}
          </datalist>
        </div>
        <div>
          <label className="label">To City</label>
          <input
            list="cust-dests"
            className="input-field"
            placeholder="Any destination city"
            value={to}
            onChange={e => setTo(e.target.value)}
          />
          <datalist id="cust-dests">
            {cities.destinations.map(c => <option key={c} value={c} />)}
          </datalist>
        </div>
        <div>
          <label className="label">Journey Date</label>
          <input
            type="date"
            min={today}
            className="input-field"
            value={date}
            onChange={e => setDate(e.target.value)}
          />
        </div>
        <div className="flex gap-2">
          <button type="submit" className="btn-primary flex-1 inline-flex items-center justify-center gap-2">
            <Search className="w-4 h-4" /> Search
          </button>
          <button
            type="button"
            onClick={() => { setFrom(''); setTo(''); setDate(today); runSearch('', '', today); }}
            className="btn-secondary px-3"
          >
            Reset
          </button>
        </div>
      </form>

      {error && <div className="p-3 bg-red-50 border border-red-200 text-red-700 rounded-lg text-sm">{error}</div>}

      {/* Results */}
      {loading ? (
        <div className="card p-12 text-center text-slate-400">Searching active bus schedules…</div>
      ) : buses.length === 0 ? (
        <div className="card p-12 text-center text-slate-500">
          <BusIcon className="w-8 h-8 mx-auto mb-2 text-slate-300" />
          <p className="font-medium text-charcoal">No active buses found for this route/date</p>
          <p className="text-xs mt-1">Try another date or submit a New Bus Route Request.</p>
        </div>
      ) : (
        <div className="space-y-4">
          {buses.map(b => {
            const avail = seatInfo[b.busId] ?? b.totalSeats;
            return (
              <div key={b.busId} className="card p-5 flex flex-col md:flex-row md:items-center justify-between gap-4 hover:border-accent/40 transition-colors">
                <div className="space-y-1.5">
                  <div className="flex flex-wrap items-center gap-2">
                    <span className="font-bold text-charcoal text-base">{b.busName}</span>
                    <span className="badge badge-info">{b.busType}</span>
                    <span className="text-xs font-mono text-slate-400">{b.busId}</span>
                  </div>
                  <div className="flex flex-wrap items-center gap-x-5 gap-y-1 text-sm text-slate-600">
                    <span className="inline-flex items-center gap-1.5 font-medium text-navy">
                      <MapPin className="w-3.5 h-3.5 text-accent" />
                      {b.source} → {b.destination}
                    </span>
                    <span className="inline-flex items-center gap-1.5 text-xs">
                      <Clock className="w-3.5 h-3.5 text-slate-400" />
                      {b.depTime} – {b.arrTime}
                    </span>
                    <span className="inline-flex items-center gap-1.5 text-xs">
                      <Users className="w-3.5 h-3.5 text-slate-400" />
                      <strong className={avail > 0 ? 'text-emerald-700' : 'text-red-600'}>
                        {avail}
                      </strong> / {b.totalSeats} seats left
                    </span>
                  </div>
                  {b.stops && (
                    <div className="text-xs text-slate-400">Via: {b.stops}</div>
                  )}
                </div>

                <div className="flex items-center gap-4 shrink-0">
                  <div className="text-right">
                    <div className="text-xl font-bold text-navy">₹{b.fare.toFixed(2)}</div>
                    <div className="text-[11px] text-slate-400">per seat</div>
                  </div>
                  <button
                    type="button"
                    disabled={avail <= 0}
                    onClick={() => navigate(`/book/${b.busId}?date=${encodeURIComponent(date)}`)}
                    className="btn-primary inline-flex items-center gap-1.5 text-xs"
                  >
                    Book Now <ArrowRight className="w-3.5 h-3.5" />
                  </button>
                </div>
              </div>
            );
          })}
        </div>
      )}
    </div>
  );
}
