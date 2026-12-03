import React, { useState, useEffect } from 'react';
import { Link } from 'react-router-dom';
import { adminApi } from '../../services/api';
import { AdminDashboard } from '../../types';
import { Bus, Users, Ticket, BarChart3, MessageSquare, ShieldCheck } from 'lucide-react';

export function AdminDashboardPage() {
  const [stats, setStats] = useState<AdminDashboard | null>(null);
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    adminApi.dashboard()
      .then(r => setStats(r.data))
      .catch(() => {})
      .finally(() => setLoading(false));
  }, []);

  return (
    <div className="max-w-7xl mx-auto px-4 py-10">
      <div className="mb-8">
        <h1 className="page-title">Administrator Console</h1>
        <p className="text-sm text-slate-500">Platform metrics, fleet management, user security, and reporting.</p>
      </div>

      {/* Quick Navigation */}
      <div className="grid grid-cols-2 sm:grid-cols-3 lg:grid-cols-6 gap-3 mb-8">
        <Link to="/admin/buses" className="card p-4 hover:border-accent/40 flex items-center gap-3">
          <Bus className="w-5 h-5 text-accent" />
          <span className="text-sm font-semibold">Manage Buses</span>
        </Link>
        <Link to="/admin/bookings" className="card p-4 hover:border-accent/40 flex items-center gap-3">
          <Ticket className="w-5 h-5 text-accent" />
          <span className="text-sm font-semibold">Bookings</span>
        </Link>
        <Link to="/admin/users" className="card p-4 hover:border-accent/40 flex items-center gap-3">
          <Users className="w-5 h-5 text-accent" />
          <span className="text-sm font-semibold">Users & Roles</span>
        </Link>
        <Link to="/admin/reports" className="card p-4 hover:border-accent/40 flex items-center gap-3">
          <BarChart3 className="w-5 h-5 text-accent" />
          <span className="text-sm font-semibold">Reports</span>
        </Link>
        <Link to="/admin/whatsapp" className="card p-4 hover:border-accent/40 flex items-center gap-3">
          <MessageSquare className="w-5 h-5 text-accent" />
          <span className="text-sm font-semibold">WhatsApp Logs</span>
        </Link>
        <Link to="/admin/temporal" className="card p-4 hover:border-accent/40 flex items-center gap-3">
          <ShieldCheck className="w-5 h-5 text-accent" />
          <span className="text-sm font-semibold">TRBAC & Audit</span>
        </Link>
      </div>

      {loading || !stats ? (
        <div className="card p-12 text-center text-slate-400">Loading platform metrics…</div>
      ) : (
        <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4">
          <MetricCard label="Total Users" value={stats.totalUsers} />
          <MetricCard label="Fleet (Active / Total)" value={`${stats.activeBuses} / ${stats.totalBuses}`} />
          <MetricCard label="Confirmed Bookings" value={stats.confirmedBookings} sub={`${stats.cancelledBookings} cancelled`} />
          <MetricCard label="Gross Revenue" value={`₹${stats.grossRevenue.toFixed(2)}`} sub={`Net: ₹${stats.netRevenue.toFixed(2)}`} />
        </div>
      )}
    </div>
  );
}

function MetricCard({ label, value, sub }: { label: string; value: string | number; sub?: string }) {
  return (
    <div className="card p-5">
      <span className="text-xs text-slate-400 uppercase tracking-wide">{label}</span>
      <div className="text-2xl font-bold text-charcoal mt-1">{value}</div>
      {sub && <div className="text-xs text-slate-500 mt-1">{sub}</div>}
    </div>
  );
}
