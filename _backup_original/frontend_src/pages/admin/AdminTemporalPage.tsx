import React, { useState, useEffect } from 'react';
import { Link } from 'react-router-dom';
import { adminApi } from '../../services/api';
import { AuditLog, TemporalPolicy } from '../../types';
import { Clock, ShieldAlert, Save } from 'lucide-react';

const ALL_DAYS = ['MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY', 'SATURDAY', 'SUNDAY'];

export function AdminTemporalPage() {
  const [policy, setPolicy] = useState<TemporalPolicy | null>(null);
  const [logs, setLogs] = useState<AuditLog[]>([]);
  const [saving, setSaving] = useState(false);
  const [msg, setMsg] = useState('');

  const load = async () => {
    try {
      const [pRes, lRes] = await Promise.all([adminApi.getTemporal(), adminApi.auditLogs(150)]);
      setPolicy(pRes.data);
      setLogs(lRes.data);
    } catch {}
  };

  useEffect(() => { load(); }, []);

  const toggleDay = (day: string) => {
    if (!policy) return;
    const exists = policy.operatorAllowedDays.includes(day);
    const next = exists
      ? policy.operatorAllowedDays.filter(d => d !== day)
      : [...policy.operatorAllowedDays, day];
    if (next.length === 0) return;
    setPolicy({ ...policy, operatorAllowedDays: next });
  };

  const handleSave = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!policy) return;
    setSaving(true);
    setMsg('');
    try {
      const res = await adminApi.updateTemporal(policy);
      setPolicy(res.data);
      setMsg('Temporal & security policy updated.');
    } catch {
      setMsg('Failed to update policy.');
    } finally {
      setSaving(false);
    }
  };

  return (
    <div className="max-w-7xl mx-auto px-4 py-10 space-y-8">
      <div>
        <Link to="/admin" className="text-xs text-slate-400 hover:text-accent">← Admin Console</Link>
        <h1 className="page-title mt-1">Security, TRBAC &amp; Audit Logs</h1>
        <p className="text-sm text-slate-500">Configure time-based role access, booking/cancellation cutoffs, and review timestamped audit logs.</p>
      </div>

      {msg && <div className="p-3 bg-emerald-50 border border-emerald-200 text-emerald-700 rounded text-sm">{msg}</div>}

      {policy && (
        <form onSubmit={handleSave} className="card p-6 space-y-6">
          <div className="flex flex-wrap items-center justify-between gap-4 border-b border-slate-100 pb-4">
            <div className="flex items-center gap-2 font-semibold text-charcoal">
              <Clock className="w-5 h-5 text-accent" />
              <span>Temporal Access Control (TRBAC)</span>
            </div>
            <div className="text-xs text-slate-500">
              Server Time: <strong className="text-charcoal">{policy.serverTime}</strong> · Operator Window:{' '}
              <span className={`badge ${policy.operatorWindowActive ? 'badge-success' : 'badge-danger'}`}>
                {policy.operatorWindowActive ? 'OPEN' : 'RESTRICTED'}
              </span>
            </div>
          </div>

          <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4">
            <div>
              <label className="label">Operator Shift Start Hour</label>
              <input type="number" min={0} max={23} className="input-field"
                value={policy.operatorStartHour}
                onChange={e => setPolicy({ ...policy, operatorStartHour: Number(e.target.value) })} />
            </div>
            <div>
              <label className="label">Operator Shift End Hour</label>
              <input type="number" min={0} max={23} className="input-field"
                value={policy.operatorEndHour}
                onChange={e => setPolicy({ ...policy, operatorEndHour: Number(e.target.value) })} />
            </div>
            <div>
              <label className="label">Max Advance Booking (Days)</label>
              <input type="number" min={1} max={365} className="input-field"
                value={policy.maxAdvanceBookingDays}
                onChange={e => setPolicy({ ...policy, maxAdvanceBookingDays: Number(e.target.value) })} />
            </div>
            <div>
              <label className="label">Booking Cutoff (Minutes)</label>
              <input type="number" min={0} max={240} className="input-field"
                value={policy.bookingCutoffMinutes}
                onChange={e => setPolicy({ ...policy, bookingCutoffMinutes: Number(e.target.value) })} />
            </div>
            <div>
              <label className="label">Cancellation Cutoff (Hours)</label>
              <input type="number" min={0} max={72} className="input-field"
                value={policy.cancellationCutoffHours}
                onChange={e => setPolicy({ ...policy, cancellationCutoffHours: Number(e.target.value) })} />
            </div>
            <div>
              <label className="label">Reschedule Cutoff (Hours)</label>
              <input type="number" min={0} max={72} className="input-field"
                value={policy.rescheduleCutoffHours}
                onChange={e => setPolicy({ ...policy, rescheduleCutoffHours: Number(e.target.value) })} />
            </div>
            <div className="sm:col-span-2 flex items-end pb-2">
              <div className="inline-flex items-center gap-2 text-sm font-medium text-charcoal">
                <input
                  id="emergency-override"
                  name="emergencyOverride24x7"
                  type="checkbox"
                  checked={Boolean(policy.emergencyOverride24x7)}
                  onChange={e => setPolicy(prev => prev ? { ...prev, emergencyOverride24x7: e.target.checked } : prev)}
                  className="w-4 h-4 accent-navy cursor-pointer"
                />
                <label htmlFor="emergency-override" className="inline-flex items-center gap-1.5 cursor-pointer select-none">
                  <ShieldAlert className="w-4 h-4 text-amber-600" />
                  Emergency 24×7 Override (Bypass Operator Shift Window)
                </label>
              </div>
            </div>
          </div>

          <div>
            <label className="label mb-2">Operator Allowed Working Days</label>
            <div className="flex flex-wrap gap-2">
              {ALL_DAYS.map(day => {
                const active = policy.operatorAllowedDays.includes(day);
                return (
                  <button
                    key={day}
                    type="button"
                    onClick={() => toggleDay(day)}
                    className={`px-3 py-1.5 rounded text-xs font-semibold border transition-colors ${
                      active ? 'bg-navy text-white border-navy' : 'bg-white text-slate-500 border-slate-200'
                    }`}
                  >
                    {day.slice(0, 3)}
                  </button>
                );
              })}
            </div>
          </div>

          <button type="submit" disabled={saving} className="btn-primary inline-flex items-center gap-2">
            <Save className="w-4 h-4" /> {saving ? 'Saving…' : 'Save Policy'}
          </button>
        </form>
      )}

      {/* Audit Logs */}
      <div className="card p-6">
        <h2 className="section-title mb-4">Security &amp; Activity Audit Logs ({logs.length})</h2>
        <div className="overflow-x-auto">
          <table className="w-full text-sm text-left">
            <thead className="bg-slate-50 border-b border-slate-100 text-xs uppercase text-slate-500">
              <tr>
                <th className="px-4 py-2">Timestamp</th>
                <th className="px-4 py-2">User</th>
                <th className="px-4 py-2">Role</th>
                <th className="px-4 py-2">Action</th>
                <th className="px-4 py-2">Details</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100">
              {logs.length === 0 ? (
                <tr><td colSpan={5} className="px-4 py-6 text-center text-slate-400">No audit events recorded yet.</td></tr>
              ) : logs.map((l, idx) => (
                <tr key={idx}>
                  <td className="px-4 py-2 text-xs text-slate-500 whitespace-nowrap">{l.timestamp}</td>
                  <td className="px-4 py-2 font-medium">{l.username}</td>
                  <td className="px-4 py-2"><span className="badge badge-neutral">{l.role}</span></td>
                  <td className="px-4 py-2 font-mono text-xs">{l.action}</td>
                  <td className="px-4 py-2 text-slate-600 text-xs">{l.details}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </div>
    </div>
  );
}
