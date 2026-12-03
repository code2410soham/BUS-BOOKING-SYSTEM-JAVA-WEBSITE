import React, { useState, useEffect, useRef } from 'react';
import { Link, useLocation, useNavigate } from 'react-router-dom';
import { useAuthStore } from '../../stores/authStore';
import { authApi, bookingApi, routeRequestApi } from '../../services/api';
import {
  Bus, Search, Ticket, XCircle, User as UserIcon, RefreshCw,
  Award, QrCode, Route, LogOut,
  Menu, X, Bell, PanelLeftClose, PanelLeftOpen, ChevronDown
} from 'lucide-react';

interface CustomerNavItem {
  label: string;
  to?: string;
  icon: React.ComponentType<{ className?: string }>;
  action?: 'logout';
  badgeKey?: 'upcoming' | 'routeUpdates';
}

const CUSTOMER_NAV: CustomerNavItem[] = [
  { label: 'Search Buses & Book', to: '/dashboard/search', icon: Search },
  { label: 'My Tickets & E-Ticket', to: '/dashboard/tickets', icon: Ticket, badgeKey: 'upcoming' },
  { label: 'Cancel Booking & Refund', to: '/dashboard/cancel', icon: XCircle },
  { label: 'Profile & Contact Info', to: '/dashboard/profile', icon: UserIcon },
  { label: 'Reschedule a Booking', to: '/dashboard/reschedule', icon: RefreshCw },
  { label: 'Travel Stats & Loyalty', to: '/dashboard/stats', icon: Award },
  { label: 'Verify Ticket by PNR', to: '/dashboard/pnr', icon: QrCode },
  { label: 'Request a New Route', to: '/dashboard/route-requests', icon: Route, badgeKey: 'routeUpdates' },
  { label: 'Logout', icon: LogOut, action: 'logout' },
];

const ROUTE_TITLES: Record<string, string> = {
  '/dashboard': 'View My Tickets & Print E-Ticket',
  '/dashboard/bookings': 'View My Tickets & Print E-Ticket',
  '/dashboard/tickets': 'View My Tickets & Print E-Ticket',
  '/dashboard/search': 'Search Buses & Book Tickets',
  '/dashboard/cancel': 'Cancel a Booking (with Refund)',
  '/dashboard/cancellations': 'Cancel a Booking (with Refund)',
  '/dashboard/profile': 'View Profile / Edit Contact Info',
  '/dashboard/reschedule': 'Reschedule a Booking',
  '/dashboard/stats': 'My Travel Stats & Loyalty Points',
  '/dashboard/payments': 'My Travel Stats & Loyalty Points',
  '/dashboard/pnr': 'Verify Ticket Status by PNR',
  '/dashboard/route-requests': 'Request a New Bus Route',
  '/dashboard/requests': 'Request a New Bus Route',
};

export function CustomerLayout({ children }: { children: React.ReactNode }) {
  const { user, clearAuth } = useAuthStore();
  const location = useLocation();
  const navigate = useNavigate();

  const [collapsed, setCollapsed] = useState(false);
  const [mobileOpen, setMobileOpen] = useState(false);
  const [notifOpen, setNotifOpen] = useState(false);
  const [profileOpen, setProfileOpen] = useState(false);
  const [alerts, setAlerts] = useState({ upcoming: 0, routeUpdates: 0, refunds: 0 });

  const notifRef = useRef<HTMLDivElement>(null);
  const profileRef = useRef<HTMLDivElement>(null);

  useEffect(() => {
    const handleClickOutside = (e: MouseEvent) => {
      if (notifRef.current && !notifRef.current.contains(e.target as Node)) setNotifOpen(false);
      if (profileRef.current && !profileRef.current.contains(e.target as Node)) setProfileOpen(false);
    };
    document.addEventListener('mousedown', handleClickOutside);
    return () => document.removeEventListener('mousedown', handleClickOutside);
  }, []);

  useEffect(() => {
    setMobileOpen(false);
  }, [location.pathname]);

  useEffect(() => {
    let active = true;
    const today = new Date().toISOString().slice(0, 10);
    Promise.all([
      bookingApi.myBookings().catch(() => ({ data: [] })),
      routeRequestApi.myRequests().catch(() => ({ data: [] })),
      bookingApi.myCancellations().catch(() => ({ data: [] })),
    ]).then(([bRes, rRes, cRes]) => {
      if (!active) return;
      const upcoming = Array.isArray(bRes.data)
        ? bRes.data.filter((b: any) => b.status === 'BOOKED' && b.date >= today).length
        : 0;
      const routeUpdates = Array.isArray(rRes.data)
        ? rRes.data.filter((r: any) => r.status === 'APPROVED' || r.status === 'REJECTED').length
        : 0;
      const refunds = Array.isArray(cRes.data)
        ? cRes.data.filter((c: any) => c.refundStatus === 'PROCESSED').length
        : 0;
      setAlerts({ upcoming, routeUpdates, refunds });
    });
    return () => { active = false; };
  }, [location.pathname]);

  const handleLogout = () => {
    authApi.logout().catch(() => {});
    clearAuth();
    navigate('/login');
  };

  const isActive = (to?: string) => {
    if (!to) return false;
    if (to === '/dashboard/tickets') {
      return location.pathname === '/dashboard'
        || location.pathname === '/dashboard/tickets'
        || location.pathname === '/dashboard/bookings';
    }
    if (to === '/dashboard/route-requests') {
      return location.pathname === '/dashboard/route-requests' || location.pathname === '/dashboard/requests';
    }
    if (to === '/dashboard/cancel') {
      return location.pathname === '/dashboard/cancel' || location.pathname === '/dashboard/cancellations';
    }
    return location.pathname === to;
  };

  const pageTitle = ROUTE_TITLES[location.pathname] || 'Passenger Portal';
  const totalNotifs = alerts.upcoming + alerts.routeUpdates;

  const sidebarContent = (isMobile: boolean) => (
    <div className="flex flex-col h-full bg-navy text-slate-200 select-none">
      {/* Brand */}
      <div className="h-16 px-4 flex items-center justify-between border-b border-navy-light shrink-0">
        <Link to="/dashboard" className="flex items-center gap-2.5 overflow-hidden">
          <div className="p-1.5 bg-accent rounded shrink-0">
            <Bus className="w-5 h-5 text-white" />
          </div>
          {(!collapsed || isMobile) && (
            <div className="truncate">
              <div className="text-white font-semibold text-sm tracking-wide leading-tight">
                Aeroline <span className="text-accent-light font-light">Travels</span>
              </div>
              <div className="text-[10px] uppercase tracking-widest text-slate-400 font-semibold">
                Passenger Portal
              </div>
            </div>
          )}
        </Link>
        {isMobile && (
          <button
            type="button"
            onClick={() => setMobileOpen(false)}
            className="p-1.5 text-slate-400 hover:text-white rounded"
            aria-label="Close sidebar"
          >
            <X className="w-5 h-5" />
          </button>
        )}
      </div>

      {/* 9 Customer Modules */}
      <nav className="flex-1 overflow-y-auto py-4 px-2 space-y-1">
        {(!collapsed || isMobile) && (
          <div className="px-3 pb-2 text-[11px] font-semibold uppercase tracking-wider text-slate-400">
            Passenger Services
          </div>
        )}
        {CUSTOMER_NAV.map(item => {
          const Icon = item.icon;
          const active = isActive(item.to);
          const badgeVal = item.badgeKey ? alerts[item.badgeKey] : 0;

          if (item.action === 'logout') {
            return (
              <div key={item.label} className="pt-3 mt-3 border-t border-navy-light">
                <button
                  type="button"
                  onClick={handleLogout}
                  title={collapsed && !isMobile ? item.label : undefined}
                  className="w-full flex items-center gap-3 px-3 py-2.5 rounded-md text-xs font-medium text-red-300 hover:bg-red-500/15 hover:text-red-200 transition-colors"
                >
                  <Icon className="w-4 h-4 shrink-0" />
                  {(!collapsed || isMobile) && <span className="truncate">{item.label}</span>}
                </button>
              </div>
            );
          }

          return (
            <Link
              key={item.to}
              to={item.to!}
              title={collapsed && !isMobile ? item.label : undefined}
              className={`flex items-center justify-between gap-2 px-3 py-2.5 rounded-md text-xs font-medium transition-colors ${
                active
                  ? 'bg-accent text-white shadow-sm'
                  : 'text-slate-300 hover:bg-navy-light hover:text-white'
              }`}
            >
              <div className="flex items-center gap-3 min-w-0">
                <Icon className={`w-4 h-4 shrink-0 ${active ? 'text-white' : 'text-slate-400'}`} />
                {(!collapsed || isMobile) && <span className="truncate">{item.label}</span>}
              </div>
              {(!collapsed || isMobile) && badgeVal > 0 && (
                <span className="px-1.5 py-0.5 text-[10px] font-bold rounded-full bg-amber-500 text-navy-dark shrink-0">
                  {badgeVal}
                </span>
              )}
            </Link>
          );
        })}
      </nav>
    </div>
  );

  return (
    <div className="min-h-screen flex bg-offwhite">
      {/* Desktop Sidebar */}
      <aside
        className={`hidden lg:block shrink-0 border-r border-navy-dark transition-all duration-200 sticky top-0 h-screen ${
          collapsed ? 'w-[68px]' : 'w-64'
        }`}
      >
        {sidebarContent(false)}
      </aside>

      {/* Mobile Drawer */}
      {mobileOpen && (
        <div className="fixed inset-0 z-50 lg:hidden flex">
          <div className="fixed inset-0 bg-black/50" onClick={() => setMobileOpen(false)} />
          <aside className="relative w-72 max-w-[85vw] h-full z-10 shadow-xl">
            {sidebarContent(true)}
          </aside>
        </div>
      )}

      {/* Main Content */}
      <div className="flex-1 flex flex-col min-w-0">
        {/* Minimal Header */}
        <header className="h-16 bg-white border-b border-slate-200 px-4 sm:px-6 flex items-center justify-between sticky top-0 z-30">
          <div className="flex items-center gap-3 min-w-0">
            <button
              type="button"
              onClick={() => setMobileOpen(true)}
              className="lg:hidden p-2 rounded-md text-slate-600 hover:bg-slate-100"
              aria-label="Open navigation"
            >
              <Menu className="w-5 h-5" />
            </button>
            <button
              type="button"
              onClick={() => setCollapsed(c => !c)}
              className="hidden lg:inline-flex p-2 rounded-md text-slate-500 hover:bg-slate-100 hover:text-charcoal"
              title={collapsed ? 'Expand sidebar' : 'Collapse sidebar'}
              aria-label="Toggle sidebar"
            >
              {collapsed ? <PanelLeftOpen className="w-5 h-5" /> : <PanelLeftClose className="w-5 h-5" />}
            </button>
            {collapsed && (
              <Link to="/dashboard" className="hidden lg:flex items-center gap-2 pr-2 border-r border-slate-200">
                <span className="font-semibold text-sm text-navy">Aeroline</span>
              </Link>
            )}
            <h1 className="text-base sm:text-lg font-semibold text-charcoal truncate">
              {pageTitle}
            </h1>
          </div>

          {/* Right Controls: Notifications + Customer Profile */}
          <div className="flex items-center gap-2 sm:gap-3 shrink-0">
            <div className="relative" ref={notifRef}>
              <button
                type="button"
                onClick={() => setNotifOpen(o => !o)}
                className="relative p-2 rounded-md text-slate-500 hover:bg-slate-100 hover:text-charcoal transition-colors"
                aria-label="Notifications"
              >
                <Bell className="w-5 h-5" />
                {totalNotifs > 0 && (
                  <span className="absolute top-1 right-1 w-4 h-4 rounded-full bg-accent text-white text-[10px] font-bold flex items-center justify-center">
                    {totalNotifs > 9 ? '9+' : totalNotifs}
                  </span>
                )}
              </button>

              {notifOpen && (
                <div className="absolute right-0 mt-2 w-72 bg-white rounded-lg shadow-lg border border-slate-200 py-2 z-50">
                  <div className="px-4 py-2 border-b border-slate-100 flex items-center justify-between">
                    <span className="text-xs font-semibold uppercase tracking-wide text-slate-500">
                      My Notifications
                    </span>
                    <span className="badge badge-info">{totalNotifs} updates</span>
                  </div>
                  <div className="divide-y divide-slate-100">
                    <Link
                      to="/dashboard/tickets"
                      onClick={() => setNotifOpen(false)}
                      className="flex items-center justify-between px-4 py-2.5 text-sm hover:bg-slate-50"
                    >
                      <span className="text-slate-700">Upcoming Journeys</span>
                      <span className={`badge ${alerts.upcoming > 0 ? 'badge-success' : 'badge-neutral'}`}>
                        {alerts.upcoming}
                      </span>
                    </Link>
                    <Link
                      to="/dashboard/route-requests"
                      onClick={() => setNotifOpen(false)}
                      className="flex items-center justify-between px-4 py-2.5 text-sm hover:bg-slate-50"
                    >
                      <span className="text-slate-700">Reviewed Route Requests</span>
                      <span className={`badge ${alerts.routeUpdates > 0 ? 'badge-info' : 'badge-neutral'}`}>
                        {alerts.routeUpdates}
                      </span>
                    </Link>
                    <Link
                      to="/dashboard/cancel"
                      onClick={() => setNotifOpen(false)}
                      className="flex items-center justify-between px-4 py-2.5 text-sm hover:bg-slate-50"
                    >
                      <span className="text-slate-700">Processed Refunds</span>
                      <span className="badge badge-neutral">{alerts.refunds}</span>
                    </Link>
                  </div>
                </div>
              )}
            </div>

            <div className="relative" ref={profileRef}>
              <button
                type="button"
                onClick={() => setProfileOpen(o => !o)}
                className="flex items-center gap-2 px-2.5 py-1.5 rounded-md border border-slate-200 hover:bg-slate-50 text-sm transition-colors"
              >
                <div className="w-7 h-7 rounded-full bg-navy text-white flex items-center justify-center text-xs font-semibold">
                  {user?.fullName ? user.fullName.charAt(0).toUpperCase() : <UserIcon className="w-4 h-4" />}
                </div>
                <div className="hidden sm:block text-left leading-tight">
                  <div className="text-xs font-semibold text-charcoal">{user?.fullName || 'Passenger'}</div>
                  <div className="text-[10px] text-slate-400 uppercase">{user?.role || 'CUSTOMER'}</div>
                </div>
                <ChevronDown className="w-3.5 h-3.5 text-slate-400" />
              </button>

              {profileOpen && (
                <div className="absolute right-0 mt-2 w-56 bg-white rounded-lg shadow-lg border border-slate-200 py-1 z-50">
                  <div className="px-4 py-2.5 border-b border-slate-100">
                    <div className="text-xs font-semibold text-charcoal truncate">{user?.fullName}</div>
                    <div className="text-xs text-slate-400 truncate">@{user?.username} · {user?.role}</div>
                  </div>
                  <Link
                    to="/dashboard/profile"
                    onClick={() => setProfileOpen(false)}
                    className="block px-4 py-2 text-sm text-slate-700 hover:bg-slate-50"
                  >
                    Edit Contact Info
                  </Link>
                  <Link
                    to="/dashboard/stats"
                    onClick={() => setProfileOpen(false)}
                    className="block px-4 py-2 text-sm text-slate-700 hover:bg-slate-50"
                  >
                    Travel Stats &amp; Loyalty
                  </Link>
                  <button
                    type="button"
                    onClick={handleLogout}
                    className="w-full text-left px-4 py-2 text-sm text-red-600 hover:bg-red-50 flex items-center gap-2 border-t border-slate-100"
                  >
                    <LogOut className="w-4 h-4" />
                    Sign Out
                  </button>
                </div>
              )}
            </div>
          </div>
        </header>

        {/* Page Body */}
        <main className="flex-1 p-4 sm:p-6 lg:p-8 max-w-[1440px] w-full mx-auto">
          {children}
        </main>
      </div>
    </div>
  );
}
