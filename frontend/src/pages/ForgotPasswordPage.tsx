import React, { useState, useEffect } from 'react';
import { Link, useNavigate, useSearchParams } from 'react-router-dom';
import { Lock, Mail, ArrowLeft, Eye, EyeOff, CheckCircle, AlertTriangle } from 'lucide-react';
import { authApi } from '../services/api';

type Step = 'email' | 'otp' | 'password' | 'done';

export function ForgotPasswordPage() {
  const navigate = useNavigate();
  const [searchParams] = useSearchParams();
  const urlToken = searchParams.get('token') || '';
  const urlEmail = searchParams.get('email') || '';

  const [step, setStep] = useState<Step>(urlToken ? 'password' : 'email');
  const [smtpConfigured, setSmtpConfigured] = useState<boolean | null>(null);

  useEffect(() => {
    authApi.smtpStatus()
      .then(res => setSmtpConfigured(Boolean(res.data?.configured)))
      .catch(() => setSmtpConfigured(false));
  }, []);

  // Step 1 – Email
  const [email, setEmail] = useState(urlEmail);

  // Step 2 – OTP
  const [otp, setOtp] = useState('');
  const [resetToken, setResetToken] = useState(urlToken);

  // Step 3 – New password
  const [newPassword, setNewPassword] = useState('');
  const [confirmPassword, setConfirmPassword] = useState('');
  const [showNew, setShowNew] = useState(false);
  const [showConfirm, setShowConfirm] = useState(false);

  const [error, setError] = useState('');
  const [loading, setLoading] = useState(false);
  const [cooldown, setCooldown] = useState(0);

  // ── Step 1 ──────────────────────────────────────────────────────────────────
  const handleSendOtp = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!email.trim()) { setError('Enter your registered email address.'); return; }
    setLoading(true); setError('');
    try {
      await authApi.forgotPassword(email.trim());
      setStep('otp');
      startCooldown(120);
    } catch (err: any) {
      const msg = err.response?.data?.error;
      if (err.response?.status === 429) {
        setError('An OTP was already sent recently. Please wait 2 minutes.');
      } else {
        setError(msg || 'Failed to send OTP. Please try again.');
      }
    } finally { setLoading(false); }
  };

  const startCooldown = (seconds: number) => {
    setCooldown(seconds);
    const id = setInterval(() => {
      setCooldown(c => { if (c <= 1) { clearInterval(id); return 0; } return c - 1; });
    }, 1000);
  };

  const handleResend = async () => {
    if (cooldown > 0) return;
    setLoading(true); setError('');
    try {
      await authApi.forgotPassword(email.trim());
      startCooldown(120);
      setOtp('');
    } catch (err: any) {
      setError(err.response?.data?.error || 'Failed to resend OTP.');
    } finally { setLoading(false); }
  };

  // ── Step 2 ──────────────────────────────────────────────────────────────────
  const handleVerifyOtp = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!otp.trim()) { setError('Enter the OTP from your email.'); return; }
    setLoading(true); setError('');
    try {
      const res = await authApi.verifyOtp(email.trim(), otp.trim());
      setResetToken(res.data.resetToken);
      setStep('password');
    } catch (err: any) {
      const status = err.response?.status;
      if (status === 410) setError('OTP has expired. Request a new one.');
      else setError(err.response?.data?.error || 'Invalid OTP.');
    } finally { setLoading(false); }
  };

  // ── Step 3 ──────────────────────────────────────────────────────────────────
  const strength = (() => {
    let s = 0;
    if (newPassword.length >= 8) s++;
    if (/[A-Z]/.test(newPassword)) s++;
    if (/[a-z]/.test(newPassword)) s++;
    if (/\d/.test(newPassword)) s++;
    if (/[^a-zA-Z0-9]/.test(newPassword)) s++;
    return s;
  })();

  const strengthLabel = ['', 'Very Weak', 'Weak', 'Fair', 'Strong', 'Very Strong'][strength];
  const strengthColor = ['', 'bg-red-500', 'bg-orange-400', 'bg-yellow-400', 'bg-green-400', 'bg-green-600'][strength];

  const handleResetPassword = async (e: React.FormEvent) => {
    e.preventDefault();
    if (strength < 3) { setError('Password is too weak.'); return; }
    if (newPassword !== confirmPassword) { setError('Passwords do not match.'); return; }
    setLoading(true); setError('');
    try {
      await authApi.resetPassword(resetToken, newPassword);
      setStep('done');
    } catch (err: any) {
      setError(err.response?.data?.error || 'Failed to reset password.');
    } finally { setLoading(false); }
  };

  return (
    <div className="min-h-[70vh] flex items-center justify-center px-4 py-16 bg-offwhite">
      <div className="w-full max-w-sm">
        <div className="card p-8">

          {/* Header */}
          <div className="text-center mb-8">
            <div className="inline-flex p-3 bg-navy rounded-lg mb-4">
              {step === 'done' ? <CheckCircle className="w-6 h-6 text-white" /> :
               step === 'password' ? <Lock className="w-6 h-6 text-white" /> :
               <Mail className="w-6 h-6 text-white" />}
            </div>
            <h1 className="text-2xl font-bold text-charcoal">
              {step === 'email'    ? 'Forgot Password'    :
               step === 'otp'     ? 'Enter OTP'          :
               step === 'password'? 'New Password'        :
                                    'Password Reset'}
            </h1>
            <p className="text-slate-500 text-sm mt-1">
              {step === 'email'    ? 'We\'ll send an OTP to your email' :
               step === 'otp'     ? `OTP sent to ${email}`              :
               step === 'password'? 'Choose a strong new password'      :
                                    'Your password has been reset'}
            </p>
          </div>

          {/* Progress */}
          {step !== 'done' && (
            <div className="flex gap-1 mb-6">
              {(['email','otp','password'] as Step[]).map((s, i) => (
                <div key={s} className={`flex-1 h-1 rounded-full transition-colors ${
                  ['email','otp','password'].indexOf(step) >= i ? 'bg-navy' : 'bg-slate-200'
                }`} />
              ))}
            </div>
          )}

          {smtpConfigured === false && (
            <div className="mb-5 p-3 bg-amber-50 border border-amber-200 rounded text-amber-800 text-xs flex gap-2">
              <AlertTriangle className="w-4 h-4 shrink-0 mt-0.5" />
              <div>
                <strong>SMTP is NOT CONFIGURED.</strong> OTP emails cannot be sent until{' '}
                <code>MAIL_ENABLED=true</code>, <code>SMTP_USERNAME</code>, and <code>SMTP_PASSWORD</code> are set in <code>.env</code>.
              </div>
            </div>
          )}

          {error && (
            <div className="mb-5 p-3 bg-red-50 border border-red-100 rounded text-red-700 text-sm">
              {error}
            </div>
          )}

          {/* Step 1 – Email */}
          {step === 'email' && (
            <form onSubmit={handleSendOtp} className="space-y-5">
              <div>
                <label className="label" htmlFor="fp-email">Registered Email</label>
                <input
                  id="fp-email"
                  type="email"
                  className="input-field"
                  placeholder="you@example.com"
                  value={email}
                  onChange={e => setEmail(e.target.value)}
                  autoFocus
                  autoComplete="email"
                />
              </div>
              <button type="submit" className="btn-primary w-full" disabled={loading}>
                {loading ? 'Sending OTP…' : 'Send OTP'}
              </button>
            </form>
          )}

          {/* Step 2 – OTP */}
          {step === 'otp' && (
            <form onSubmit={handleVerifyOtp} className="space-y-5">
              <div>
                <label className="label" htmlFor="fp-otp">6-Digit OTP</label>
                <input
                  id="fp-otp"
                  type="text"
                  inputMode="numeric"
                  pattern="[0-9]{6}"
                  maxLength={6}
                  className="input-field text-center text-2xl font-bold tracking-[0.5em]"
                  placeholder="——————"
                  value={otp}
                  onChange={e => setOtp(e.target.value.replace(/\D/g, '').slice(0, 6))}
                  autoFocus
                  autoComplete="one-time-code"
                />
                <p className="text-xs text-slate-400 mt-1">OTP expires in 10 minutes.</p>
              </div>
              <button type="submit" className="btn-primary w-full" disabled={loading}>
                {loading ? 'Verifying…' : 'Verify OTP'}
              </button>
              <button
                type="button"
                onClick={handleResend}
                disabled={cooldown > 0 || loading}
                className="w-full text-sm text-center text-accent hover:underline disabled:text-slate-400 disabled:no-underline disabled:cursor-not-allowed"
              >
                {cooldown > 0 ? `Resend OTP in ${cooldown}s` : 'Resend OTP'}
              </button>
            </form>
          )}

          {/* Step 3 – New Password */}
          {step === 'password' && (
            <form onSubmit={handleResetPassword} className="space-y-5">
              <div>
                <label className="label" htmlFor="fp-new">New Password</label>
                <div className="relative">
                  <input
                    id="fp-new"
                    type={showNew ? 'text' : 'password'}
                    className="input-field pr-10"
                    placeholder="Min. 8 chars"
                    value={newPassword}
                    onChange={e => setNewPassword(e.target.value)}
                    autoFocus
                    autoComplete="new-password"
                  />
                  <button type="button" tabIndex={-1}
                    onClick={() => setShowNew(v => !v)}
                    className="absolute right-3 top-1/2 -translate-y-1/2 text-slate-400 hover:text-charcoal">
                    {showNew ? <EyeOff className="w-4 h-4" /> : <Eye className="w-4 h-4" />}
                  </button>
                </div>
                {newPassword && (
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
                <label className="label" htmlFor="fp-confirm">Confirm Password</label>
                <div className="relative">
                  <input
                    id="fp-confirm"
                    type={showConfirm ? 'text' : 'password'}
                    className="input-field pr-10"
                    placeholder="Repeat new password"
                    value={confirmPassword}
                    onChange={e => setConfirmPassword(e.target.value)}
                    autoComplete="new-password"
                  />
                  <button type="button" tabIndex={-1}
                    onClick={() => setShowConfirm(v => !v)}
                    className="absolute right-3 top-1/2 -translate-y-1/2 text-slate-400 hover:text-charcoal">
                    {showConfirm ? <EyeOff className="w-4 h-4" /> : <Eye className="w-4 h-4" />}
                  </button>
                </div>
                {confirmPassword && newPassword !== confirmPassword && (
                  <p className="text-xs text-red-500 mt-1">Passwords do not match.</p>
                )}
              </div>
              <button type="submit" className="btn-primary w-full" disabled={loading}>
                {loading ? 'Resetting…' : 'Reset Password'}
              </button>
            </form>
          )}

          {/* Step 4 – Done */}
          {step === 'done' && (
            <div className="text-center space-y-5">
              <div className="p-4 bg-green-50 border border-green-100 rounded text-green-700 text-sm">
                Password reset successfully. You can now sign in with your new password.
              </div>
              <button className="btn-primary w-full" onClick={() => navigate('/login')}>
                Sign In
              </button>
            </div>
          )}

          {/* Footer links */}
          {step !== 'done' && (
            <p className="text-center text-sm text-slate-500 mt-6">
              <Link to="/login" className="text-accent hover:underline inline-flex items-center gap-1">
                <ArrowLeft className="w-3 h-3" /> Back to Sign In
              </Link>
            </p>
          )}
        </div>
      </div>
    </div>
  );
}
