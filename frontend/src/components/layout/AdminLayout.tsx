import React, { useState, useEffect, useRef } from 'react';
import { Link, useLocation, useNavigate } from 'react-router-dom';
import { useAuthStore } from '../../stores/authStore';
import { adminApi, authApi, whatsappApi } from '../../services/api';
import {
  Bus, PlusCircle, List, Edit3, PowerOff,
  FileSpreadsheet, BarChart3, PieChart, CalendarRange,
  Users, XCircle, RotateCcw,
  MessageSquare, Download,
  MapPin, QrCode,
  ShieldCheck, Trash2, LogOut,
  Menu, X, ChevronDown, ChevronRight, Bell, PanelLeftClose, PanelLeftOpen, User as UserIcon
} from 'lucide-react';

interface NavItem {
  label: string;
  to?: string;
  icon: React.ComponentType<{ className?: string }>;
  action?: 'logout';
  badgeKey?: 'routeRequests' | 'whatsappFailed' | 'pendingRefunds';
}

interface NavSection {
  id: string;
  title: string;
  items: NavItem[];
}

const NAV_SECTIONS: NavSection[] = [
  {
    id: 'fleet',
    title: 'Fleet & Schedules',
    items: [
      { label: 'Add New Bus Schedule', to: '/admin/fleet/add', icon: PlusCircle },
      { label: 'View All Fleet Buses', to: '/admin/buses', icon: List },
      { label: 'Edit Bus Schedule / Status', to: '/admin/fleet/edit', icon: Edit3 },
      { label: 'Delete / Deactivate Bus', to: '/admin/fleet/deactivate', icon: PowerOff },
    ],
  },
  {
    id: 'reports',
    title: 'Reports & Analytics',
    items: [
      { label: 'Bookings & Sales Report', to: '/admin/reports/sales', icon: FileSpreadsheet },
      { label: 'Platform Analytics & Revenue', to: '/admin', icon: BarChart3 },
      { label: 'Bus-Wise Booking & Utility', to: '/admin/reports/bus-utility', icon: PieChart },
      { label: 'Monthly Revenue Breakdown', to: '/admin/reports/monthly', icon: CalendarRange },
    ],
  },
  {
    id: 'users-bookings',
    title: 'Users & Bookings',
    items: [
      { label: 'Manage Users & Operators', to: '/admin/users', icon: Users },
      { label: 'Force Cancel Booking', to: '/admin/bookings/force-cancel', icon: XCircle },
      { label: 'Process Cancellation Refunds', to: '/admin/bookings/refunds', icon: RotateCcw, badgeKey: 'pendingRefunds' },
    ],
  },
  {
    id: 'comm-data',
    title: 'Communication & Data',
    items: [
      { label: 'WhatsApp Audit & Retry', to: '/admin/whatsapp', icon: MessageSquare, badgeKey: 'whatsappFailed' },
      { label: 'Export Bookings to CSV', to: '/admin/data/export', icon: Download },
    ],
  },
  {
    id: 'route-ticket',
    title: 'Route & Ticket Management',
    items: [
      { label: 'Review Route Requests', to: '/admin/routes/requests', icon: MapPin, badgeKey: 'routeRequests' },
      { label: 'Verify Ticket by PNR', to: '/admin/tickets/verify', icon: QrCode },
    ],
  },
  {
    id: 'security-system',
    title: 'Security & System',
    items: [
      { label: 'Temporal Access & TRBAC', to: '/admin/temporal', icon: ShieldCheck },
      { label: 'Purge All Booking History', to: '/admin/system/purge', icon: Trash2 },
      { label: 'Logout', icon: LogOut, action: 'logout' },
    ],
  },
];

const ROUTE_TITLES: Record<string, string> = {
  '/admin': 'Platform Analytics & Revenue Dashboard',
  '/admin/reports/analytics': 'Platform Analytics & Revenue Dashboard',
  '/admin/fleet/add': 'Add New Bus Schedule',
  '/admin/buses': 'View All Fleet Buses',
  '/admin/fleet/edit': 'Edit Bus Schedule / Status',
  '/admin/fleet/deactivate': 'Delete / Deactivate Bus Schedule',
  '/admin/reports/sales': 'System-Wide Bookings & Sales Report',
  '/admin/reports/bus-utility': 'Bus-Wise Booking & Utility Report',
  '/admin/reports/monthly': 'Monthly Revenue Breakdown',
  '/admin/reports': 'Platform Analytics & Revenue Dashboard',
  '/admin/users': 'Manage Registered Users & Operators',
  '/admin/bookings': 'All Bookings',
  '/admin/bookings/force-cancel': 'Force Cancel Booking (Admin Override)',
  '/admin/bookings/refunds': 'Process Pending Cancellation Refunds',
  '/admin/whatsapp': 'WhatsApp Delivery Audit & Manual Retry',
  '/admin/data/export': 'Export All Bookings to CSV (with PNR)',
  '/admin/routes/requests': 'Review & Approve Route Requests',
  '/admin/tickets/verify': 'Verify Ticket by PNR',
  '/admin/temporal': 'Manage Temporal Access & Shift Policy (TRBAC)',
  '/admin/system/purge': 'Purge All Booking History',
  '/admin/profile': 'Administrator Profile & SMTP Audit',
};

export function AdminLayout({ children }: { children: React.ReactNode }) {
  const { user, clearAuth } = useAuthStore();
  const location = useLocation();
  const navigate = useNavigate();

  const [collapsed, setCollapsed] = useState(false);
  const [mobileOpen, setMobileOpen] = useState(false);
  const [expandedSections, setExpandedSections] = useState<Record<string, boolean>>({
    fleet: true,
    reports: true,
    'users-bookings': true,
    'comm-data': true,
    'route-ticket': true,
    'security-system': true,
  });

  const [notifOpen, setNotifOpen] = useState(false);
  const [profileOpen, setProfileOpen] = useState(false);
  const [badges, setBadges] = useState({
    routeRequests: 0,
    whatsappFailed: 0,
    pendingRefunds: 0,
  });

  const notifRef = useRef<HTMLDivElement>(null);
  const profileRef = useRef<HTMLDivElement>(null);

  useEffect(() => {
    const handleClickOutside = (e: MouseEvent) => {
      if (notifRef.current && !notifRef.current.contains(e.target as Node)) {
        setNotifOpen(false);
      }
      if (profileRef.current && !profileRef.current.contains(e.target as Node)) {
        setProfileOpen(false);
      }
    };
    document.addEventListener('mousedown', handleClickOutside);
    return () => document.removeEventListener('mousedown', handleClickOutside);
  }, []);

  useEffect(() => {
    setMobileOpen(false);
  }, [location.pathname]);

  useEffect(() => {
    let active = true;
    Promise.all([
      adminApi.routeRequests().catch(() => ({ data: [] })),
      whatsappApi.allDeliveries().catch(() => ({ data: [] })),
      adminApi.allCancellations().catch(() => ({ data: [] })),
    ]).then(([rr, wa, cx]) => {
      if (!active) return;
      const pendingRoutes = Array.isArray(rr.data)
        ? rr.data.filter((r: any) => r.status === 'PENDING').length
        : 0;
      const failedWa = Array.isArray(wa.data)
        ? wa.data.filter((d: any) => d.status === 'FAILED').length
        : 0;
      const pendingRef = Array.isArray(cx.data)
        ? cx.data.filter((c: any) => c.refundStatus === 'PENDING').length
        : 0;
      setBadges({
        routeRequests: pendingRoutes,
        whatsappFailed: failedWa,
        pendingRefunds: pendingRef,
      });
    });
    return () => { active = false; };
  }, [location.pathname]);

  const handleLogout = () => {
    authApi.logout().catch(() => {});
    clearAuth();
    navigate('/login');
  };

  const toggleSection = (id: string) => {
    setExpandedSections(prev => ({ ...prev, [id]: !prev[id] }));
  };

  const isActive = (to?: string) => {
    if (!to) return false;
    if (to === '/admin') {
      return location.pathname === '/admin' || location.pathname === '/admin/reports/analytics';
    }
    return location.pathname === to;
  };

  const pageTitle = ROUTE_TITLES[location.pathname] || 'Administrator Console';
  const totalNotifs = badges.routeRequests + badges.whatsappFailed + badges.pendingRefunds;

  const sidebarContent = (isMobile: boolean) => (
    <div className="flex flex-col h-full bg-navy text-slate-200 select-none">
      {/* Sidebar Brand */}
      <div className="h-16 px-4 flex items-center justify-between border-b border-navy-light shrink-0">
        <Link to="/admin" className="flex items-center gap-2.5 overflow-hidden">
          <div className="p-1.5 bg-accent rounded shrink-0">
            <Bus className="w-5 h-5 text-white" />
          </div>
          {(!collapsed || isMobile) && (
            <div className="truncate">
              <div className="text-white font-semibold text-sm tracking-wide leading-tight">
                Aeroline <span className="text-accent-light font-light">Travels</span>
              </div>
              <div className="text-[10px] uppercase tracking-widest text-slate-400 font-semibold">
                Admin Portal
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

      {/* Navigation Sections */}
      <nav className="flex-1 overflow-y-auto py-3 px-2 space-y-2">
        {NAV_SECTIONS.map(section => {
          const isOpen = expandedSections[section.id];
          return (
            <div key={section.id} className="pb-1">
              {(!collapsed || isMobile) ? (
                <button
                  type="button"
                  onClick={() => toggleSection(section.id)}
                  className="w-full flex items-center justify-between px-2.5 py-1.5 text-[11px] font-semibold uppercase tracking-wider text-slate-400 hover:text-slate-200 transition-colors"
                >
                  <span>{section.title}</span>
                  {isOpen ? <ChevronDown className="w-3.5 h-3.5" /> : <ChevronRight className="w-3.5 h-3.5" />}
                </button>
              ) : (
                <div className="border-t border-navy-light my-2 mx-2" />
              )}

              {(isOpen || (collapsed && !isMobile)) && (
                <div className="mt-1 space-y-0.5">
                  {section.items.map(item => {
                    const Icon = item.icon;
                    const active = isActive(item.to);
                    const badgeCount = item.badgeKey ? badges[item.badgeKey] : 0;

                    if (item.action === 'logout') {
                      return (
                        <button
                          key={item.label}
                          type="button"
                          onClick={handleLogout}
                          title={collapsed && !isMobile ? item.label : undefined}
                          className="w-full flex items-center gap-3 px-3 py-2 rounded-md text-xs font-medium text-red-300 hover:bg-red-500/15 hover:text-red-200 transition-colors"
                        >
                          <Icon className="w-4 h-4 shrink-0" />
                          {(!collapsed || isMobile) && <span className="truncate">{item.label}</span>}
                        </button>
                      );
                    }

                    return (
                      <Link
                        key={item.to}
                        to={item.to!}
                        title={collapsed && !isMobile ? item.label : undefined}
                        className={`flex items-center justify-between gap-2 px-3 py-2 rounded-md text-xs font-medium transition-colors ${
                          active
                            ? 'bg-accent text-white shadow-sm'
                            : 'text-slate-300 hover:bg-navy-light hover:text-white'
                        }`}
                      >
                        <div className="flex items-center gap-3 min-w-0">
                          <Icon className={`w-4 h-4 shrink-0 ${active ? 'text-white' : 'text-slate-400'}`} />
                          {(!collapsed || isMobile) && (
                            <span className="truncate">{item.label}</span>
                          )}
                        </div>
                        {(!collapsed || isMobile) && badgeCount > 0 && (
                          <span className="px-1.5 py-0.5 text-[10px] font-bold rounded-full bg-amber-500 text-navy-dark shrink-0">
                            {badgeCount}
                          </span>
                        )}
                      </Link>
                    );
                  })}
                </div>
              )}
            </div>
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

      {/* Mobile Sidebar Drawer */}
      {mobileOpen && (
        <div className="fixed inset-0 z-50 lg:hidden flex">
          <div
            className="fixed inset-0 bg-black/50"
            onClick={() => setMobileOpen(false)}
          />
          <aside className="relative w-72 max-w-[85vw] h-full z-10 shadow-xl">
            {sidebarContent(true)}
          </aside>
        </div>
      )}

      {/* Main Content Area */}
      <div className="flex-1 flex flex-col min-w-0">
        {/* Minimal Admin Header */}
        <header className="h-16 bg-white border-b border-slate-200 px-4 sm:px-6 flex items-center justify-between sticky top-0 z-30">
          <div className="flex items-center gap-3 min-w-0">
            {/* Mobile menu button */}
            <button
              type="button"
              onClick={() => setMobileOpen(true)}
              className="lg:hidden p-2 rounded-md text-slate-600 hover:bg-slate-100"
              aria-label="Open navigation"
            >
              <Menu className="w-5 h-5" />
            </button>

            {/* Desktop collapse toggle */}
            <button
              type="button"
              onClick={() => setCollapsed(c => !c)}
              className="hidden lg:inline-flex p-2 rounded-md text-slate-500 hover:bg-slate-100 hover:text-charcoal"
              title={collapsed ? 'Expand sidebar' : 'Collapse sidebar'}
              aria-label="Toggle sidebar"
            >
              {collapsed ? <PanelLeftOpen className="w-5 h-5" /> : <PanelLeftClose className="w-5 h-5" />}
            </button>

            {/* Compact logo when collapsed or on mobile */}
            {(collapsed) && (
              <Link to="/admin" className="hidden lg:flex items-center gap-2 pr-2 border-r border-slate-200">
                <span className="font-semibold text-sm text-navy">Aeroline</span>
              </Link>
            )}

            <h1 className="text-base sm:text-lg font-semibold text-charcoal truncate">
              {pageTitle}
            </h1>
          </div>

          {/* Right controls: Notifications + Profile/Logout */}
          <div className="flex items-center gap-2 sm:gap-3 shrink-0">
            {/* Notifications */}
            <div className="relative" ref={notifRef}>
              <button
                type="button"
                onClick={() => setNotifOpen(o => !o)}
                className="relative p-2 rounded-md text-slate-500 hover:bg-slate-100 hover:text-charcoal transition-colors"
                aria-label="Notifications"
              >
                <Bell className="w-5 h-5" />
                {totalNotifs > 0 && (
                  <span className="absolute top-1 right-1 w-4 h-4 rounded-full bg-red-600 text-white text-[10px] font-bold flex items-center justify-center">
                    {totalNotifs > 9 ? '9+' : totalNotifs}
                  </span>
                )}
              </button>

              {notifOpen && (
                <div className="absolute right-0 mt-2 w-72 bg-white rounded-lg shadow-lg border border-slate-200 py-2 z-50">
                  <div className="px-4 py-2 border-b border-slate-100 flex items-center justify-between">
                    <span className="text-xs font-semibold uppercase tracking-wide text-slate-500">
                      Admin Alerts
                    </span>
                    <span className="badge badge-info">{totalNotifs} active</span>
                  </div>
                  <div className="divide-y divide-slate-100">
                    <Link
                      to="/admin/routes/requests"
                      onClick={() => setNotifOpen(false)}
                      className="flex items-center justify-between px-4 py-2.5 text-sm hover:bg-slate-50"
                    >
                      <span className="text-slate-700">Pending Route Requests</span>
                      <span className={`badge ${badges.routeRequests > 0 ? 'badge-warning' : 'badge-neutral'}`}>
                        {badges.routeRequests}
                      </span>
                    </Link>
                    <Link
                      to="/admin/whatsapp"
                      onClick={() => setNotifOpen(false)}
                      className="flex items-center justify-between px-4 py-2.5 text-sm hover:bg-slate-50"
                    >
                      <span className="text-slate-700">Failed WhatsApp Deliveries</span>
                      <span className={`badge ${badges.whatsappFailed > 0 ? 'badge-danger' : 'badge-neutral'}`}>
                        {badges.whatsappFailed}
                      </span>
                    </Link>
                    <Link
                      to="/admin/bookings/refunds"
                      onClick={() => setNotifOpen(false)}
                      className="flex items-center justify-between px-4 py-2.5 text-sm hover:bg-slate-50"
                    >
                      <span className="text-slate-700">Pending Refunds</span>
                      <span className={`badge ${badges.pendingRefunds > 0 ? 'badge-warning' : 'badge-neutral'}`}>
                        {badges.pendingRefunds}
                      </span>
                    </Link>
                  </div>
                </div>
              )}
            </div>

            {/* Profile & Logout */}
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
                  <div className="text-xs font-semibold text-charcoal">{user?.fullName || 'Administrator'}</div>
                  <div className="text-[10px] text-slate-400 uppercase">{user?.role || 'ADMIN'}</div>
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
                    to="/admin/profile"
                    onClick={() => setProfileOpen(false)}
                    className="block px-4 py-2 text-sm text-slate-700 hover:bg-slate-50"
                  >
                    Profile &amp; SMTP Audit
                  </Link>
                  <Link
                    to="/admin/temporal"
                    onClick={() => setProfileOpen(false)}
                    className="block px-4 py-2 text-sm text-slate-700 hover:bg-slate-50"
                  >
                    TRBAC &amp; Audit Logs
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
