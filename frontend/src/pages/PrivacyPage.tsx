import React from 'react';

export function PrivacyPage() {
  return (
    <div className="max-w-3xl mx-auto px-4 py-12">
      <h1 className="page-title mb-2">Privacy Policy</h1>
      <p className="text-xs text-slate-400 mb-8">Last updated: November 25, 2026</p>

      <div className="card p-8 space-y-6 text-sm text-slate-600 leading-relaxed">
        <section>
          <h2 className="text-base font-semibold text-charcoal mb-2">1. Information We Collect</h2>
          <p>
            Aeroline Travels collects only the information necessary to process bus seat reservations,
            generate electronic boarding passes, and deliver booking confirmations. This includes your
            full name, username, phone number, email address, and passenger manifest details (name, age, gender).
          </p>
        </section>

        <section>
          <h2 className="text-base font-semibold text-charcoal mb-2">2. Authentication & Security</h2>
          <p>
            Passwords are hashed using PBKDF2WithHmacSHA256 with per-user random salts (310,000 iterations).
            Account lockout protections are enforced after consecutive failed sign-in attempts.
            API sessions use signed JSON Web Tokens (JWT) and role-based access control.
          </p>
        </section>

        <section>
          <h2 className="text-base font-semibold text-charcoal mb-2">3. WhatsApp Ticket Delivery</h2>
          <p>
            When authorized by an operator or upon booking confirmation, your registered phone number
            is used solely to transmit your PNR, journey details, and boarding pass confirmation via
            our authorized local WhatsApp Desktop dispatch agent. We do not sell or share phone numbers
            with third-party marketers.
          </p>
        </section>

        <section>
          <h2 className="text-base font-semibold text-charcoal mb-2">4. Data Retention & Access</h2>
          <p>
            Booking, payment, and cancellation records are retained for operational auditing and passenger
            support. You may view and update your profile details at any time from your Passenger Dashboard.
          </p>
        </section>

        <section>
          <h2 className="text-base font-semibold text-charcoal mb-2">5. Contact</h2>
          <p>
            For privacy inquiries or data correction requests, contact our operations desk at{' '}
            <span className="font-medium text-charcoal">ops@aeroline.com</span>.
          </p>
        </section>
      </div>
    </div>
  );
}
