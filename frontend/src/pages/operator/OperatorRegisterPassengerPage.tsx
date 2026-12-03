import React, { useState, useEffect } from 'react';
import { operatorApi } from '../../services/api';
import { UserPlus, CheckCircle2, AlertCircle, Search } from 'lucide-react';

interface PassengerRow {
  username: string;
  fullName: string;
  phone: string;
  email: string;
}

export function OperatorRegisterPassengerPage() {
  const [passengers, setPassengers] = useState<PassengerRow[]>([]);
  const [loading, setLoading] = useState(true);
  const [query, setQuery] = useState('');
  const [form, setForm] = useState({
    username: '',
    fullName: '',
    phone: '',
    email: '',
    password: '',
  });
  const [submitting, setSubmitting] = useState(false);
  const [msg, setMsg] = useState('');
  const [err, setErr] = useState('');

  const load = () => {
    setLoading(true);
    operatorApi.passengers()
      .then(r => setPassengers(r.data))
      .catch(() => {})
      .finally(() => setLoading(false));
  };

  useEffect(() => { load(); }, []);

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setMsg('');
    setErr('');
    if (form.password.length < 8) {
      setErr('Password must be at least 8 characters.');
      return;
    }
    setSubmitting(true);
    try {
      const res = await operatorApi.registerPassenger(form);
      setMsg(`Passenger account "@${res.data.username}" (${res.data.fullName}) created and available across Customer & Admin panels.`);
      setForm({ username: '', fullName: '', phone: '', email: '', password: '' });
      load();
    } catch (e: any) {
      setErr(e.response?.data?.error || 'Failed to register passenger.');
    } finally {
      setSubmitting(false);
    }
  };

  const filtered = passengers.filter(p => {
    const q = query.trim().toLowerCase();
    return !q ||
      p.username.toLowerCase().includes(q) ||
      p.fullName.toLowerCase().includes(q) ||
      p.phone.includes(q);
  });

  return (
    <div className="space-y-6">
      <div>
        <h2 className="page-title">Register Passenger Account</h2>
        <p className="text-sm text-slate-500 mt-1">
          Create a verified Customer account at the counter. Newly registered passengers can immediately log in and book tickets.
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
        <form onSubmit={handleSubmit} className="card p-6 space-y-4">
          <div className="flex items-center gap-2 font-semibold text-charcoal border-b border-slate-100 pb-3">
            <UserPlus className="w-4 h-4 text-accent" />
            <span>New Passenger Details</span>
          </div>

          <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
            <div>
              <label className="label">Username *</label>
              <input
                className="input-field"
                required
                placeholder="e.g. rahul99"
                value={form.username}
                onChange={e => setForm({ ...form, username: e.target.value })}
              />
            </div>
            <div>
              <label className="label">Full Name *</label>
              <input
                className="input-field"
                required
                placeholder="e.g. Rahul Sharma"
                value={form.fullName}
                onChange={e => setForm({ ...form, fullName: e.target.value })}
              />
            </div>
            <div>
              <label className="label">Phone Number *</label>
              <input
                className="input-field"
                required
                placeholder="+919876543210"
                value={form.phone}
                onChange={e => setForm({ ...form, phone: e.target.value })}
              />
            </div>
            <div>
              <label className="label">Email (optional)</label>
              <input
                type="email"
                className="input-field"
                placeholder="rahul@example.com"
                value={form.email}
                onChange={e => setForm({ ...form, email: e.target.value })}
              />
            </div>
          </div>

          <div>
            <label className="label">Temporary Password (min 8 chars) *</label>
            <input
              type="password"
              className="input-field"
              required
              minLength={8}
              placeholder="Enter strong password…"
              value={form.password}
              onChange={e => setForm({ ...form, password: e.target.value })}
            />
          </div>

          <button type="submit" disabled={submitting} className="btn-primary inline-flex items-center gap-2">
            <UserPlus className="w-4 h-4" />
            {submitting ? 'Registering…' : 'Register Passenger'}
          </button>
        </form>

        {/* Registered Passengers Directory */}
        <div className="card p-6 space-y-4">
          <div className="flex items-center justify-between gap-2">
            <h3 className="section-title">Registered Passengers ({filtered.length})</h3>
            <div className="relative w-48">
              <Search className="w-3.5 h-3.5 text-slate-400 absolute left-2.5 top-1/2 -translate-y-1/2" />
              <input
                className="input-field pl-8 py-1.5 text-xs"
                placeholder="Search…"
                value={query}
                onChange={e => setQuery(e.target.value)}
              />
            </div>
          </div>
          <div className="max-h-80 overflow-y-auto divide-y divide-slate-100">
            {loading ? (
              <p className="text-sm text-slate-400 py-6 text-center">Loading passengers…</p>
            ) : filtered.length === 0 ? (
              <p className="text-sm text-slate-400 py-6 text-center">No matching passengers.</p>
            ) : filtered.map(p => (
              <div key={p.username} className="py-2.5 flex items-center justify-between text-xs">
                <div>
                  <div className="font-semibold text-navy">@{p.username} — {p.fullName}</div>
                  <div className="text-slate-400">{p.phone} {p.email ? `· ${p.email}` : ''}</div>
                </div>
                <span className="badge badge-neutral">CUSTOMER</span>
              </div>
            ))}
          </div>
        </div>
      </div>
    </div>
  );
}
