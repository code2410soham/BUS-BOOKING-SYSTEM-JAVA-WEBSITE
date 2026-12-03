import React, { useState, useEffect } from 'react';
import { busApi } from '../../services/api';
import { Bus } from '../../types';
import { Search, RefreshCw } from 'lucide-react';

export function OperatorFleetPage() {
  const today = new Date().toISOString().slice(0, 10);
  const [buses, setBuses] = useState<Bus[]>([]);
  const [seatAvail, setSeatAvail] = useState<Record<string, number>>({});
  const [date, setDate] = useState(today);
  const [query, setQuery] = useState('');
  const [statusFilter, setStatusFilter] = useState('ACTIVE');
  const [loading, setLoading] = useState(true);

  const load = async (targetDate = date) => {
    setLoading(true);
    try {
      const res = await busApi.getAll();
      const list: Bus[] = res.data || [];
      setBuses(list);
      const avail: Record<string, number> = {};
      await Promise.all(
        list.map(b =>
          busApi.getSeats(b.busId, targetDate)
            .then(s => { avail[b.busId] = b.totalSeats - (s.data?.occupied?.length || 0); })
            .catch(() => { avail[b.busId] = b.totalSeats; })
        )
      );
      setSeatAvail(avail);
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => { load(date); }, [date]);

  const filtered = buses.filter(b => {
    const matchStatus = statusFilter === 'ALL' || b.status === statusFilter;
    const q = query.trim().toLowerCase();
    const matchQ = !q ||
      b.busId.toLowerCase().includes(q) ||
      b.busName.toLowerCase().includes(q) ||
      b.source.toLowerCase().includes(q) ||
      b.destination.toLowerCase().includes(q);
    return matchStatus && matchQ;
  });

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h2 className="page-title">View Bus Fleet Schedules</h2>
          <p className="text-sm text-slate-500 mt-1">
            Read-only fleet schedule &amp; live seat availability. Schedule modifications are restricted to Administrators.
          </p>
        </div>
        <button onClick={() => load(date)} className="btn-secondary text-xs inline-flex items-center gap-1.5">
          <RefreshCw className="w-3.5 h-3.5" /> Refresh
        </button>
      </div>

      <div className="card p-4 grid grid-cols-1 sm:grid-cols-3 gap-3">
        <div className="relative">
          <Search className="w-4 h-4 text-slate-400 absolute left-3 top-1/2 -translate-y-1/2" />
          <input className="input-field pl-9" placeholder="Search Bus ID, name, route…" value={query} onChange={e => setQuery(e.target.value)} />
        </div>
        <select className="input-field" value={statusFilter} onChange={e => setStatusFilter(e.target.value)}>
          <option value="ACTIVE">ACTIVE Schedules</option>
          <option value="ALL">All Statuses</option>
          <option value="DELAYED">DELAYED</option>
          <option value="INACTIVE">INACTIVE</option>
        </select>
        <input type="date" min={today} className="input-field" value={date} onChange={e => setDate(e.target.value)} title="Check seat availability for date" />
      </div>

      <div className="card overflow-x-auto">
        <table className="w-full text-sm text-left">
          <thead className="bg-slate-50 border-b border-slate-100 text-xs uppercase text-slate-500">
            <tr>
              <th className="px-4 py-3">Bus ID</th>
              <th className="px-4 py-3">Name &amp; Type</th>
              <th className="px-4 py-3">Route &amp; Stops</th>
              <th className="px-4 py-3">Timings &amp; Days</th>
              <th className="px-4 py-3">Fare</th>
              <th className="px-4 py-3">Seats ({date})</th>
              <th className="px-4 py-3">Status</th>
            </tr>
          </thead>
          <tbody className="divide-y divide-slate-100">
            {loading ? (
              <tr><td colSpan={7} className="px-4 py-8 text-center text-slate-400">Loading fleet schedules…</td></tr>
            ) : filtered.length === 0 ? (
              <tr><td colSpan={7} className="px-4 py-8 text-center text-slate-400">No buses match your filters.</td></tr>
            ) : filtered.map(b => {
              const avail = seatAvail[b.busId] ?? b.totalSeats;
              return (
                <tr key={b.busId}>
                  <td className="px-4 py-3 font-mono text-xs font-semibold text-navy">{b.busId}</td>
                  <td className="px-4 py-3">
                    <div className="font-semibold text-charcoal">{b.busName}</div>
                    <div className="text-xs text-slate-400">{b.busType}</div>
                  </td>
                  <td className="px-4 py-3">
                    <div className="font-medium">{b.source} → {b.destination}</div>
                    {b.stops && <div className="text-xs text-slate-400">Stops: {b.stops}</div>}
                  </td>
                  <td className="px-4 py-3 text-xs">
                    <div>{b.depTime} – {b.arrTime}</div>
                    <div className="text-slate-400">{b.operationalDays || 'DAILY'}</div>
                  </td>
                  <td className="px-4 py-3 font-medium">₹{b.fare.toFixed(2)}</td>
                  <td className="px-4 py-3 text-xs">
                    <strong className={avail > 0 ? 'text-emerald-700' : 'text-red-600'}>{avail}</strong> / {b.totalSeats} avail
                  </td>
                  <td className="px-4 py-3">
                    <span className={`badge ${b.status === 'ACTIVE' ? 'badge-success' : b.status === 'DELAYED' ? 'badge-warning' : 'badge-danger'}`}>
                      {b.status}
                    </span>
                  </td>
                </tr>
              );
            })}
          </tbody>
        </table>
      </div>
    </div>
  );
}
