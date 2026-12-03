import React from 'react';

export function TermsPage() {
  return (
    <div className="max-w-3xl mx-auto px-4 py-12">
      <h1 className="page-title mb-2">Terms and Conditions</h1>
      <p className="text-xs text-slate-400 mb-8">Last updated: November 25, 2026</p>

      <div className="card p-8 space-y-6 text-sm text-slate-600 leading-relaxed">
        <section>
          <h2 className="text-base font-semibold text-charcoal mb-2">1. Reservations & Seat Allocation</h2>
          <p>
            All bus reservations are subject to seat availability at the time of confirmation.
            Seats are allocated atomically to prevent double-booking. A valid PNR and e-ticket are
            issued upon booking creation.
          </p>
        </section>

        <section>
          <h2 className="text-base font-semibold text-charcoal mb-2">2. Fares & Taxes</h2>
          <p>
            Displayed total fares include the base ticket price plus applicable 5% GST.
            Payment methods supported include Cash at counter, UPI, Card, and NetBanking.
          </p>
        </section>

        <section>
          <h2 className="text-base font-semibold text-charcoal mb-2">3. Cancellation & Refund Policy</h2>
          <p>
            Bookings may be cancelled prior to the departure cutoff window (2 hours before scheduled
            departure under standard policy). Standard cancellations receive a 90% refund of the
            fare paid. Cancellations are not permitted within the cutoff window unless authorized
            by an administrator.
          </p>
        </section>

        <section>
          <h2 className="text-base font-semibold text-charcoal mb-2">4. Boarding & Conduct</h2>
          <p>
            Passengers must carry their PNR or printed/digital e-ticket along with valid government
            identification during boarding. Bookings close 30 minutes prior to scheduled departure.
          </p>
        </section>

        <section>
          <h2 className="text-base font-semibold text-charcoal mb-2">5. Service Availability</h2>
          <p>
            Aeroline Travels reserves the right to modify schedules or reassign buses in the event
            of operational necessity.
          </p>
        </section>
      </div>
    </div>
  );
}
