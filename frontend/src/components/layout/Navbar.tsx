import React, { useState, useEffect, useRef } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { useAuthStore } from '../../stores/authStore';
import { authApi } from '../../services/api';
import { Bus, Menu, X, User, LogOut, ChevronDown } from 'lucide-react';

export function Navbar() {
  const { isAuthenticated, user, clearAuth } = useAuthStore();
  const navigate = useNavigate();
  const [mobileOpen, setMobileOpen] = useState(false);
  const [dropdownOpen, setDropdownOpen] = useState(false);
  const dropdownRef = useRef<HTMLDivElement>(null);

  useEffect(() => {
    const handleClickOutside = (e: MouseEvent) => {
      if (dropdownRef.current && !dropdownRef.current.contains(e.target as Node)) {
        setDropdownOpen(false);
      }
    };
    document.addEventListener('mousedown', handleClickOutside);
    return () => document.removeEventListener('mousedown', handleClickOutside);
  }, []);

  const handleLogout = () => {
    authApi.logout().catch(() => {});
    clearAuth();
    setDropdownOpen(false);
    navigate('/');
  };

  const getDashboardPath = () => {
    if (!user) return '/';
    if (user.role === 'ADMIN') return '/admin';
    if (user.role === 'OPERATOR') return '/operator';
    return '/dashboard';
  };

  return (
    <nav className="bg-navy border-b border-navy-light sticky top-0 z-50">
      <div className="max-w-7xl mx-auto px-4 sm:px-6 lg:px-8">
        <div className="flex items-center justify-between h-16">
          {/* Logo */}
          <Link to="/" className="flex items-center gap-2 group">
            <div className="p-1.5 bg-accent rounded">
              <Bus className="w-5 h-5 text-white" />
            </div>
            <span className="text-white font-semibold text-lg tracking-wide">
              Aeroline <span className="text-accent font-light">Travels</span>
            </span>
          </Link>

          {/* Desktop nav */}
          <div className="hidden md:flex items-center gap-6">
            <Link to="/" className="text-slate-300 hover:text-white text-sm font-medium transition-colors">
              Home
            </Link>
            <Link to="/search" className="text-slate-300 hover:text-white text-sm font-medium transition-colors">
              Search Buses
            </Link>
            <Link to={isAuthenticated ? getDashboardPath() : '/login'} className="text-slate-300 hover:text-white text-sm font-medium transition-colors">
              My Bookings
            </Link>
            <a href="/#about" className="text-slate-300 hover:text-white text-sm font-medium transition-colors">
              About
            </a>
            <Link to="/pnr" className="text-slate-300 hover:text-white text-sm font-medium transition-colors">
              PNR Status
            </Link>
            <Link to="/contact" className="text-slate-300 hover:text-white text-sm font-medium transition-colors">
              Contact
            </Link>

            {isAuthenticated && user ? (
              <div className="flex items-center gap-4">
                <div className="relative" ref={dropdownRef}>
                  <button
                    type="button"
                    aria-expanded={dropdownOpen}
                    aria-haspopup="menu"
                    onClick={() => setDropdownOpen(prev => !prev)}
                    className="flex items-center gap-2 text-slate-300 hover:text-white text-sm font-medium transition-colors px-2 py-1 rounded hover:bg-navy-light"
                  >
                    <User className="w-4 h-4" />
                    <span>{user.fullName.split(' ')[0]}</span>
                    <ChevronDown className="w-3 h-3" />
                  </button>
                  {dropdownOpen && (
                    <div role="menu" className="absolute right-0 mt-2 w-52 bg-white rounded-lg shadow-lg border border-slate-100 py-1 z-50">
                      <div className="px-4 py-2 border-b border-slate-100">
                        <p className="text-xs text-slate-500 uppercase tracking-wide">{user.role}</p>
                        <p className="text-sm font-medium text-slate-800 truncate">{user.fullName}</p>
                      </div>
                      <Link
                        to={getDashboardPath()}
                        role="menuitem"
                        className="block px-4 py-2 text-sm text-slate-700 hover:bg-slate-50"
                        onClick={() => setDropdownOpen(false)}
                      >
                        Dashboard
                      </Link>
                      {user.role === 'CUSTOMER' && (
                        <>
                          <Link to="/dashboard/bookings" role="menuitem" className="block px-4 py-2 text-sm text-slate-700 hover:bg-slate-50" onClick={() => setDropdownOpen(false)}>
                            My Bookings
                          </Link>
                          <Link to="/dashboard/profile" role="menuitem" className="block px-4 py-2 text-sm text-slate-700 hover:bg-slate-50" onClick={() => setDropdownOpen(false)}>
                            Profile
                          </Link>
                        </>
                      )}
                      <button
                        type="button"
                        role="menuitem"
                        onClick={handleLogout}
                        className="w-full text-left px-4 py-2 text-sm text-red-600 hover:bg-red-50 flex items-center gap-2 border-t border-slate-100 mt-1"
                      >
                        <LogOut className="w-3 h-3" />
                        Sign Out
                      </button>
                    </div>
                  )}
                </div>
                <button
                  type="button"
                  onClick={handleLogout}
                  className="text-xs text-slate-300 hover:text-white border border-navy-light hover:border-slate-400 px-3 py-1 rounded flex items-center gap-1.5 transition-colors"
                >
                  <LogOut className="w-3.5 h-3.5" />
                  Sign Out
                </button>
              </div>
            ) : (
              <div className="flex items-center gap-3">
                <Link to="/login" className="text-sm text-slate-300 hover:text-white font-medium transition-colors">
                  Sign In
                </Link>
                <Link
                  to="/register"
                  className="text-sm bg-accent hover:bg-accent-dark text-white px-4 py-1.5 rounded font-medium transition-colors"
                >
                  Register
                </Link>
              </div>
            )}
          </div>

          {/* Mobile toggle */}
          <button
            className="md:hidden text-slate-300 hover:text-white"
            onClick={() => setMobileOpen(!mobileOpen)}
          >
            {mobileOpen ? <X className="w-5 h-5" /> : <Menu className="w-5 h-5" />}
          </button>
        </div>

        {/* Mobile menu */}
        {mobileOpen && (
          <div className="md:hidden border-t border-navy-light pb-4 pt-2">
            <div className="flex flex-col gap-2">
              <Link to="/search"  className="text-slate-300 hover:text-white px-2 py-2 text-sm" onClick={() => setMobileOpen(false)}>Search Buses</Link>
              <Link to="/pnr"     className="text-slate-300 hover:text-white px-2 py-2 text-sm" onClick={() => setMobileOpen(false)}>PNR Status</Link>
              <Link to="/contact" className="text-slate-300 hover:text-white px-2 py-2 text-sm" onClick={() => setMobileOpen(false)}>Contact</Link>
              {isAuthenticated ? (
                <>
                  <Link to={getDashboardPath()} className="text-slate-300 hover:text-white px-2 py-2 text-sm" onClick={() => setMobileOpen(false)}>Dashboard</Link>
                  <button onClick={handleLogout} className="text-left text-red-400 px-2 py-2 text-sm">Sign Out</button>
                </>
              ) : (
                <>
                  <Link to="/login"    className="text-slate-300 hover:text-white px-2 py-2 text-sm" onClick={() => setMobileOpen(false)}>Sign In</Link>
                  <Link to="/register" className="text-slate-300 hover:text-white px-2 py-2 text-sm" onClick={() => setMobileOpen(false)}>Register</Link>
                </>
              )}
            </div>
          </div>
        )}
      </div>
    </nav>
  );
}
