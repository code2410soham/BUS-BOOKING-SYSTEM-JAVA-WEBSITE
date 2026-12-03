import React, { useState, useEffect } from 'react';
import { Link } from 'react-router-dom';
import { adminApi } from '../../services/api';
import { Unlock, KeyRound, UserPlus } from 'lucide-react';

interface AdminUserRow {
  username: string;
  fullName: string;
  phone: string;
  email: string;
  role: string;
  failedAttempts: number;
  locked: boolean;
  createdAt: string;
  lastLogin: string;
}

export function AdminUsersPage() {
  const [users, setUsers] = useState<AdminUserRow[]>([]);
  const [loading, setLoading] = useState(true);
  const [showCreate, setShowCreate] = useState(false);
  const [msg, setMsg] = useState('');
  const [form, setForm] = useState({
    username: '', password: '', fullName: '', phone: '', email: '', role: 'OPERATOR',
  });

  const loadUsers = () => {
    setLoading(true);
    adminApi.users().then(r => setUsers(r.data)).finally(() => setLoading(false));
  };

  useEffect(() => { loadUsers(); }, []);

  const handleUnlock = async (username: string) => {
    await adminApi.unlockUser(username);
    setMsg(`User ${username} unlocked.`);
    loadUsers();
  };

  const handleResetPassword = async (username: string) => {
    const newPass = window.prompt(`Enter new password for ${username} (min 8 chars, upper, lower, digit, special):`);
    if (!newPass) return;
    await adminApi.resetPassword(username, newPass);
    setMsg(`Password reset for ${username}.`);
  };

  const handleCreate = async (e: React.FormEvent) => {
    e.preventDefault();
    try {
      await adminApi.createUser(form);
      setMsg(`User ${form.username} created.`);
      setShowCreate(false);
      setForm({ username: '', password: '', fullName: '', phone: '', email: '', role: 'OPERATOR' });
      loadUsers();
    } catch (err: any) {
      setMsg(err.response?.data?.error || 'Failed to create user.');
    }
  };

  return (
    <div className="max-w-7xl mx-auto px-4 py-10">
      <div className="flex items-center justify-between mb-6">
        <div>
          <Link to="/admin" className="text-xs text-slate-400 hover:text-accent">← Admin Console</Link>
          <h1 className="page-title mt-1">User & Permission Management</h1>
        </div>
        <button onClick={() => setShowCreate(!showCreate)} className="btn-primary inline-flex items-center gap-2">
          <UserPlus className="w-4 h-4" /> Create User
        </button>
      </div>

      {msg && <div className="mb-4 p-3 bg-blue-50 border border-blue-100 rounded text-blue-800 text-sm">{msg}</div>}

      {showCreate && (
        <form onSubmit={handleCreate} className="card p-6 mb-6 grid grid-cols-1 sm:grid-cols-3 gap-4">
          <div><label className="label">Username</label><input className="input-field" required value={form.username} onChange={e => setForm({ ...form, username: e.target.value })} /></div>
          <div><label className="label">Full Name</label><input className="input-field" required value={form.fullName} onChange={e => setForm({ ...form, fullName: e.target.value })} /></div>
          <div><label className="label">Phone</label><input className="input-field" required value={form.phone} onChange={e => setForm({ ...form, phone: e.target.value })} /></div>
          <div><label className="label">Email</label><input className="input-field" value={form.email} onChange={e => setForm({ ...form, email: e.target.value })} /></div>
          <div><label className="label">Password</label><input type="password" className="input-field" required value={form.password} onChange={e => setForm({ ...form, password: e.target.value })} /></div>
          <div>
            <label className="label">Role</label>
            <select className="input-field" value={form.role} onChange={e => setForm({ ...form, role: e.target.value })}>
              <option value="CUSTOMER">CUSTOMER</option>
              <option value="OPERATOR">OPERATOR</option>
              <option value="ADMIN">ADMIN</option>
            </select>
          </div>
          <div className="sm:col-span-3 flex gap-3">
            <button type="submit" className="btn-primary">Save User</button>
            <button type="button" className="btn-secondary" onClick={() => setShowCreate(false)}>Cancel</button>
          </div>
        </form>
      )}

      <div className="card overflow-x-auto">
        <table className="w-full text-sm text-left">
          <thead className="bg-slate-50 border-b border-slate-100 text-xs uppercase text-slate-500">
            <tr>
              <th className="px-4 py-3">Username</th>
              <th className="px-4 py-3">Full Name</th>
              <th className="px-4 py-3">Phone / Email</th>
              <th className="px-4 py-3">Role</th>
              <th className="px-4 py-3">Status</th>
              <th className="px-4 py-3">Last Login</th>
              <th className="px-4 py-3">Actions</th>
            </tr>
          </thead>
          <tbody className="divide-y divide-slate-100">
            {loading ? (
              <tr><td colSpan={7} className="px-4 py-8 text-center text-slate-400">Loading users…</td></tr>
            ) : users.map(u => (
              <tr key={u.username}>
                <td className="px-4 py-3 font-semibold">{u.username}</td>
                <td className="px-4 py-3">{u.fullName}</td>
                <td className="px-4 py-3 text-xs">
                  <div>{u.phone}</div>
                  <div className="text-slate-400">{u.email}</div>
                </td>
                <td className="px-4 py-3"><span className="badge badge-info">{u.role}</span></td>
                <td className="px-4 py-3">
                  {u.locked ? <span className="badge badge-danger">LOCKED</span> : <span className="badge badge-success">ACTIVE</span>}
                </td>
                <td className="px-4 py-3 text-xs text-slate-500">{u.lastLogin || 'Never'}</td>
                <td className="px-4 py-3 flex gap-2">
                  {u.locked && (
                    <button onClick={() => handleUnlock(u.username)} title="Unlock" className="p-1.5 border border-slate-200 rounded hover:bg-slate-50">
                      <Unlock className="w-3.5 h-3.5 text-emerald-600" />
                    </button>
                  )}
                  <button onClick={() => handleResetPassword(u.username)} title="Reset Password" className="p-1.5 border border-slate-200 rounded hover:bg-slate-50">
                    <KeyRound className="w-3.5 h-3.5 text-slate-600" />
                  </button>
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </div>
  );
}
