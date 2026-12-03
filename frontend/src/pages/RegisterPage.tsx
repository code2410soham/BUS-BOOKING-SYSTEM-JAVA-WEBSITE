import React, { useState } from 'react';
import { useNavigate, Link } from 'react-router-dom';
import { useAuthStore } from '../stores/authStore';
import { authApi } from '../services/api';
import { UserPlus, Eye, EyeOff } from 'lucide-react';

export function RegisterPage() {
  const navigate = useNavigate();
  const { setAuth } = useAuthStore();
  const [form, setForm] = useState({
    username: '', password: '', confirmPassword: '',
    fullName: '', phone: '', email: '',
  });
  const [error, setError] = useState('');
  const [loading, setLoading] = useState(false);
  const [showPw, setShowPw] = useState(false);
  const [showConfirm, setShowConfirm] = useState(false);

  // Password strength
  const strength = (() => {
    let s = 0;
    if (form.password.length >= 8) s++;
    if (/[A-Z]/.test(form.password)) s++;
    if (/[a-z]/.test(form.password)) s++;
    if (/\d/.test(form.password)) s++;
    if (/[^a-zA-Z0-9]/.test(form.password)) s++;
    return s;
  })();
  const strengthLabel = ['', 'Very Weak', 'Weak', 'Fair', 'Strong', 'Very Strong'][strength];
  const strengthColor = ['', 'bg-red-500', 'bg-orange-400', 'bg-yellow-400', 'bg-green-400', 'bg-green-600'][strength];

  const validate = (): string | null => {
    if (!form.username.trim()) return 'Username is required.';
    if (form.username.length < 3) return 'Username must be at least 3 characters.';
    if (!form.fullName.trim()) return 'Full name is required.';
    if (!form.phone.trim()) return 'Phone number is required.';
    if (!/^\+?[0-9]{10,15}$/.test(form.phone)) return 'Enter a valid phone number (10–15 digits).';
    if (form.password.length < 8) return 'Password must be at least 8 characters.';
    if (!/[A-Z]/.test(form.password)) return 'Password must contain an uppercase letter.';
    if (!/[a-z]/.test(form.password)) return 'Password must contain a lowercase letter.';
    if (!/[0-9]/.test(form.password)) return 'Password must contain a digit.';
    if (!/[^A-Za-z0-9]/.test(form.password)) return 'Password must contain a special character.';
    if (form.password !== form.confirmPassword) return 'Passwords do not match.';
    return null;
  };

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    const validationError = validate();
    if (validationError) { setError(validationError); return; }
    setLoading(true);
    setError('');
    try {
      const res = await authApi.register({
        username: form.username, password: form.password,
        fullName: form.fullName, phone: form.phone, email: form.email,
      });
      const { accessToken, refreshToken, user } = res.data;
      setAuth(user, accessToken, refreshToken);
      navigate('/dashboard');
    } catch (err: any) {
      setError(err.response?.data?.error || 'Registration failed. Please try again.');
    } finally {
      setLoading(false);
    }
  };

  const f = (field: keyof typeof form, value: string) => setForm({ ...form, [field]: value });

  return (
    <div className="min-h-[70vh] flex items-center justify-center px-4 py-16 bg-offwhite">
      <div className="w-full max-w-md">
        <div className="card p-8">
          <div className="text-center mb-8">
            <div className="inline-flex p-3 bg-navy rounded-lg mb-4">
              <UserPlus className="w-6 h-6 text-white" />
            </div>
            <h1 className="text-2xl font-bold text-charcoal">Create Account</h1>
            <p className="text-slate-500 text-sm mt-1">Register as a passenger</p>
          </div>

          {error && (
            <div className="mb-5 p-3 bg-red-50 border border-red-100 rounded text-red-700 text-sm">{error}</div>
          )}

          <form onSubmit={handleSubmit} className="space-y-4">
            <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
              <div>
                <label className="label" htmlFor="reg-username">Username *</label>
                <input id="reg-username" className="input-field" value={form.username}
                  onChange={e => f('username', e.target.value)} placeholder="e.g. soham123"
                  autoComplete="username" />
              </div>
              <div>
                <label className="label" htmlFor="reg-fullname">Full Name *</label>
                <input id="reg-fullname" className="input-field" value={form.fullName}
                  onChange={e => f('fullName', e.target.value)} placeholder="As per ID"
                  autoComplete="name" />
              </div>
            </div>

            <div>
              <label className="label" htmlFor="reg-phone">Phone Number *</label>
              <input id="reg-phone" className="input-field" value={form.phone}
                onChange={e => f('phone', e.target.value)} placeholder="+91XXXXXXXXXX"
                type="tel" autoComplete="tel" />
            </div>

            <div>
              <label className="label" htmlFor="reg-email">Email <span className="text-slate-400 font-normal">(for ticket confirmation)</span></label>
              <input id="reg-email" className="input-field" value={form.email}
                onChange={e => f('email', e.target.value)} placeholder="you@example.com"
                type="email" autoComplete="email" />
              <p className="text-xs text-slate-400 mt-1">Required to receive booking confirmation emails and use Forgot Password.</p>
            </div>

            <div>
              <label className="label" htmlFor="reg-password">Password *</label>
              <div className="relative">
                <input id="reg-password"
                  type={showPw ? 'text' : 'password'}
                  className="input-field pr-10"
                  value={form.password}
                  onChange={e => f('password', e.target.value)}
                  placeholder="Min 8 chars, upper, lower, digit, special"
                  autoComplete="new-password" />
                <button type="button" tabIndex={-1} onClick={() => setShowPw(v => !v)}
                  className="absolute right-3 top-1/2 -translate-y-1/2 text-slate-400 hover:text-charcoal"
                  aria-label={showPw ? 'Hide password' : 'Show password'}>
                  {showPw ? <EyeOff className="w-4 h-4" /> : <Eye className="w-4 h-4" />}
                </button>
              </div>
              {form.password && (
                <div className="mt-2">
                  <div className="flex gap-1 mb-1">
                    {[1,2,3,4,5].map(n => (
                      <div key={n} className={`flex-1 h-1 rounded-full transition-colors ${
                        strength >= n ? strengthColor : 'bg-slate-200'
                      }`} />
                    ))}
                  </div>
                  <p className="text-xs text-slate-500">{strengthLabel}</p>
                </div>
              )}
            </div>

            <div>
              <label className="label" htmlFor="reg-confirm">Confirm Password *</label>
              <div className="relative">
                <input id="reg-confirm"
                  type={showConfirm ? 'text' : 'password'}
                  className="input-field pr-10"
                  value={form.confirmPassword}
                  onChange={e => f('confirmPassword', e.target.value)}
                  placeholder="Repeat password"
                  autoComplete="new-password" />
                <button type="button" tabIndex={-1} onClick={() => setShowConfirm(v => !v)}
                  className="absolute right-3 top-1/2 -translate-y-1/2 text-slate-400 hover:text-charcoal"
                  aria-label={showConfirm ? 'Hide password' : 'Show password'}>
                  {showConfirm ? <EyeOff className="w-4 h-4" /> : <Eye className="w-4 h-4" />}
                </button>
              </div>
              {form.confirmPassword && form.password !== form.confirmPassword && (
                <p className="text-xs text-red-500 mt-1">Passwords do not match.</p>
              )}
            </div>

            <button type="submit" className="btn-primary w-full mt-2" disabled={loading}>
              {loading ? (
                <span className="inline-flex items-center gap-2">
                  <svg className="animate-spin w-4 h-4" viewBox="0 0 24 24" fill="none">
                    <circle className="opacity-25" cx="12" cy="12" r="10" stroke="currentColor" strokeWidth="4"/>
                    <path className="opacity-75" fill="currentColor" d="M4 12a8 8 0 018-8v8z"/>
                  </svg>
                  Creating account…
                </span>
              ) : 'Create Account'}
            </button>
          </form>

          <p className="text-center text-sm text-slate-500 mt-6">
            Already have an account?{' '}
            <Link to="/login" className="text-accent hover:underline font-medium">Sign In</Link>
          </p>
        </div>
      </div>
    </div>
  );
}
