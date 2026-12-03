import React, { useState, useEffect } from 'react';
import { useSearchParams, Link } from 'react-router-dom';
import { busApi } from '../services/api';
import { Bus } from '../types';
import { Search, MapPin, Clock, ChevronRight, ArrowRight } from 'lucide-react';

export function SearchPage() {
  const [searchParams, setSearchParams] = useSearchParams();
  const [from, setFrom]     = useState(searchParams.get('from') || '');
  const [to, setTo]         = useState(searchParams.get('to')   || '');
  const [date, setDate]     = useState(searchParams.get('date') || '');
  const [buses, setBuses]   = useState<Bus[]>([]);
  const [loading, setLoading] = useState(false);
  const [searched, setSearched] = useState(false);
  const [cities, setCities] = useState<{ sources: string[]; destinations: string[] }>({ sources: [], destinations: [] });

  useEffect(() => {
    busApi.cities().then(r => setCities(r.data)).catch(() => {});
    if (searchParams.get('from') || searchParams.get('to')) {
      doSearch(searchParams.get('from') || '', searchParams.get('to') || '', searchParams.get('date') || '');
    }
  }, []);

  const doSearch = async (f: string, t: string, d: string) => {
    setLoading(true);
    setSearched(true);
    try {
      const res = await busApi.search(f || undefined, t || undefined, d || undefined);
      setBuses(res.data);
    } catch {
      setBuses([]);
    } finally {
      setLoading(false);
    }
  };

  const handleSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    const params: Record<string, string> = {};
    if (from) params.from = from;
    if (to)   params.to   = to;
    if (date) params.date = date;
    setSearchParams(params);
    doSearch(from, to, date);
  };

  const today = new Date().toISOString().split('T')[0];

  return (
    <div className="max-w-6xl mx-auto px-4 py-10">
      <h1 className="page-title mb-6">Search Buses</h1>

      {/* Search Form */}
      <div className="card p-6 mb-8">
        <form onSubmit={handleSubmit} className="flex flex-col md:flex-row gap-4">
          <div className="flex-1">
            <label htmlFor="search-from" className="label">From</label>
            <div className="relative">
              <MapPin className="absolute left-3 top-1/2 -translate-y-1/2 w-4 h-4 text-slate-400" />
              <input
                id="search-from" name="from"
                className="input-field pl-9" placeholder="Departure city"
                value={from} onChange={e => setFrom(e.target.value)}
                list="cities-from"
              />
              <datalist id="cities-from">
                {cities.sources.map(c => <option key={c} value={c} />)}
              </datalist>
            </div>
          </div>
          <div className="flex-1">
            <label htmlFor="search-to" className="label">To</label>
            <div className="relative">
              <MapPin className="absolute left-3 top-1/2 -translate-y-1/2 w-4 h-4 text-slate-400" />
              <input
                id="search-to" name="to"
                className="input-field pl-9" placeholder="Destination city"
                value={to} onChange={e => setTo(e.target.value)}
                list="cities-to"
              />
              <datalist id="cities-to">
                {cities.destinations.map(c => <option key={c} value={c} />)}
              </datalist>
            </div>
          </div>
          <div className="flex-1">
            <label htmlFor="search-date" className="label">Journey Date</label>
            <input id="search-date" name="date" type="date" className="input-field" min={today} value={date} onChange={e => setDate(e.target.value)} />
          </div>
          <div className="flex items-end">
            <button type="submit" className="btn-primary w-full md:w-auto" disabled={loading}>
              {loading ? 'Searching…' : 'Search'}
            </button>
          </div>
        </form>
      </div>

      {/* Results */}
      {loading && (
        <div className="text-center py-16 text-slate-400">
          <div className="inline-block w-8 h-8 border-2 border-accent border-t-transparent rounded-full animate-spin mb-3" />
          <p>Searching available buses…</p>
        </div>
      )}

      {!loading && searched && buses.length === 0 && (
        <div className="card p-12 text-center text-slate-500">
          <Search className="w-10 h-10 mx-auto mb-3 text-slate-300" />
          <p className="font-medium text-charcoal mb-1">No buses found</p>
          <p className="text-sm">Try different cities or remove the date filter.</p>
        </div>
      )}

      {!loading && buses.length > 0 && (
        <div className="space-y-4">
          <p className="text-sm text-slate-500">{buses.length} bus{buses.length !== 1 ? 'es' : ''} found</p>
          {buses.map(bus => (
            <BusCard key={bus.busId} bus={bus} date={date} />
          ))}
        </div>
      )}
    </div>
  );
}

function BusCard({ bus, date }: { bus: Bus; date: string }) {
  const fareWithGst = (bus.fare * 1.05).toFixed(2);

  const busTypeColor: Record<string, string> = {
    'AC Seater': 'badge-info',
    'Non-AC Seater': 'badge-neutral',
    'AC Sleeper': 'badge-success',
    'Non-AC Sleeper': 'badge-warning',
  };

  return (
    <div className="card hover:border-accent/40 hover:shadow-md transition-all">
      <div className="p-5 flex flex-col md:flex-row md:items-center gap-4">
        {/* Route */}
        <div className="flex-1">
          <div className="flex items-center gap-3 mb-2">
            <h3 className="font-semibold text-charcoal">{bus.busName}</h3>
            <span className={busTypeColor[bus.busType] || 'badge-neutral'}>{bus.busType}</span>
          </div>
          <div className="flex items-center gap-3 text-sm text-slate-500">
            <span className="font-medium text-charcoal">{bus.source}</span>
            <ArrowRight className="w-4 h-4 text-slate-300" />
            <span className="font-medium text-charcoal">{bus.destination}</span>
          </div>
        </div>

        {/* Times */}
        <div className="flex items-center gap-6 text-sm">
          <div className="text-center">
            <div className="font-semibold text-charcoal">{bus.depTime}</div>
            <div className="text-slate-400 text-xs">Departs</div>
          </div>
          <Clock className="w-4 h-4 text-slate-300" />
          <div className="text-center">
            <div className="font-semibold text-charcoal">{bus.arrTime}</div>
            <div className="text-slate-400 text-xs">Arrives</div>
          </div>
        </div>

        {/* Fare */}
        <div className="text-center">
          <div className="text-xl font-bold text-charcoal">₹{fareWithGst}</div>
          <div className="text-xs text-slate-400">per seat (incl. 5% GST)</div>
          <div className="text-xs text-slate-400 mt-0.5">{bus.totalSeats} seats total</div>
        </div>

        {/* Action */}
        <div>
          <Link
            to={`/book/${bus.busId}${date ? `?date=${date}` : ''}`}
            className="btn-primary flex items-center gap-1 whitespace-nowrap"
          >
            Book Now
            <ChevronRight className="w-4 h-4" />
          </Link>
          <Link
            to={`/buses/${bus.busId}`}
            className="block text-center text-xs text-slate-400 hover:text-accent mt-2"
          >
            View Details
          </Link>
        </div>
      </div>
    </div>
  );
}
