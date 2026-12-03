import React, { useState, useEffect } from 'react';
import { Link } from 'react-router-dom';
import { busApi } from '../../services/api';
import { Bus } from '../../types';
import { Plus, Trash2, Edit2 } from 'lucide-react';

export function AdminBusesPage() {
  const [buses, setBuses] = useState<Bus[]>([]);
  const [loading, setLoading] = useState(true);
  const [showForm, setShowForm] = useState(false);
  const [editing, setEditing] = useState<Bus | null>(null);
  const [form, setForm] = useState({
    busName: '', busType: 'AC Seater', source: '', destination: '',
    depTime: '08:00 AM', arrTime: '02:00 PM', fare: 500, totalSeats: 40,
    status: 'ACTIVE', stops: '', operationalDays: '',
  });

  const loadBuses = () => {
    setLoading(true);
    busApi.getAll().then(r => setBuses(r.data)).finally(() => setLoading(false));
  };

  useEffect(() => { loadBuses(); }, []);

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (editing) {
      await busApi.update(editing.busId, form);
    } else {
      await busApi.create(form);
    }
    setShowForm(false);
    setEditing(null);
    loadBuses();
  };

  const startEdit = (b: Bus) => {
    setEditing(b);
    setForm({
      busName: b.busName, busType: b.busType, source: b.source, destination: b.destination,
      depTime: b.depTime, arrTime: b.arrTime, fare: b.fare, totalSeats: b.totalSeats,
      status: b.status, stops: b.stops || '', operationalDays: b.operationalDays || '',
    });
    setShowForm(true);
  };

  const handleDelete = async (busId: string) => {
    if (!window.confirm(`Delete bus ${busId}?`)) return;
    await busApi.delete(busId);
    loadBuses();
  };

  return (
    <div className="max-w-7xl mx-auto px-4 py-10">
      <div className="flex items-center justify-between mb-6">
        <div>
          <Link to="/admin" className="text-xs text-slate-400 hover:text-accent">← Admin Console</Link>
          <h1 className="page-title mt-1">Bus & Route Management</h1>
        </div>
        <button
          onClick={() => {
            setEditing(null);
            setForm({ busName: '', busType: 'AC Seater', source: '', destination: '', depTime: '08:00 AM', arrTime: '02:00 PM', fare: 500, totalSeats: 40, status: 'ACTIVE', stops: '', operationalDays: '' });
            setShowForm(!showForm);
          }}
          className="btn-primary inline-flex items-center gap-2"
        >
          <Plus className="w-4 h-4" /> Add Bus
        </button>
      </div>

      {showForm && (
        <form onSubmit={handleSubmit} className="card p-6 mb-6 grid grid-cols-1 sm:grid-cols-3 gap-4">
          <div><label className="label">Bus Name</label><input className="input-field" required value={form.busName} onChange={e => setForm({ ...form, busName: e.target.value })} /></div>
          <div>
            <label className="label">Bus Type</label>
            <select className="input-field" value={form.busType} onChange={e => setForm({ ...form, busType: e.target.value })}>
              <option>AC Sleeper</option>
              <option>AC Seater</option>
              <option>Non-AC Seater</option>
              <option>Volvo Multi-Axle</option>
              <option>Luxury Sleeper</option>
              <option>Non-AC Sleeper</option>
            </select>
          </div>
          <div><label className="label">Source</label><input className="input-field" required value={form.source} onChange={e => setForm({ ...form, source: e.target.value })} /></div>
          <div><label className="label">Destination</label><input className="input-field" required value={form.destination} onChange={e => setForm({ ...form, destination: e.target.value })} /></div>
          <div><label className="label">Departure Time</label><input className="input-field" required value={form.depTime} onChange={e => setForm({ ...form, depTime: e.target.value })} /></div>
          <div><label className="label">Arrival Time</label><input className="input-field" required value={form.arrTime} onChange={e => setForm({ ...form, arrTime: e.target.value })} /></div>
          <div><label className="label">Base Fare (₹)</label><input type="number" className="input-field" required value={form.fare} onChange={e => setForm({ ...form, fare: Number(e.target.value) })} /></div>
          <div><label className="label">Total Seats</label><input type="number" className="input-field" required value={form.totalSeats} onChange={e => setForm({ ...form, totalSeats: Number(e.target.value) })} /></div>
          <div><label className="label">Intermediate Stops (optional)</label><input className="input-field" placeholder="e.g. Lonavala, Khandala" value={form.stops} onChange={e => setForm({ ...form, stops: e.target.value })} /></div>
          <div><label className="label">Operational Days (optional)</label><input className="input-field" placeholder="e.g. DAILY or MONDAY,FRIDAY" value={form.operationalDays} onChange={e => setForm({ ...form, operationalDays: e.target.value })} /></div>
          {editing && (
            <div>
              <label className="label">Status</label>
              <select className="input-field" value={form.status} onChange={e => setForm({ ...form, status: e.target.value })}>
                <option value="ACTIVE">ACTIVE</option>
                <option value="DELAYED">DELAYED</option>
                <option value="CANCELLED">CANCELLED</option>
                <option value="COMPLETED">COMPLETED</option>
                <option value="INACTIVE">INACTIVE</option>
              </select>
            </div>
          )}
          <div className="sm:col-span-3 flex gap-3">
            <button type="submit" className="btn-primary">{editing ? 'Update Bus' : 'Create Bus'}</button>
            <button type="button" className="btn-secondary" onClick={() => setShowForm(false)}>Cancel</button>
          </div>
        </form>
      )}

      <div className="card overflow-x-auto">
        <table className="w-full text-sm text-left">
          <thead className="bg-slate-50 border-b border-slate-100 text-xs uppercase text-slate-500">
            <tr>
              <th className="px-4 py-3">ID</th>
              <th className="px-4 py-3">Name & Type</th>
              <th className="px-4 py-3">Route</th>
              <th className="px-4 py-3">Schedule</th>
              <th className="px-4 py-3">Fare</th>
              <th className="px-4 py-3">Seats</th>
              <th className="px-4 py-3">Status</th>
              <th className="px-4 py-3">Actions</th>
            </tr>
          </thead>
          <tbody className="divide-y divide-slate-100">
            {loading ? (
              <tr><td colSpan={8} className="px-4 py-8 text-center text-slate-400">Loading buses…</td></tr>
            ) : buses.map(b => (
              <tr key={b.busId}>
                <td className="px-4 py-3 font-medium">{b.busId}</td>
                <td className="px-4 py-3">
                  <div className="font-semibold">{b.busName}</div>
                  <div className="text-xs text-slate-400">{b.busType}</div>
                </td>
                <td className="px-4 py-3">{b.source} → {b.destination}</td>
                <td className="px-4 py-3 text-xs">{b.depTime} – {b.arrTime}</td>
                <td className="px-4 py-3">Rs. {b.fare.toFixed(2)}</td>
                <td className="px-4 py-3">{b.totalSeats}</td>
                <td className="px-4 py-3">
                  <span className={`badge ${b.status === 'ACTIVE' ? 'badge-success' : 'badge-danger'}`}>{b.status}</span>
                </td>
                <td className="px-4 py-3 flex gap-2">
                  <button onClick={() => startEdit(b)} className="p-1.5 border border-slate-200 rounded hover:bg-slate-50"><Edit2 className="w-3.5 h-3.5" /></button>
                  <button onClick={() => handleDelete(b.busId)} className="p-1.5 border border-slate-200 rounded hover:bg-red-50"><Trash2 className="w-3.5 h-3.5 text-red-600" /></button>
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </div>
  );
}
