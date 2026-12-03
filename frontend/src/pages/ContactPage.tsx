import React, { useState } from 'react';
import { Mail, Phone, MapPin, Clock, CheckCircle2 } from 'lucide-react';
import { routeRequestApi } from '../services/api';
import { useAuthStore } from '../stores/authStore';

export function ContactPage() {
  const { isAuthenticated } = useAuthStore();
  const [form, setForm] = useState({ source: '', destination: '', preferredTime: '', notes: '' });
  const [submitted, setSubmitted] = useState('');
  const [error, setError] = useState('');
  const [loading, setLoading] = useState(false);

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!form.source.trim() || !form.destination.trim()) {
      setError('Departure and destination cities are required.');
      return;
    }
    setLoading(true);
    setError('');
    try {
      const res = await routeRequestApi.submit(form);
      setSubmitted(res.data.requestId);
      setForm({ source: '', destination: '', preferredTime: '', notes: '' });
    } catch {
      setError('Please sign in to submit a route or support request.');
    } finally {
      setLoading(false);
    }
  };

  return (
    <div className="max-w-5xl mx-auto px-4 py-12">
      <h1 className="page-title mb-2">Contact & Support</h1>
      <p className="text-slate-500 text-sm mb-8">
        Reach our operations desk for booking assistance, cancellations, or new route requests.
      </p>

      <div className="grid grid-cols-1 md:grid-cols-3 gap-6">
        <div className="space-y-4">
          <div className="card p-5">
            <div className="flex items-center gap-3 mb-2">
              <Phone className="w-4 h-4 text-accent" />
              <h3 className="font-semibold text-sm text-charcoal">Operations Desk</h3>
            </div>
            <p className="text-sm text-slate-600">+91 98765 43210</p>
          </div>
          <div className="card p-5">
            <div className="flex items-center gap-3 mb-2">
              <Mail className="w-4 h-4 text-accent" />
              <h3 className="font-semibold text-sm text-charcoal">Support Email</h3>
            </div>
            <p className="text-sm text-slate-600">ops@aeroline.com</p>
          </div>
          <div className="card p-5">
            <div className="flex items-center gap-3 mb-2">
              <Clock className="w-4 h-4 text-accent" />
              <h3 className="font-semibold text-sm text-charcoal">Counter Hours</h3>
            </div>
            <p className="text-sm text-slate-600">06:00 AM – 11:00 PM IST (Daily)</p>
          </div>
          <div className="card p-5">
            <div className="flex items-center gap-3 mb-2">
              <MapPin className="w-4 h-4 text-accent" />
              <h3 className="font-semibold text-sm text-charcoal">Head Office</h3>
            </div>
            <p className="text-sm text-slate-600">Pune Central Bus Terminal, Maharashtra</p>
          </div>
        </div>

        <div className="md:col-span-2 card p-6">
          <h2 className="section-title mb-1">Request a New Route or Schedule</h2>
          <p className="text-xs text-slate-500 mb-5">
            {isAuthenticated
              ? 'Submit a route request directly to our administrators.'
              : 'Sign in with your passenger account to submit a route request.'}
          </p>

          {submitted && (
            <div className="mb-4 p-3 bg-emerald-50 border border-emerald-100 rounded text-emerald-700 text-sm flex items-center gap-2">
              <CheckCircle2 className="w-4 h-4" />
              Request submitted! Reference ID: <strong>{submitted}</strong>
            </div>
          )}
          {error && (
            <div className="mb-4 p-3 bg-red-50 border border-red-100 rounded text-red-700 text-sm">{error}</div>
          )}

          <form onSubmit={handleSubmit} className="space-y-4">
            <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
              <div>
                <label className="label">Source City *</label>
                <input className="input-field" value={form.source} onChange={e => setForm({ ...form, source: e.target.value })} placeholder="e.g. Pune" />
              </div>
              <div>
                <label className="label">Destination City *</label>
                <input className="input-field" value={form.destination} onChange={e => setForm({ ...form, destination: e.target.value })} placeholder="e.g. Nagpur" />
              </div>
            </div>
            <div>
              <label className="label">Preferred Departure Time</label>
              <input className="input-field" value={form.preferredTime} onChange={e => setForm({ ...form, preferredTime: e.target.value })} placeholder="e.g. 09:00 PM" />
            </div>
            <div>
              <label className="label">Notes / Reason</label>
              <textarea className="input-field" rows={3} value={form.notes} onChange={e => setForm({ ...form, notes: e.target.value })} placeholder="Additional details for the operations team" />
            </div>
            <button type="submit" className="btn-primary" disabled={loading || !isAuthenticated}>
              {loading ? 'Submitting…' : 'Submit Request'}
            </button>
          </form>
        </div>
      </div>
    </div>
  );
}
