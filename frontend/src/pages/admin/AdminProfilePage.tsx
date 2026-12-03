import React, { useEffect, useState } from 'react';
import { adminApi } from '../../services/api';
import { EmailDeliveryLog } from '../../types';
import { ProfileManagementSection } from '../../components/ProfileManagementSection';
import { Mail, RefreshCw, Send, CheckCircle2, AlertCircle } from 'lucide-react';

export function AdminProfilePage() {
  const [smtpStatus, setSmtpStatus] = useState<any>(null);
  const [deliveries, setDeliveries] = useState<EmailDeliveryLog[]>([]);
  const [testEmail, setTestEmail] = useState('');
  const [sendingTest, setSendingTest] = useState(false);
  const [testMsg, setTestMsg] = useState('');
  const [testErr, setTestErr] = useState('');

  const loadEmailInfo = () => {
    Promise.all([
      adminApi.emailStatus().catch(() => ({ data: null })),
      adminApi.emailDeliveries().catch(() => ({ data: [] })),
    ]).then(([sRes, dRes]) => {
      setSmtpStatus(sRes.data);
      setDeliveries(dRes.data || []);
    });
  };

  useEffect(() => { loadEmailInfo(); }, []);

  const handleSendTest = async (e: React.FormEvent) => {
    e.preventDefault();
    setSendingTest(true);
    setTestMsg('');
    setTestErr('');
    try {
      const res = await adminApi.sendTestEmail(testEmail.trim() || undefined);
      setTestMsg(res.data?.message || 'Test email sent.');
      loadEmailInfo();
    } catch (err: any) {
      setTestErr(err.response?.data?.error || 'SMTP test failed.');
      loadEmailInfo();
    } finally {
      setSendingTest(false);
    }
  };

  return (
    <div className="space-y-8">
      <div>
        <h2 className="page-title">Administrator Profile &amp; SMTP Audit</h2>
        <p className="text-sm text-slate-500 mt-1">
          Manage your Administrator profile, verify email, and monitor centralized SMTP email deliveries.
        </p>
      </div>

      <ProfileManagementSection
        roleDetails={[
          { label: 'System Permissions (Read-Only)', value: 'Full Fleet, Users, Reports, Refunds, TRBAC, Purge & SMTP Audit' },
        ]}
      />

      {/* Centralized SMTP Status & Delivery Log */}
      <div className="card p-6 space-y-5">
        <div className="flex flex-wrap items-center justify-between gap-3 border-b border-slate-100 pb-3">
          <div className="flex items-center gap-2 font-semibold text-charcoal">
            <Mail className="w-4 h-4 text-accent" />
            <span>Centralized SMTP Configuration &amp; Delivery Log</span>
          </div>
          <div className="flex items-center gap-2">
            {smtpStatus && (
              <span className={`badge ${smtpStatus.configured ? 'badge-success' : 'badge-warning'}`}>
                {smtpStatus.configured ? `SMTP ACTIVE (${smtpStatus.senderAddress})` : 'SMTP NOT CONFIGURED'}
              </span>
            )}
            <button onClick={loadEmailInfo} className="btn-secondary text-xs px-3 py-1.5 inline-flex items-center gap-1">
              <RefreshCw className="w-3.5 h-3.5" /> Refresh
            </button>
          </div>
        </div>

        <form onSubmit={handleSendTest} className="flex flex-col sm:flex-row gap-3 items-end">
          <div className="flex-1 max-w-md">
            <label className="label">Send Live SMTP Test Email</label>
            <input
              type="email"
              className="input-field"
              placeholder="Recipient email (defaults to your verified email)"
              value={testEmail}
              onChange={e => setTestEmail(e.target.value)}
            />
          </div>
          <button type="submit" disabled={sendingTest} className="btn-primary text-xs px-4 py-2.5 inline-flex items-center gap-1.5">
            <Send className="w-3.5 h-3.5" /> {sendingTest ? 'Sending…' : 'Test SMTP'}
          </button>
        </form>

        {testMsg && (
          <div className="p-3 bg-emerald-50 border border-emerald-200 text-emerald-800 rounded text-xs flex items-center gap-2">
            <CheckCircle2 className="w-4 h-4 shrink-0" />
            <span>{testMsg}</span>
          </div>
        )}
        {testErr && (
          <div className="p-3 bg-red-50 border border-red-200 text-red-700 rounded text-xs flex items-center gap-2">
            <AlertCircle className="w-4 h-4 shrink-0" />
            <span>{testErr}</span>
          </div>
        )}

        <div className="overflow-x-auto">
          <table className="w-full text-sm text-left">
            <thead className="bg-slate-50 border-b border-slate-100 text-xs uppercase text-slate-500">
              <tr>
                <th className="px-4 py-2">Timestamp</th>
                <th className="px-4 py-2">Ref</th>
                <th className="px-4 py-2">Event</th>
                <th className="px-4 py-2">Recipient</th>
                <th className="px-4 py-2">Status</th>
                <th className="px-4 py-2">Details</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100">
              {deliveries.length === 0 ? (
                <tr><td colSpan={6} className="px-4 py-6 text-center text-slate-400">No email deliveries recorded yet.</td></tr>
              ) : deliveries.slice(0, 25).map((d, i) => (
                <tr key={i}>
                  <td className="px-4 py-2 text-xs text-slate-500 whitespace-nowrap">{d.sentAt}</td>
                  <td className="px-4 py-2 font-mono text-xs">{d.bookingId}</td>
                  <td className="px-4 py-2 text-xs">{d.eventType}</td>
                  <td className="px-4 py-2 text-xs">{d.email || '—'}</td>
                  <td className="px-4 py-2">
                    <span className={`badge ${
                      d.status === 'SENT' ? 'badge-success' :
                      d.status === 'FAILED' ? 'badge-danger' : 'badge-warning'
                    }`}>{d.status}</span>
                  </td>
                  <td className="px-4 py-2 text-xs text-slate-500 max-w-xs truncate">{d.error || '—'}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </div>
    </div>
  );
}
