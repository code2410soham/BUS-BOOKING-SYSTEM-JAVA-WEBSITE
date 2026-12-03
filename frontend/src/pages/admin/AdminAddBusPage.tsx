import React, { useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { busApi } from '../../services/api';
import { PlusCircle, CheckCircle2, AlertCircle } from 'lucide-react';

const BUS_TYPES = [
  'AC Sleeper',
  'AC Seater',
  'Non-AC Seater',
  'Volvo Multi-Axle',
  'Luxury Sleeper',
  'Non-AC Sleeper',
];

const DAYS = ['MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY', 'SATURDAY', 'SUNDAY'];

export function AdminAddBusPage() {
  const navigate = useNavigate();
  const [form, setForm] = useState({
    busName: '',
    busType: 'AC Seater',
    source: '',
    destination: '',
    depTime: '08:00 AM',
    arrTime: '02:00 PM',
    fare: 500,
    totalSeats: 40,
    stops: '',
    operationalDays: 'DAILY',
  });
  const [daily, setDaily] = useState(true);
  const [selectedDays, setSelectedDays] = useState<string[]>(DAYS);
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState('');
  const [createdBusId, setCreatedBusId] = useState('');

  const toggleDay = (day: string) => {
    setDaily(false);
    setSelectedDays(prev =>
      prev.includes(day) ? prev.filter(d => d !== day) : [...prev, day]
    );
  };

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setError('');
    setCreatedBusId('');

    if (form.source.trim().toLowerCase() === form.destination.trim().toLowerCase()) {
      setError('Source and destination cities must be different.');
      return;
    }
    if (form.fare <= 0 || form.totalSeats < 10 || form.totalSeats > 80) {
      setError('Fare must be positive and total seats must be between 10 and 80.');
      return;
    }

    const opDays = daily ? 'DAILY' : (selectedDays.length > 0 ? selectedDays.join(',') : 'DAILY');

    setSubmitting(true);
    try {
      const res = await busApi.create({ ...form, operationalDays: opDays });
      setCreatedBusId(res.data.busId);
      setForm({
        busName: '', busType: 'AC Seater', source: '', destination: '',
        depTime: '08:00 AM', arrTime: '02:00 PM', fare: 500, totalSeats: 40,
        stops: '', operationalDays: 'DAILY',
      });
      setDaily(true);
      setSelectedDays(DAYS);
    } catch (err: any) {
      setError(err.response?.data?.error || 'Failed to create bus schedule.');
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div className="space-y-6">
      <div>
        <h2 className="page-title">Add New Bus Schedule</h2>
        <p className="text-sm text-slate-500 mt-1">
          Create a new fleet schedule. Active schedules immediately appear in Customer search and Operator booking panels.
        </p>
      </div>

      {error && (
        <div className="p-3 bg-red-50 border border-red-200 text-red-700 rounded-lg text-sm flex items-center gap-2">
          <AlertCircle className="w-4 h-4 shrink-0" />
          <span>{error}</span>
        </div>
      )}

      {createdBusId && (
        <div className="p-4 bg-emerald-50 border border-emerald-200 text-emerald-800 rounded-lg text-sm flex flex-wrap items-center justify-between gap-3">
          <div className="flex items-center gap-2">
            <CheckCircle2 className="w-5 h-5 text-emerald-600 shrink-0" />
            <span>Bus schedule <strong>{createdBusId}</strong> created and set to ACTIVE.</span>
          </div>
          <button
            type="button"
            onClick={() => navigate('/admin/buses')}
            className="btn-secondary text-xs px-3 py-1.5"
          >
            View All Fleet Buses
          </button>
        </div>
      )}

      <form onSubmit={handleSubmit} className="card p-6 space-y-6">
        <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 gap-4">
          <div>
            <label className="label">Bus Name *</label>
            <input
              className="input-field"
              required
              placeholder="e.g. Aeroline Express 101"
              value={form.busName}
              onChange={e => setForm({ ...form, busName: e.target.value })}
            />
          </div>
          <div>
            <label className="label">Bus Type *</label>
            <select
              className="input-field"
              value={form.busType}
              onChange={e => setForm({ ...form, busType: e.target.value })}
            >
              {BUS_TYPES.map(t => <option key={t} value={t}>{t}</option>)}
            </select>
          </div>
          <div>
            <label className="label">Total Seats *</label>
            <input
              type="number"
              min={10}
              max={80}
              className="input-field"
              required
              value={form.totalSeats}
              onChange={e => setForm({ ...form, totalSeats: Number(e.target.value) })}
            />
          </div>
          <div>
            <label className="label">Source City *</label>
            <input
              className="input-field"
              required
              placeholder="e.g. Pune"
              value={form.source}
              onChange={e => setForm({ ...form, source: e.target.value })}
            />
          </div>
          <div>
            <label className="label">Destination City *</label>
            <input
              className="input-field"
              required
              placeholder="e.g. Mumbai"
              value={form.destination}
              onChange={e => setForm({ ...form, destination: e.target.value })}
            />
          </div>
          <div>
            <label className="label">Base Fare (₹) *</label>
            <input
              type="number"
              min={1}
              step="0.01"
              className="input-field"
              required
              value={form.fare}
              onChange={e => setForm({ ...form, fare: Number(e.target.value) })}
            />
          </div>
          <div>
            <label className="label">Departure Time *</label>
            <input
              className="input-field"
              required
              placeholder="08:00 AM"
              value={form.depTime}
              onChange={e => setForm({ ...form, depTime: e.target.value })}
            />
          </div>
          <div>
            <label className="label">Arrival Time *</label>
            <input
              className="input-field"
              required
              placeholder="02:00 PM"
              value={form.arrTime}
              onChange={e => setForm({ ...form, arrTime: e.target.value })}
            />
          </div>
          <div>
            <label className="label">Intermediate Stops (optional)</label>
            <input
              className="input-field"
              placeholder="e.g. Lonavala, Khandala"
              value={form.stops}
              onChange={e => setForm({ ...form, stops: e.target.value })}
            />
          </div>
        </div>

        <div>
          <label className="label mb-2">Operational Days</label>
          <div className="flex flex-wrap items-center gap-2">
            <button
              type="button"
              onClick={() => { setDaily(true); setSelectedDays(DAYS); }}
              className={`px-3 py-1.5 rounded text-xs font-semibold border transition-colors ${
                daily ? 'bg-navy text-white border-navy' : 'bg-white text-slate-600 border-slate-200'
              }`}
            >
              DAILY (All 7 Days)
            </button>
            {DAYS.map(day => {
              const active = !daily && selectedDays.includes(day);
              return (
                <button
                  key={day}
                  type="button"
                  onClick={() => toggleDay(day)}
                  className={`px-3 py-1.5 rounded text-xs font-semibold border transition-colors ${
                    active ? 'bg-accent text-white border-accent' : 'bg-white text-slate-600 border-slate-200'
                  }`}
                >
                  {day.slice(0, 3)}
                </button>
              );
            })}
          </div>
        </div>

        <div className="flex items-center gap-3 pt-2 border-t border-slate-100">
          <button
            type="submit"
            disabled={submitting}
            className="btn-primary inline-flex items-center gap-2"
          >
            <PlusCircle className="w-4 h-4" />
            {submitting ? 'Creating Schedule…' : 'Create Bus Schedule'}
          </button>
          <button
            type="button"
            onClick={() => navigate('/admin/buses')}
            className="btn-secondary"
          >
            Cancel
          </button>
        </div>
      </form>
    </div>
  );
}
