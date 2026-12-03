import React, { useEffect, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { busApi } from '../services/api';
import { Bus } from '../types';
import {
  Search, MapPin, Clock, Shield, Ticket, ArrowRight,
  CheckCircle2, CreditCard, Phone, Mail, Bus as BusIcon
} from 'lucide-react';

const BUS_CATEGORIES = [
  { name: 'AC Sleeper', desc: 'Climate-controlled overnight sleeper berths for long-distance intercity travel.' },
  { name: 'AC Seater', desc: 'Air-conditioned pushback seating for comfortable daytime routes.' },
  { name: 'Non-AC Seater', desc: 'Economical ventilated seating for frequent regional connections.' },
  { name: 'Volvo Multi-Axle', desc: 'High-stability multi-axle coaches with wide legroom and suspension.' },
  { name: 'Luxury Sleeper', desc: 'Premium private berths with reading lamps and charging ports.' },
];

export function LandingPage() {
  const navigate = useNavigate();
  const [routes, setRoutes] = useState<Bus[]>([]);
  const [pnrInput, setPnrInput] = useState('');

  useEffect(() => {
    busApi.search()
      .then(res => setRoutes((res.data as Bus[]).slice(0, 6)))
      .catch(() => {});
  }, []);

  const handleQuickPnr = (e: React.FormEvent) => {
    e.preventDefault();
    if (!pnrInput.trim()) return;
    navigate(`/pnr?code=${encodeURIComponent(pnrInput.trim())}`);
  };

  return (
    <div>
      {/* Hero */}
      <section className="bg-navy py-16 md:py-24 px-4">
        <div className="max-w-5xl mx-auto text-center">
          <p className="text-accent text-xs font-semibold uppercase tracking-widest mb-3">
            Aeroline Travels · Intercity Bus Reservation
          </p>
          <h1 className="text-3xl sm:text-4xl md:text-5xl font-bold text-white mb-5 leading-tight">
            Book Intercity Bus Tickets With Confidence
          </h1>
          <p className="text-slate-300 text-base md:text-lg mb-10 max-w-2xl mx-auto">
            Search live routes, choose your exact seat, and receive instant PDF e-tickets
            with WhatsApp and email confirmation.
          </p>

          {/* Quick Search */}
          <div className="bg-white rounded-lg p-5 sm:p-6 shadow-xl max-w-3xl mx-auto text-left">
            <SearchForm />
          </div>

          {/* Quick Links */}
          <div className="mt-8 flex flex-wrap items-center justify-center gap-4 text-sm">
            <Link to="/login" className="text-white hover:text-accent underline underline-offset-4 font-medium">
              Customer / Operator / Admin Login
            </Link>
            <span className="text-slate-500">·</span>
            <Link to="/register" className="text-slate-300 hover:text-white underline underline-offset-4">
              Register Passenger Account
            </Link>
            <span className="text-slate-500">·</span>
            <Link to="/pnr" className="text-slate-300 hover:text-white underline underline-offset-4">
              Verify PNR Status
            </Link>
          </div>
        </div>
      </section>

      {/* Popular Routes (from live backend buses) */}
      {routes.length > 0 && (
        <section className="py-14 px-4 bg-offwhite border-b border-slate-100">
          <div className="max-w-6xl mx-auto">
            <div className="flex items-center justify-between mb-8">
              <div>
                <h2 className="text-2xl font-bold text-charcoal">Available Routes</h2>
                <p className="text-sm text-slate-500 mt-1">Select a route to view schedules and seat availability</p>
              </div>
              <Link to="/search" className="text-sm font-medium text-accent hover:underline inline-flex items-center gap-1">
                View All <ArrowRight className="w-4 h-4" />
              </Link>
            </div>
            <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 gap-4">
              {routes.map(bus => (
                <Link
                  key={bus.busId}
                  to={`/search?from=${encodeURIComponent(bus.source)}&to=${encodeURIComponent(bus.destination)}`}
                  className="card p-5 hover:border-accent/50 transition-colors block"
                >
                  <div className="flex items-center justify-between mb-2">
                    <span className="text-xs font-semibold text-accent uppercase">{bus.busType}</span>
                    <span className="text-sm font-bold text-navy">₹{bus.fare.toFixed(0)}</span>
                  </div>
                  <div className="flex items-center gap-2 font-bold text-charcoal text-lg">
                    <span>{bus.source}</span>
                    <ArrowRight className="w-4 h-4 text-slate-400" />
                    <span>{bus.destination}</span>
                  </div>
                  <p className="text-xs text-slate-500 mt-2">
                    {bus.busName} · {bus.depTime} – {bus.arrTime}
                  </p>
                </Link>
              ))}
            </div>
          </div>
        </section>
      )}

      {/* How Booking Works */}
      <section className="py-16 px-4 bg-white">
        <div className="max-w-6xl mx-auto">
          <h2 className="text-2xl font-bold text-charcoal text-center mb-10">
            How Booking Works
          </h2>
          <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-6">
            <StepCard num="1" icon={<Search className="w-5 h-5 text-accent" />} title="Search Route" desc="Enter your departure city, destination, and travel date up to 60 days in advance." />
            <StepCard num="2" icon={<BusIcon className="w-5 h-5 text-accent" />} title="Select Seats" desc="Pick available seats from the live seat map with thread-safe reservation locking." />
            <StepCard num="3" icon={<CreditCard className="w-5 h-5 text-accent" />} title="Complete Payment" desc="Pay via UPI, Credit/Debit Card, Net Banking, or Station Cash with clear 5% GST billing." />
            <StepCard num="4" icon={<CheckCircle2 className="w-5 h-5 text-accent" />} title="Get E-Ticket" desc="Receive your unique 10-character PNR, downloadable PDF ticket, and WhatsApp/Email confirmation." />
          </div>
        </div>
      </section>

      {/* Bus Categories */}
      <section className="py-14 px-4 bg-offwhite border-y border-slate-100">
        <div className="max-w-6xl mx-auto">
          <h2 className="text-2xl font-bold text-charcoal text-center mb-8">
            Fleet &amp; Bus Categories
          </h2>
          <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-5 gap-4">
            {BUS_CATEGORIES.map(cat => (
              <div key={cat.name} className="card p-5">
                <h3 className="font-semibold text-navy text-sm mb-2">{cat.name}</h3>
                <p className="text-xs text-slate-500 leading-relaxed">{cat.desc}</p>
              </div>
            ))}
          </div>
        </div>
      </section>

      {/* PNR Verification & About / System Features */}
      <section id="about" className="py-16 px-4 bg-white">
        <div className="max-w-6xl mx-auto grid grid-cols-1 lg:grid-cols-2 gap-10 items-start">
          <div>
            <h2 className="text-2xl font-bold text-charcoal mb-4">
              Built for Secure, Reliable Travel
            </h2>
            <p className="text-sm text-slate-600 mb-6 leading-relaxed">
              Aeroline Travels combines transaction-safe seat allocation, role-based access control for
              passengers, booking operators, and administrators, and transparent tiered refund policies.
            </p>
            <div className="space-y-4">
              <div className="flex gap-3">
                <Shield className="w-5 h-5 text-accent shrink-0 mt-0.5" />
                <div>
                  <h3 className="font-semibold text-sm text-charcoal">PBKDF2 Security &amp; Audit Trails</h3>
                  <p className="text-xs text-slate-500">310,000-iteration PBKDF2-HMAC-SHA256 password hashing, account lockout protection, and OTP password recovery.</p>
                </div>
              </div>
              <div className="flex gap-3">
                <Clock className="w-5 h-5 text-accent shrink-0 mt-0.5" />
                <div>
                  <h3 className="font-semibold text-sm text-charcoal">Transparent Cutoff &amp; Refund Rules</h3>
                  <p className="text-xs text-slate-500">Bookings open up to 60 days ahead (close 30 mins pre-departure). Tiered cancellation refunds: 90% (&gt;24h), 75% (12–24h), 50% (2–12h).</p>
                </div>
              </div>
            </div>
          </div>

          {/* Quick PNR Verification Card */}
          <div className="card p-6 bg-offwhite">
            <div className="flex items-center gap-2 mb-3">
              <Ticket className="w-5 h-5 text-navy" />
              <h3 className="text-lg font-bold text-charcoal">Quick PNR Verification</h3>
            </div>
            <p className="text-xs text-slate-500 mb-4">
              Check live booking status, seat numbers, and journey schedule using your PNR code.
            </p>
            <form onSubmit={handleQuickPnr} className="flex flex-col sm:flex-row gap-3">
              <input
                type="text"
                className="input-field flex-1"
                placeholder="Enter PNR (e.g. PNR-20261124-49755)"
                value={pnrInput}
                onChange={e => setPnrInput(e.target.value)}
                aria-label="PNR code"
              />
              <button type="submit" className="btn-primary whitespace-nowrap">
                Verify Ticket
              </button>
            </form>
            <div className="mt-6 pt-4 border-t border-slate-200 flex flex-wrap gap-6 text-xs text-slate-600">
              <span className="inline-flex items-center gap-1.5"><Phone className="w-3.5 h-3.5 text-accent" /> Support Desk: +91 20 2555 0100</span>
              <span className="inline-flex items-center gap-1.5"><Mail className="w-3.5 h-3.5 text-accent" /> support@aeroline.com</span>
            </div>
          </div>
        </div>
      </section>

      {/* CTA */}
      <section className="py-14 bg-navy px-4">
        <div className="max-w-2xl mx-auto text-center">
          <h2 className="text-2xl font-bold text-white mb-3">Ready to travel?</h2>
          <p className="text-slate-300 text-sm mb-6">Create a passenger account to book seats, reschedule trips, earn loyalty points, and download PDF tickets.</p>
          <div className="flex flex-col sm:flex-row gap-3 justify-center">
            <Link to="/register" className="btn-primary">Register Passenger Account</Link>
            <Link to="/login" className="bg-white text-navy hover:bg-slate-100 font-medium px-5 py-2.5 rounded-md text-sm transition-colors">
              Sign In to Portal
            </Link>
          </div>
        </div>
      </section>
    </div>
  );
}

function SearchForm() {
  const [from, setFrom] = React.useState('');
  const [to, setTo]     = React.useState('');
  const [date, setDate] = React.useState('');
  const navigate = useNavigate();

  const today = new Date().toISOString().split('T')[0];
  const maxDateObj = new Date();
  maxDateObj.setDate(maxDateObj.getDate() + 60);
  const maxDate = maxDateObj.toISOString().split('T')[0];

  return (
    <form
      onSubmit={(e) => {
        e.preventDefault();
        const params = new URLSearchParams();
        if (from) params.set('from', from);
        if (to)   params.set('to', to);
        if (date) params.set('date', date);
        navigate(`/search?${params.toString()}`);
      }}
      className="flex flex-col md:flex-row gap-3"
    >
      <div className="flex-1">
        <label htmlFor="landing-from" className="label">From</label>
        <div className="relative">
          <MapPin className="absolute left-3 top-1/2 -translate-y-1/2 w-4 h-4 text-slate-400" />
          <input
            id="landing-from"
            name="from"
            className="input-field pl-9"
            placeholder="Departure city"
            value={from}
            onChange={e => setFrom(e.target.value)}
          />
        </div>
      </div>
      <div className="flex-1">
        <label htmlFor="landing-to" className="label">To</label>
        <div className="relative">
          <MapPin className="absolute left-3 top-1/2 -translate-y-1/2 w-4 h-4 text-slate-400" />
          <input
            id="landing-to"
            name="to"
            className="input-field pl-9"
            placeholder="Destination city"
            value={to}
            onChange={e => setTo(e.target.value)}
          />
        </div>
      </div>
      <div className="flex-1">
        <label htmlFor="landing-date" className="label">Journey Date</label>
        <input
          id="landing-date"
          name="date"
          type="date"
          className="input-field"
          min={today}
          max={maxDate}
          value={date}
          onChange={e => setDate(e.target.value)}
        />
      </div>
      <div className="flex items-end">
        <button type="submit" className="btn-primary w-full md:w-auto flex items-center justify-center gap-2">
          <Search className="w-4 h-4" /> Search
        </button>
      </div>
    </form>
  );
}

function StepCard({ num, icon, title, desc }: { num: string; icon: React.ReactNode; title: string; desc: string }) {
  return (
    <div className="card p-5">
      <div className="flex items-center justify-between mb-3">
        <div className="p-2 bg-offwhite rounded-lg">{icon}</div>
        <span className="text-xs font-bold text-slate-400">STEP {num}</span>
      </div>
      <h3 className="font-semibold text-charcoal text-base mb-1.5">{title}</h3>
      <p className="text-slate-500 text-xs leading-relaxed">{desc}</p>
    </div>
  );
}
