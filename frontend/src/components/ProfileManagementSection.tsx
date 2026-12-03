import React, { useState } from 'react';
import { authApi } from '../services/api';
import { useAuthStore } from '../stores/authStore';
import {
  User as UserIcon, Mail, KeyRound, ShieldCheck, CheckCircle2,
  AlertTriangle, AlertCircle, Save, Send
} from 'lucide-react';

interface ProfileManagementSectionProps {
  roleDetails?: { label: string; value: string }[];
}

export function ProfileManagementSection({ roleDetails = [] }: ProfileManagementSectionProps) {
  const { user, setAuth, accessToken, refreshToken } = useAuthStore();

  const [profile, setProfile] = useState({
    fullName: user?.fullName || '',
    phone: user?.phone || '',
    address: user?.address || '',
  });
  const [savingProfile, setSavingProfile] = useState(false);

  const [emailInput, setEmailInput] = useState(user?.email || '');
  const [otpInput, setOtpInput] = useState('');
  const [otpSent, setOtpSent] = useState(false);
  const [sendingOtp, setSendingOtp] = useState(false);
  const [verifyingOtp, setVerifyingOtp] = useState(false);

  const [pwForm, setPwForm] = useState({ oldPassword: '', newPassword: '', confirmPassword: '' });
  const [savingPw, setSavingPw] = useState(false);

  const [msg, setMsg] = useState('');
  const [err, setErr] = useState('');

  const hasEmail = Boolean(user?.email && user.email.trim().length > 0);
  const isVerified = Boolean(user?.emailVerified && hasEmail);

  const syncUser = (updated: any) => {
    if (updated && accessToken && refreshToken) {
      setAuth(updated, accessToken, refreshToken);
    }
  };

  const handleProfileSave = async (e: React.FormEvent) => {
    e.preventDefault();
    setMsg('');
    setErr('');
    if (!profile.fullName.trim() || !profile.phone.trim()) {
      setErr('Full name and mobile number are required.');
      return;
    }
    setSavingProfile(true);
    try {
      const res = await authApi.updateProfile({
        fullName: profile.fullName.trim(),
        phone: profile.phone.trim(),
        address: profile.address.trim(),
      });
      if (res.data?.user) syncUser(res.data.user);
      setMsg('Personal & contact details saved.');
    } catch (e: any) {
      setErr(e.response?.data?.error || 'Failed to update profile.');
    } finally {
      setSavingProfile(false);
    }
  };

  const handleSendEmailOtp = async (e: React.FormEvent) => {
    e.preventDefault();
    setMsg('');
    setErr('');
    const clean = emailInput.trim();
    if (!clean || !clean.includes('@')) {
      setErr('Please enter a valid email address.');
      return;
    }
    setSendingOtp(true);
    try {
      const res = await authApi.sendEmailOtp(clean);
      setOtpSent(true);
      setMsg(res.data?.message || `Verification OTP sent to ${clean}.`);
    } catch (e: any) {
      setErr(e.response?.data?.error || 'Failed to send verification OTP.');
    } finally {
      setSendingOtp(false);
    }
  };

  const handleVerifyEmailOtp = async (e: React.FormEvent) => {
    e.preventDefault();
    setMsg('');
    setErr('');
    if (!otpInput.trim()) {
      setErr('Enter the 6-digit OTP sent to your email.');
      return;
    }
    setVerifyingOtp(true);
    try {
      const res = await authApi.verifyEmailOtp(emailInput.trim(), otpInput.trim());
      if (res.data?.user) syncUser(res.data.user);
      setOtpSent(false);
      setOtpInput('');
      setMsg('Email address verified and linked to your account.');
    } catch (e: any) {
      setErr(e.response?.data?.error || 'OTP verification failed.');
    } finally {
      setVerifyingOtp(false);
    }
  };

  const handlePasswordChange = async (e: React.FormEvent) => {
    e.preventDefault();
    setMsg('');
    setErr('');
    if (pwForm.newPassword.length < 8) {
      setErr('New password must be at least 8 characters (upper, lower, digit, special).');
      return;
    }
    if (pwForm.newPassword !== pwForm.confirmPassword) {
      setErr('New password and confirmation do not match.');
      return;
    }
    setSavingPw(true);
    try {
      await authApi.changePassword(pwForm.oldPassword, pwForm.newPassword);
      setMsg('Password updated successfully.');
      setPwForm({ oldPassword: '', newPassword: '', confirmPassword: '' });
    } catch (e: any) {
      setErr(e.response?.data?.error || 'Failed to change password.');
    } finally {
      setSavingPw(false);
    }
  };

  return (
    <div className="space-y-6">
      {/* Missing / Unverified Email Prompt */}
      {!isVerified && (
        <div className="p-4 bg-amber-50 border border-amber-200 rounded-lg flex items-start gap-3 text-sm text-amber-900">
          <AlertTriangle className="w-5 h-5 text-amber-600 shrink-0 mt-0.5" />
          <div>
            <div className="font-semibold">
              {hasEmail ? 'Email Address Unverified' : 'No Email Address on File'}
            </div>
            <p className="text-xs text-amber-800 mt-0.5">
              Verify your email address below to receive booking PDF tickets, OTP recovery links, and schedule notifications.
            </p>
          </div>
        </div>
      )}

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
        {/* Personal & Contact Info */}
        <form onSubmit={handleProfileSave} className="card p-6 space-y-4">
          <div className="flex items-center gap-2 font-semibold text-charcoal border-b border-slate-100 pb-3">
            <UserIcon className="w-4 h-4 text-accent" />
            <span>Personal &amp; Contact Details</span>
          </div>

          <div className="grid grid-cols-2 gap-3 p-3 bg-slate-50 rounded-lg text-xs">
            <div>
              <span className="text-slate-400 uppercase block">Username</span>
              <span className="font-semibold text-navy">@{user?.username}</span>
            </div>
            <div>
              <span className="text-slate-400 uppercase block">Assigned Role</span>
              <span className="badge badge-info mt-0.5">{user?.role}</span>
            </div>
            <div>
              <span className="text-slate-400 uppercase block">Account Created</span>
              <span className="text-slate-600">{user?.createdAt || '—'}</span>
            </div>
            <div>
              <span className="text-slate-400 uppercase block">Last Login</span>
              <span className="text-slate-600">{user?.lastLogin || '—'}</span>
            </div>
            {roleDetails.map(d => (
              <div key={d.label} className="col-span-2 pt-1 border-t border-slate-200/70">
                <span className="text-slate-400 uppercase block">{d.label}</span>
                <span className="font-medium text-charcoal">{d.value}</span>
              </div>
            ))}
          </div>

          <div>
            <label className="label">Full Name *</label>
            <input
              className="input-field"
              required
              value={profile.fullName}
              onChange={e => setProfile({ ...profile, fullName: e.target.value })}
            />
          </div>
          <div>
            <label className="label">Mobile Number *</label>
            <input
              className="input-field"
              required
              value={profile.phone}
              onChange={e => setProfile({ ...profile, phone: e.target.value })}
            />
          </div>
          <div>
            <label className="label">Address</label>
            <input
              className="input-field"
              placeholder="City, State, PIN"
              value={profile.address}
              onChange={e => setProfile({ ...profile, address: e.target.value })}
            />
          </div>

          <button type="submit" disabled={savingProfile} className="btn-primary inline-flex items-center gap-2">
            <Save className="w-4 h-4" />
            {savingProfile ? 'Saving…' : 'Save Profile Details'}
          </button>
        </form>

        {/* Email Verification & Password */}
        <div className="space-y-6">
          <div className="card p-6 space-y-4">
            <div className="flex items-center justify-between border-b border-slate-100 pb-3">
              <div className="flex items-center gap-2 font-semibold text-charcoal">
                <Mail className="w-4 h-4 text-accent" />
                <span>Email Address &amp; Verification</span>
              </div>
              <span className={`badge ${isVerified ? 'badge-success' : hasEmail ? 'badge-warning' : 'badge-danger'}`}>
                {isVerified ? 'VERIFIED' : hasEmail ? 'UNVERIFIED' : 'MISSING'}
              </span>
            </div>

            <form onSubmit={handleSendEmailOtp} className="space-y-3">
              <div>
                <label className="label">Email Address</label>
                <div className="flex gap-2">
                  <input
                    type="email"
                    required
                    className="input-field flex-1"
                    placeholder="you@example.com"
                    value={emailInput}
                    onChange={e => { setEmailInput(e.target.value); setOtpSent(false); }}
                  />
                  <button
                    type="submit"
                    disabled={sendingOtp}
                    className="btn-secondary text-xs px-3 inline-flex items-center gap-1.5 shrink-0"
                  >
                    <Send className="w-3.5 h-3.5" />
                    {sendingOtp ? 'Sending…' : 'Send OTP'}
                  </button>
                </div>
              </div>
            </form>

            {otpSent && (
              <form onSubmit={handleVerifyEmailOtp} className="p-3 bg-slate-50 rounded-lg border border-slate-200 space-y-3">
                <label className="label">Enter 6-Digit Verification OTP</label>
                <div className="flex gap-2">
                  <input
                    className="input-field flex-1 font-mono tracking-widest"
                    required
                    maxLength={6}
                    placeholder="123456"
                    value={otpInput}
                    onChange={e => setOtpInput(e.target.value)}
                  />
                  <button type="submit" disabled={verifyingOtp} className="btn-primary text-xs px-4 shrink-0">
                    {verifyingOtp ? 'Verifying…' : 'Verify & Save'}
                  </button>
                </div>
              </form>
            )}
          </div>

          <form onSubmit={handlePasswordChange} className="card p-6 space-y-4">
            <div className="flex items-center gap-2 font-semibold text-charcoal border-b border-slate-100 pb-3">
              <KeyRound className="w-4 h-4 text-accent" />
              <span>Change Password</span>
            </div>

            <div>
              <label className="label">Current Password *</label>
              <input
                type="password"
                required
                className="input-field"
                value={pwForm.oldPassword}
                onChange={e => setPwForm({ ...pwForm, oldPassword: e.target.value })}
              />
            </div>
            <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
              <div>
                <label className="label">New Password *</label>
                <input
                  type="password"
                  required
                  minLength={8}
                  className="input-field"
                  value={pwForm.newPassword}
                  onChange={e => setPwForm({ ...pwForm, newPassword: e.target.value })}
                />
              </div>
              <div>
                <label className="label">Confirm Password *</label>
                <input
                  type="password"
                  required
                  minLength={8}
                  className="input-field"
                  value={pwForm.confirmPassword}
                  onChange={e => setPwForm({ ...pwForm, confirmPassword: e.target.value })}
                />
              </div>
            </div>

            <button type="submit" disabled={savingPw} className="btn-secondary inline-flex items-center gap-2">
              <ShieldCheck className="w-4 h-4" />
              {savingPw ? 'Updating…' : 'Update Password'}
            </button>
          </form>
        </div>
      </div>
    </div>
  );
}
