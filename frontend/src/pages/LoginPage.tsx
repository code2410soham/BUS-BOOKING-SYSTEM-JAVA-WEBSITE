import React, { useState, useEffect } from 'react';
import { useNavigate, Link } from 'react-router-dom';
import { useAuthStore } from '../stores/authStore';
import { authApi } from '../services/api';
import { Lock, User, Eye, EyeOff, Shield, Briefcase, Ticket, Clock, ArrowRight } from 'lucide-react';

type PortalRole = 'CUSTOMER' | 'OPERATOR' | 'ADMIN';

const ROLE_META: Record<PortalRole, { tabLabel: string; label: string; subtitle: string; icon: React.ReactNode }> = {
  CUSTOMER: {
    tabLabel: 'Customer',
    label: 'Customer',
    subtitle: 'Book tickets, manage journeys & view loyalty points',
    icon: <User className="w-4 h-4" />,
  },
  OPERATOR: {
    tabLabel: 'Operator',
    label: 'Booking Operator',
    subtitle: 'Counter operations, ticketing & PNR verification',
    icon: <Briefcase className="w-4 h-4" />,
  },
  ADMIN: {
    tabLabel: 'Admin',
    label: 'Administrator',
    subtitle: 'Fleet, routes, security & system configuration',
    icon: <Shield className="w-4 h-4" />,
  },
};

export function LoginPage() {
  const navigate = useNavigate();
  const { setAuth, isAuthenticated, user } = useAuthStore();
  const [roleTab, setRoleTab] = useState<PortalRole>('CUSTOMER');
  const [form, setForm] = useState({ username: '', password: '' });
  const [error, setError] = useState('');
  const [mismatchRole, setMismatchRole] = useState<PortalRole | null>(null);
  const [loading, setLoading] = useState(false);
  const [showPw, setShowPw] = useState(false);
  const [opWindow, setOpWindow] = useState<{
    operatorWindowActive: boolean;
    operatorStartHour: number;
    operatorStartMinute: number;
    operatorEndHour: number;
    operatorEndMinute: number;
    emergencyOverride24x7: boolean;
  } | null>(null);

  useEffect(() => {
    if (isAuthenticated && user) {
      if (user.role === 'ADMIN') navigate('/admin');
      else if (user.role === 'OPERATOR') navigate('/operator');
      else navigate('/dashboard');
    }
  }, [isAuthenticated, user, navigate]);

  useEffect(() => {
    if (roleTab === 'OPERATOR') {
      authApi.operatorWindow().then(r => setOpWindow(r.data)).catch(() => {});
    }
  }, [roleTab]);

  const performLogin = async (targetRole: PortalRole) => {
    const cleanUser = form.username.trim();
    if (!cleanUser || !form.password) {
      setError('Please enter username (or email) and password.');
      return;
    }
    setLoading(true);
    setError('');
    setMismatchRole(null);
    try {
      const res = await authApi.login(cleanUser, form.password, targetRole);
      const { accessToken, refreshToken, user: authUser } = res.data;
      setAuth(authUser, accessToken, refreshToken);

      if (authUser.role === 'ADMIN') navigate('/admin');
      else if (authUser.role === 'OPERATOR') navigate('/operator');
      else navigate('/dashboard');
    } catch (err: any) {
      const data = err.response?.data;
      setError(data?.error || 'Login failed. Please check your credentials.');
      if (data?.actualRole && ['CUSTOMER', 'OPERATOR', 'ADMIN'].includes(data.actualRole)) {
        setMismatchRole(data.actualRole as PortalRole);
      }
    } finally {
      setLoading(false);
    }
  };

  const handleSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    performLogin(roleTab);
  };

  const pad = (n: number) => String(n).padStart(2, '0');

  return (
    <div className="min-h-[75vh] flex items-center justify-center px-4 py-12 bg-offwhite">
      <div className="w-full max-w-md">
        <div className="card p-8">
          <div className="text-center mb-6">
            <div className="inline-flex p-3 bg-navy rounded-lg mb-3">
              <Lock className="w-6 h-6 text-white" />
            </div>
            <h1 className="text-2xl font-bold text-charcoal">Portal Sign In</h1>
            <p className="text-slate-500 text-sm mt-1">{ROLE_META[roleTab].subtitle}</p>
          </div>

          {/* Role Tabs */}
          <div className="grid grid-cols-3 gap-1.5 bg-slate-100 p-1 rounded-lg mb-5" role="tablist" aria-label="Login role selection">
            {(['CUSTOMER', 'OPERATOR', 'ADMIN'] as PortalRole[]).map((r) => (
              <button
                key={r}
                type="button"
                role="tab"
                aria-selected={roleTab === r}
                onClick={() => { setRoleTab(r); setError(''); setMismatchRole(null); }}
                className={`flex items-center justify-center gap-1.5 py-2 px-2 rounded text-xs font-semibold transition-colors ${
                  roleTab === r
                    ? 'bg-navy text-white shadow-sm'
                    : 'text-slate-600 hover:text-charcoal'
                }`}
              >
                {ROLE_META[r].icon}
                <span>{ROLE_META[r].tabLabel}</span>
              </button>
            ))}
          </div>

          {/* Live Operator Shift Status */}
          {roleTab === 'OPERATOR' && opWindow && (
            <div className={`mb-4 p-2.5 rounded text-xs flex items-center gap-2 border ${
              opWindow.operatorWindowActive
                ? 'bg-emerald-50 border-emerald-200 text-emerald-800'
                : 'bg-amber-50 border-amber-200 text-amber-800'
            }`}>
              <Clock className="w-4 h-4 shrink-0" />
              <span>
                {opWindow.emergencyOverride24x7
                  ? '24×7 Emergency Override Active — Operator counter open.'
                  : opWindow.operatorWindowActive
                    ? `Shift Window Open (${pad(opWindow.operatorStartHour)}:${pad(opWindow.operatorStartMinute)}–${pad(opWindow.operatorEndHour)}:${pad(opWindow.operatorEndMinute)})`
                    : `Shift Window Restricted (${pad(opWindow.operatorStartHour)}:${pad(opWindow.operatorStartMinute)}–${pad(opWindow.operatorEndHour)}:${pad(opWindow.operatorEndMinute)})`}
              </span>
            </div>
          )}

          {error && (
            <div className="mb-5 p-3 bg-red-50 border border-red-100 rounded text-red-700 text-sm space-y-2">
              <div>{error}</div>
              {mismatchRole && (
                <button
                  type="button"
                  onClick={() => { setRoleTab(mismatchRole); performLogin(mismatchRole); }}
                  className="inline-flex items-center gap-1 text-xs font-semibold text-navy underline hover:text-accent"
                >
                  Switch to {ROLE_META[mismatchRole].label} &amp; Sign In <ArrowRight className="w-3 h-3" />
                </button>
              )}
            </div>
          )}

          <form onSubmit={handleSubmit} className="space-y-5">
            <div>
              <label className="label" htmlFor="login-username">
                {ROLE_META[roleTab].label} Username or Email
              </label>
              <div className="relative">
                <User className="absolute left-3 top-1/2 -translate-y-1/2 w-4 h-4 text-slate-400" />
                <input
                  id="login-username"
                  type="text"
                  className="input-field pl-9"
                  placeholder="Enter username or email"
                  value={form.username}
                  onChange={e => setForm({ ...form, username: e.target.value })}
                  autoComplete="username"
                  autoFocus
                />
              </div>
            </div>

            <div>
              <div className="flex items-center justify-between mb-1">
                <label className="label mb-0" htmlFor="login-password">Password</label>
                <Link to="/forgot-password" className="text-xs text-accent hover:underline">
                  Forgot password?
                </Link>
              </div>
              <div className="relative">
                <input
                  id="login-password"
                  type={showPw ? 'text' : 'password'}
                  className="input-field pr-10"
                  placeholder="Enter your password"
                  value={form.password}
                  onChange={e => setForm({ ...form, password: e.target.value })}
                  autoComplete="current-password"
                />
                <button
                  type="button"
                  tabIndex={-1}
                  onClick={() => setShowPw(v => !v)}
                  className="absolute right-3 top-1/2 -translate-y-1/2 text-slate-400 hover:text-charcoal"
                  aria-label={showPw ? 'Hide password' : 'Show password'}
                >
                  {showPw ? <EyeOff className="w-4 h-4" /> : <Eye className="w-4 h-4" />}
                </button>
              </div>
            </div>

            <button type="submit" className="btn-primary w-full" disabled={loading}>
              {loading ? 'Signing in…' : `Sign In as ${ROLE_META[roleTab].label}`}
            </button>
          </form>

          <div className="mt-6 pt-5 border-t border-slate-100 flex flex-col sm:flex-row items-center justify-between gap-2 text-xs text-slate-500">
            <Link to="/register" className="text-accent hover:underline font-medium">
              Register Passenger Account
            </Link>
            <Link to="/pnr" className="inline-flex items-center gap-1 text-slate-600 hover:text-navy font-medium">
              <Ticket className="w-3.5 h-3.5" /> Quick Verify by PNR
            </Link>
          </div>
        </div>
      </div>
    </div>
  );
}
