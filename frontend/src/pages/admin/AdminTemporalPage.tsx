import React, { useState, useEffect } from 'react';
import { adminApi } from '../../services/api';
import { AuditLog, TemporalPolicy } from '../../types';
import { Clock, ShieldAlert, Save, Search, RefreshCw, CheckCircle2, AlertCircle } from 'lucide-react';

const ALL_DAYS = ['MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY', 'SATURDAY', 'SUNDAY'];

export function AdminTemporalPage() {
  const [policy, setPolicy] = useState<TemporalPolicy | null>(null);
  const [logs, setLogs] = useState<AuditLog[]>([]);
  const [saving, setSaving] = useState(false);
  const [msg, setMsg] = useState('');
  const [error, setError] = useState('');

  const [logQuery, setLogQuery] = useState('');
  const [logPage, setLogPage] = useState(1);
  const logPageSize = 15;

  const load = async () => {
    try {
      const [pRes, lRes] = await Promise.all([adminApi.getTemporal(), adminApi.auditLogs(200)]);
      setPolicy(pRes.data);
      setLogs(lRes.data);
    } catch {
      setError('Failed to load TRBAC policy or audit logs.');
    }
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
    setError('');
    try {
      const res = await adminApi.updateTemporal(policy);
      setPolicy(res.data);
      setMsg('Temporal & shift policy updated on backend. Operator login & booking windows updated immediately.');
      const lRes = await adminApi.auditLogs(200);
      setLogs(lRes.data);
    } catch {
      setError('Failed to update TRBAC policy.');
    } finally {
      setSaving(false);
    }
  };

  const filteredLogs = logs.filter(l => {
    const q = logQuery.trim().toLowerCase();
    return !q ||
      l.username.toLowerCase().includes(q) ||
      l.role.toLowerCase().includes(q) ||
      l.action.toLowerCase().includes(q) ||
      (l.details && l.details.toLowerCase().includes(q));
  });
  const totalLogPages = Math.max(1, Math.ceil(filteredLogs.length / logPageSize));
  const pagedLogs = filteredLogs.slice((logPage - 1) * logPageSize, logPage * logPageSize);

  return (
    <div className="space-y-8">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h2 className="page-title">Manage Temporal Access &amp; Shift Policy (TRBAC)</h2>
          <p className="text-sm text-slate-500 mt-1">
            Configure time-based Operator shift access, booking/cancellation cutoffs, and review security audit logs.
          </p>
        </div>
        <button onClick={load} className="btn-secondary text-xs inline-flex items-center gap-1.5">
          <RefreshCw className="w-3.5 h-3.5" /> Refresh
        </button>
      </div>

      {msg && (
        <div className="p-3 bg-emerald-50 border border-emerald-200 text-emerald-700 rounded-lg text-sm flex items-center gap-2">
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
              <label className="label">Operator Shift Start Min</label>
              <input type="number" min={0} max={59} className="input-field"
                value={policy.operatorStartMinute}
                onChange={e => setPolicy({ ...policy, operatorStartMinute: Number(e.target.value) })} />
            </div>
            <div>
              <label className="label">Operator Shift End Hour</label>
              <input type="number" min={0} max={23} className="input-field"
                value={policy.operatorEndHour}
                onChange={e => setPolicy({ ...policy, operatorEndHour: Number(e.target.value) })} />
            </div>
            <div>
              <label className="label">Operator Shift End Min</label>
              <input type="number" min={0} max={59} className="input-field"
                value={policy.operatorEndMinute}
                onChange={e => setPolicy({ ...policy, operatorEndMinute: Number(e.target.value) })} />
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
            <div className="sm:col-span-2 lg:col-span-4 flex items-center pt-1">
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
      <div className="card p-6 space-y-4">
        <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3">
          <h3 className="section-title">Security &amp; Activity Audit Logs ({filteredLogs.length})</h3>
          <div className="relative w-full sm:w-72">
            <Search className="w-4 h-4 text-slate-400 absolute left-3 top-1/2 -translate-y-1/2" />
            <input
              className="input-field pl-9 py-2 text-xs"
              placeholder="Filter logs by user, action, details…"
              value={logQuery}
              onChange={e => { setLogQuery(e.target.value); setLogPage(1); }}
            />
          </div>
        </div>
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
              {pagedLogs.length === 0 ? (
                <tr><td colSpan={5} className="px-4 py-6 text-center text-slate-400">No audit events match your filter.</td></tr>
              ) : pagedLogs.map((l, idx) => (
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
        <div className="pt-2 border-t border-slate-100 flex items-center justify-between text-xs text-slate-500">
          <span>Page {logPage} of {totalLogPages}</span>
          <div className="flex gap-2">
            <button disabled={logPage <= 1} onClick={() => setLogPage(p => p - 1)} className="btn-secondary px-3 py-1 text-xs">Prev</button>
            <button disabled={logPage >= totalLogPages} onClick={() => setLogPage(p => p + 1)} className="btn-secondary px-3 py-1 text-xs">Next</button>
          </div>
        </div>
      </div>
    </div>
  );
}
