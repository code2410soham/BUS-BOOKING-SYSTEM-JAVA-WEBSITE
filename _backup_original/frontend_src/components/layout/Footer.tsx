import React from 'react';
import { Link } from 'react-router-dom';
import { Bus } from 'lucide-react';

export function Footer() {
  return (
    <footer className="bg-navy border-t border-navy-light mt-auto">
      <div className="max-w-7xl mx-auto px-4 sm:px-6 lg:px-8 py-10">
        <div className="grid grid-cols-1 md:grid-cols-4 gap-8">
          {/* Brand */}
          <div className="col-span-1 md:col-span-2">
            <div className="flex items-center gap-2 mb-3">
              <div className="p-1.5 bg-accent rounded">
                <Bus className="w-4 h-4 text-white" />
              </div>
              <span className="text-white font-semibold">Aeroline Travels</span>
            </div>
            <p className="text-slate-400 text-sm leading-relaxed max-w-xs">
              Professional bus reservation services. Book seats, track your PNR,
              and manage your journeys with ease.
            </p>
          </div>

          {/* Links */}
          <div>
            <h4 className="text-white text-sm font-semibold mb-3 uppercase tracking-wide">Services</h4>
            <ul className="space-y-2">
              <li><Link to="/search"  className="text-slate-400 hover:text-white text-sm transition-colors">Search Buses</Link></li>
              <li><Link to="/pnr"     className="text-slate-400 hover:text-white text-sm transition-colors">PNR Status</Link></li>
              <li><Link to="/contact" className="text-slate-400 hover:text-white text-sm transition-colors">Contact Us</Link></li>
            </ul>
          </div>

          <div>
            <h4 className="text-white text-sm font-semibold mb-3 uppercase tracking-wide">Legal</h4>
            <ul className="space-y-2">
              <li><Link to="/privacy" className="text-slate-400 hover:text-white text-sm transition-colors">Privacy Policy</Link></li>
              <li><Link to="/terms"   className="text-slate-400 hover:text-white text-sm transition-colors">Terms & Conditions</Link></li>
            </ul>
          </div>
        </div>

        <div className="border-t border-navy-light mt-8 pt-6 flex flex-col sm:flex-row items-center justify-between gap-3">
          <p className="text-slate-500 text-xs">
            © {new Date().getFullYear()} Aeroline Travels. All rights reserved.
          </p>
          <p className="text-slate-600 text-xs">
            Bus Reservation Management System
          </p>
        </div>
      </div>
    </footer>
  );
}
