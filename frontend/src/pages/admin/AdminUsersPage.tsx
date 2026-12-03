import React, { useState, useEffect } from 'react';
import { adminApi } from '../../services/api';
import { useAuthStore } from '../../stores/authStore';
import { Unlock, Lock, KeyRound, UserPlus, Search, CheckCircle2, AlertCircle } from 'lucide-react';

interface AdminUserRow {
  username: string;
  fullName: string;
  phone: string;
  email: string;
  role: 'ADMIN' | 'OPERATOR' | 'CUSTOMER';
  failedAttempts: number;
  locked: boolean;
  createdAt: string;
  lastLogin: string;
}

export function AdminUsersPage() {
  const { user: currentUser } = useAuthStore();
  const [users, setUsers] = useState<AdminUserRow[]>([]);
  const [loading, setLoading] = useState(true);
  const [showCreate, setShowCreate] = useState(false);
  const [msg, setMsg] = useState('');
  const [error, setError] = useState('');

  const [query, setQuery] = useState('');
  const [roleFilter, setRoleFilter] = useState('ALL');
  const [page, setPage] = useState(1);
  const pageSize = 12;

  const [resetTarget, setResetTarget] = useState<string | null>(null);
  const [newPass, setNewPass] = useState('');

  const [form, setForm] = useState({
    username: '', password: '', fullName: '', phone: '', email: '', role: 'OPERATOR',
  });

  const loadUsers = () => {
    setLoading(true);
    adminApi.users()
      .then(r => setUsers(r.data))
      .catch(() => setError('Failed to load users.'))
      .finally(() => setLoading(false));
  };

  useEffect(() => { loadUsers(); }, []);

  const handleUnlock = async (username: string) => {
    setMsg(''); setError('');
    try {
      await adminApi.unlockUser(username);
      setMsg(`User ${username} unlocked.`);
      loadUsers();
    } catch (err: any) {
      setError(err.response?.data?.error || 'Failed to unlock user.');
    }
  };

  const handleLock = async (username: string) => {
    setMsg(''); setError('');
    try {
      await adminApi.lockUser(username);
      setMsg(`User ${username} locked. Access revoked immediately.`);
      loadUsers();
    } catch (err: any) {
      setError(err.response?.data?.error || 'Failed to lock user.');
    }
  };

  const handleRoleChange = async (username: string, role: string) => {
    setMsg(''); setError('');
    try {
      await adminApi.updateUserRole(username, role);
      setMsg(`Updated ${username}'s role to ${role}.`);
      loadUsers();
    } catch (err: any) {
      setError(err.response?.data?.error || 'Failed to update role.');
    }
  };

  const handleResetPassword = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!resetTarget || newPass.length < 8) {
      setError('Password must be at least 8 characters.');
      return;
    }
    setMsg(''); setError('');
    try {
      await adminApi.resetPassword(resetTarget, newPass);
      setMsg(`Password reset for ${resetTarget}.`);
      setResetTarget(null);
      setNewPass('');
    } catch (err: any) {
      setError(err.response?.data?.error || 'Password reset failed.');
    }
  };

  const handleCreate = async (e: React.FormEvent) => {
    e.preventDefault();
    setMsg(''); setError('');
    try {
      await adminApi.createUser(form);
      setMsg(`User ${form.username} (${form.role}) created.`);
      setShowCreate(false);
      setForm({ username: '', password: '', fullName: '', phone: '', email: '', role: 'OPERATOR' });
      loadUsers();
    } catch (err: any) {
      setError(err.response?.data?.error || 'Failed to create user.');
    }
  };

  const filtered = users.filter(u => {
    const matchRole = roleFilter === 'ALL' || u.role === roleFilter;
    const q = query.trim().toLowerCase();
    const matchQ = !q ||
      u.username.toLowerCase().includes(q) ||
      u.fullName.toLowerCase().includes(q) ||
      (u.email && u.email.toLowerCase().includes(q)) ||
      (u.phone && u.phone.includes(q));
    return matchRole && matchQ;
  });

  const totalPages = Math.max(1, Math.ceil(filtered.length / pageSize));
  const paged = filtered.slice((page - 1) * pageSize, page * pageSize);

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h2 className="page-title">Manage Registered Users &amp; Operators</h2>
          <p className="text-sm text-slate-500 mt-1">
            Create accounts, update roles, lock/unlock accounts, and reset passwords. Changes take effect immediately.
          </p>
        </div>
        <button onClick={() => setShowCreate(!showCreate)} className="btn-primary inline-flex items-center gap-2 text-xs">
          <UserPlus className="w-4 h-4" /> Create User / Operator
        </button>
      </div>

      {msg && (
        <div className="p-3 bg-emerald-50 border border-emerald-200 rounded-lg text-emerald-800 text-sm flex items-center gap-2">
          <CheckCircle2 className="w-4 h-4 shrink-0" />
          <span>{msg}</span>
        </div>
      )}
      {error && (
        <div className="p-3 bg-red-50 border border-red-200 rounded-lg text-red-700 text-sm flex items-center gap-2">
          <AlertCircle className="w-4 h-4 shrink-0" />
          <span>{error}</span>
        </div>
      )}

      {showCreate && (
        <form onSubmit={handleCreate} className="card p-6 grid grid-cols-1 sm:grid-cols-3 gap-4">
          <div><label className="label">Username *</label><input className="input-field" required value={form.username} onChange={e => setForm({ ...form, username: e.target.value })} /></div>
          <div><label className="label">Full Name *</label><input className="input-field" required value={form.fullName} onChange={e => setForm({ ...form, fullName: e.target.value })} /></div>
          <div><label className="label">Phone *</label><input className="input-field" required value={form.phone} onChange={e => setForm({ ...form, phone: e.target.value })} /></div>
          <div><label className="label">Email</label><input className="input-field" value={form.email} onChange={e => setForm({ ...form, email: e.target.value })} /></div>
          <div><label className="label">Password *</label><input type="password" className="input-field" required minLength={8} value={form.password} onChange={e => setForm({ ...form, password: e.target.value })} /></div>
          <div>
            <label className="label">Role *</label>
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

      {/* Search & Filter */}
      <div className="card p-4 flex flex-col sm:flex-row gap-3 justify-between">
        <div className="relative flex-1 max-w-md">
          <Search className="w-4 h-4 text-slate-400 absolute left-3 top-1/2 -translate-y-1/2" />
          <input
            className="input-field pl-9"
            placeholder="Search username, full name, phone, email…"
            value={query}
            onChange={e => { setQuery(e.target.value); setPage(1); }}
          />
        </div>
        <select
          className="input-field max-w-[180px]"
          value={roleFilter}
          onChange={e => { setRoleFilter(e.target.value); setPage(1); }}
        >
          <option value="ALL">All Roles</option>
          <option value="CUSTOMER">CUSTOMER</option>
          <option value="OPERATOR">OPERATOR</option>
          <option value="ADMIN">ADMIN</option>
        </select>
      </div>

      {/* Table */}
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
            ) : paged.length === 0 ? (
              <tr><td colSpan={7} className="px-4 py-8 text-center text-slate-400">No users match your search.</td></tr>
            ) : paged.map(u => {
              const isSelf = currentUser?.username?.toLowerCase() === u.username.toLowerCase();
              return (
                <tr key={u.username}>
                  <td className="px-4 py-3 font-semibold text-navy">{u.username}</td>
                  <td className="px-4 py-3">{u.fullName}</td>
                  <td className="px-4 py-3 text-xs">
                    <div>{u.phone}</div>
                    <div className="text-slate-400">{u.email}</div>
                  </td>
                  <td className="px-4 py-3">
                    <select
                      disabled={isSelf}
                      value={u.role}
                      onChange={e => handleRoleChange(u.username, e.target.value)}
                      className="text-xs border border-slate-200 rounded px-2 py-1 bg-white disabled:opacity-60"
                      title={isSelf ? 'Cannot change own role' : 'Change role'}
                    >
                      <option value="CUSTOMER">CUSTOMER</option>
                      <option value="OPERATOR">OPERATOR</option>
                      <option value="ADMIN">ADMIN</option>
                    </select>
                  </td>
                  <td className="px-4 py-3">
                    {u.locked ? <span className="badge badge-danger">LOCKED</span> : <span className="badge badge-success">ACTIVE</span>}
                  </td>
                  <td className="px-4 py-3 text-xs text-slate-500">{u.lastLogin || 'Never'}</td>
                  <td className="px-4 py-3">
                    <div className="flex gap-2">
                      {u.locked ? (
                        <button onClick={() => handleUnlock(u.username)} title="Unlock Account" className="p-1.5 border border-slate-200 rounded hover:bg-emerald-50">
                          <Unlock className="w-3.5 h-3.5 text-emerald-600" />
                        </button>
                      ) : (
                        <button
                          disabled={isSelf}
                          onClick={() => handleLock(u.username)}
                          title={isSelf ? 'Cannot lock own account' : 'Lock Account'}
                          className="p-1.5 border border-slate-200 rounded hover:bg-red-50 disabled:opacity-40"
                        >
                          <Lock className="w-3.5 h-3.5 text-red-600" />
                        </button>
                      )}
                      <button
                        onClick={() => { setResetTarget(u.username); setNewPass(''); }}
                        title="Reset Password"
                        className="p-1.5 border border-slate-200 rounded hover:bg-slate-100"
                      >
                        <KeyRound className="w-3.5 h-3.5 text-slate-600" />
                      </button>
                    </div>
                  </td>
                </tr>
              );
            })}
          </tbody>
        </table>
        <div className="px-4 py-3 border-t border-slate-100 flex items-center justify-between text-xs text-slate-500">
          <span>Page {page} of {totalPages} ({filtered.length} users)</span>
          <div className="flex gap-2">
            <button disabled={page <= 1} onClick={() => setPage(p => p - 1)} className="btn-secondary px-3 py-1 text-xs">Prev</button>
            <button disabled={page >= totalPages} onClick={() => setPage(p => p + 1)} className="btn-secondary px-3 py-1 text-xs">Next</button>
          </div>
        </div>
      </div>

      {/* Password Reset Modal */}
      {resetTarget && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/50 p-4">
          <form onSubmit={handleResetPassword} className="bg-white rounded-lg max-w-md w-full p-6 shadow-xl space-y-4">
            <h3 className="text-lg font-semibold text-charcoal">Reset Password for {resetTarget}</h3>
            <div>
              <label className="label">New Password (min 8 characters)</label>
              <input
                type="password"
                required
                minLength={8}
                className="input-field"
                value={newPass}
                onChange={e => setNewPass(e.target.value)}
                placeholder="Enter strong password…"
              />
            </div>
            <div className="flex justify-end gap-2 pt-2">
              <button type="button" onClick={() => setResetTarget(null)} className="btn-secondary text-sm">Cancel</button>
              <button type="submit" className="btn-primary text-sm">Reset Password</button>
            </div>
          </form>
        </div>
      )}
    </div>
  );
}
