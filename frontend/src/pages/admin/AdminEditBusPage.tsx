import React, { useState, useEffect } from 'react';
import { useSearchParams, useNavigate } from 'react-router-dom';
import { busApi } from '../../services/api';
import { Bus } from '../../types';
import { Save, CheckCircle2, AlertCircle } from 'lucide-react';

const BUS_TYPES = [
  'AC Sleeper', 'AC Seater', 'Non-AC Seater',
  'Volvo Multi-Axle', 'Luxury Sleeper', 'Non-AC Sleeper',
];
const STATUSES = ['ACTIVE', 'DELAYED', 'CANCELLED', 'COMPLETED', 'INACTIVE'];

export function AdminEditBusPage() {
  const [searchParams] = useSearchParams();
  const navigate = useNavigate();
  const initialBusId = searchParams.get('busId') || '';

  const [buses, setBuses] = useState<Bus[]>([]);
  const [selectedId, setSelectedId] = useState(initialBusId);
  const [loading, setLoading] = useState(true);
  const [saving, setSaving] = useState(false);
  const [msg, setMsg] = useState('');
  const [error, setError] = useState('');

  const [form, setForm] = useState({
    busName: '', busType: 'AC Seater', source: '', destination: '',
    depTime: '', arrTime: '', fare: 0, totalSeats: 40,
    status: 'ACTIVE', stops: '', operationalDays: '',
  });

  useEffect(() => {
    setLoading(true);
    busApi.getAll()
      .then(r => {
        const list: Bus[] = r.data;
        setBuses(list);
        const pick = list.find(b => b.busId === initialBusId) || list[0];
        if (pick) {
          setSelectedId(pick.busId);
          populateForm(pick);
        }
      })
      .catch(() => setError('Failed to load buses.'))
      .finally(() => setLoading(false));
  }, [initialBusId]);

  const populateForm = (b: Bus) => {
    setForm({
      busName: b.busName,
      busType: b.busType,
      source: b.source,
      destination: b.destination,
      depTime: b.depTime,
      arrTime: b.arrTime,
      fare: b.fare,
      totalSeats: b.totalSeats,
      status: b.status,
      stops: b.stops || '',
      operationalDays: b.operationalDays || 'DAILY',
    });
  };

  const handleSelectBus = (busId: string) => {
    setSelectedId(busId);
    setMsg('');
    setError('');
    const found = buses.find(b => b.busId === busId);
    if (found) populateForm(found);
  };

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!selectedId) return;
    setSaving(true);
    setMsg('');
    setError('');
    try {
      const res = await busApi.update(selectedId, form);
      setBuses(prev => prev.map(b => b.busId === selectedId ? res.data : b));
      setMsg(`Bus ${selectedId} updated successfully. Changes are live for Customers and Operators.`);
    } catch (err: any) {
      setError(err.response?.data?.error || 'Failed to update bus schedule.');
    } finally {
      setSaving(false);
    }
  };

  return (
    <div className="space-y-6">
      <div>
        <h2 className="page-title">Edit Bus Schedule / Status</h2>
        <p className="text-sm text-slate-500 mt-1">
          Modify route timings, fare, seat capacity, operational days, or service status.
        </p>
      </div>

      {msg && (
        <div className="p-3 bg-emerald-50 border border-emerald-200 text-emerald-800 rounded-lg text-sm flex items-center gap-2">
          <CheckCircle2 className="w-4 h-4 shrink-0" />
          <span>{msg}</span>
        </div>
      )}
      {error && (
        <div className="p-3 bg-red-50 border border-red-200 text-red-700 rounded-lg text-sm flex items-center gap-2">
          <AlertCircle className="w-4 h-4 shrink-0" />
          <span>{error}</span>
        </div>
      )}

      {loading ? (
        <div className="card p-12 text-center text-slate-400">Loading fleet schedules…</div>
      ) : buses.length === 0 ? (
        <div className="card p-12 text-center text-slate-400">No buses available to edit.</div>
      ) : (
        <form onSubmit={handleSubmit} className="card p-6 space-y-6">
          <div className="pb-4 border-b border-slate-100">
            <label className="label">Select Bus Schedule to Edit</label>
            <select
              className="input-field max-w-md"
              value={selectedId}
              onChange={e => handleSelectBus(e.target.value)}
            >
              {buses.map(b => (
                <option key={b.busId} value={b.busId}>
                  {b.busId} — {b.busName} ({b.source} → {b.destination}) [{b.status}]
                </option>
              ))}
            </select>
          </div>

          <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 gap-4">
            <div>
              <label className="label">Bus Name</label>
              <input className="input-field" required value={form.busName} onChange={e => setForm({ ...form, busName: e.target.value })} />
            </div>
            <div>
              <label className="label">Bus Type</label>
              <select className="input-field" value={form.busType} onChange={e => setForm({ ...form, busType: e.target.value })}>
                {BUS_TYPES.map(t => <option key={t} value={t}>{t}</option>)}
              </select>
            </div>
            <div>
              <label className="label">Service Status</label>
              <select className="input-field" value={form.status} onChange={e => setForm({ ...form, status: e.target.value })}>
                {STATUSES.map(s => <option key={s} value={s}>{s}</option>)}
              </select>
            </div>
            <div>
              <label className="label">Source City</label>
              <input className="input-field" required value={form.source} onChange={e => setForm({ ...form, source: e.target.value })} />
            </div>
            <div>
              <label className="label">Destination City</label>
              <input className="input-field" required value={form.destination} onChange={e => setForm({ ...form, destination: e.target.value })} />
            </div>
            <div>
              <label className="label">Base Fare (₹)</label>
              <input type="number" min={1} step="0.01" className="input-field" required value={form.fare} onChange={e => setForm({ ...form, fare: Number(e.target.value) })} />
            </div>
            <div>
              <label className="label">Departure Time</label>
              <input className="input-field" required value={form.depTime} onChange={e => setForm({ ...form, depTime: e.target.value })} />
            </div>
            <div>
              <label className="label">Arrival Time</label>
              <input className="input-field" required value={form.arrTime} onChange={e => setForm({ ...form, arrTime: e.target.value })} />
            </div>
            <div>
              <label className="label">Total Seats</label>
              <input type="number" min={10} max={80} className="input-field" required value={form.totalSeats} onChange={e => setForm({ ...form, totalSeats: Number(e.target.value) })} />
            </div>
            <div className="sm:col-span-2">
              <label className="label">Intermediate Stops</label>
              <input className="input-field" placeholder="e.g. Lonavala, Khandala" value={form.stops} onChange={e => setForm({ ...form, stops: e.target.value })} />
            </div>
            <div>
              <label className="label">Operational Days</label>
              <input className="input-field" placeholder="DAILY or MONDAY,FRIDAY" value={form.operationalDays} onChange={e => setForm({ ...form, operationalDays: e.target.value })} />
            </div>
          </div>

          <div className="flex items-center gap-3 pt-2 border-t border-slate-100">
            <button type="submit" disabled={saving} className="btn-primary inline-flex items-center gap-2">
              <Save className="w-4 h-4" />
              {saving ? 'Saving Changes…' : 'Save Schedule Changes'}
            </button>
            <button type="button" onClick={() => navigate('/admin/buses')} className="btn-secondary">
              Back to Fleet
            </button>
          </div>
        </form>
      )}
    </div>
  );
}
