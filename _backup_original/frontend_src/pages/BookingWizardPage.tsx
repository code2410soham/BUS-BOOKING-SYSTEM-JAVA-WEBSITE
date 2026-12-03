import React, { useState, useEffect } from 'react';
import { useParams, useSearchParams, useNavigate, Link } from 'react-router-dom';
import { busApi, bookingApi } from '../services/api';
import { Bus, SeatAvailability, Passenger } from '../types';
import { useAuthStore } from '../stores/authStore';
import { Check, ChevronRight, ArrowRight } from 'lucide-react';

type Step = 'seats' | 'passengers' | 'payment' | 'review';
const STEPS: Step[] = ['seats', 'passengers', 'payment', 'review'];
const STEP_LABELS = ['Select Seats', 'Passenger Details', 'Payment', 'Review & Confirm'];

export function BookingWizardPage() {
  const { busId }     = useParams();
  const [searchParams]= useSearchParams();
  const navigate      = useNavigate();
  const { user }      = useAuthStore();

  const [currentStep, setCurrentStep] = useState<Step>('seats');
  const [bus, setBus]   = useState<Bus | null>(null);
  const [seats, setSeats] = useState<SeatAvailability | null>(null);
  const [date, setDate] = useState(searchParams.get('date') || '');
  const [selectedSeats, setSelectedSeats] = useState<number[]>([]);
  const [passengers, setPassengers]       = useState<Passenger[]>([]);
  const [paymentMethod, setPaymentMethod] = useState('CASH');
  const [loading, setLoading] = useState(false);
  const [error, setError]     = useState('');

  const today = new Date().toISOString().split('T')[0];

  useEffect(() => {
    if (!busId) return;
    busApi.getOne(busId).then(r => setBus(r.data)).catch(() => navigate('/search'));
  }, [busId]);

  useEffect(() => {
    if (!busId || !date) return;
    busApi.getSeats(busId, date).then(r => setSeats(r.data)).catch(() => setSeats(null));
  }, [busId, date]);

  // Sync passenger slots with seat count
  useEffect(() => {
    setPassengers(prev => {
      const updated = [...prev];
      while (updated.length < selectedSeats.length)
        updated.push({ name: '', age: 0, gender: 'O' });
      while (updated.length > selectedSeats.length)
        updated.pop();
      return updated;
    });
  }, [selectedSeats.length]);

  const totalFare = bus ? (bus.fare * selectedSeats.length * 1.05) : 0;

  const stepIndex = STEPS.indexOf(currentStep);

  const goNext = () => setCurrentStep(STEPS[stepIndex + 1]);
  const goPrev = () => setCurrentStep(STEPS[stepIndex - 1]);

  const handleSeatToggle = (seat: number, occupied: boolean) => {
    if (occupied) return;
    setSelectedSeats(prev =>
      prev.includes(seat) ? prev.filter(s => s !== seat) : [...prev, seat]
    );
  };

  const handleSubmit = async () => {
    setLoading(true);
    setError('');
    try {
      const res = await bookingApi.create({
        busId, date, seatNumbers: selectedSeats,
        passengers: passengers.map(p => ({ name: p.name, age: p.age, gender: p.gender })),
        paymentMethod,
      });
      navigate(`/booking/confirm/${res.data.bookingId}`);
    } catch (err: any) {
      setError(err.response?.data?.error || 'Booking failed. Please try again.');
      setCurrentStep('seats');
    } finally {
      setLoading(false);
    }
  };

  if (!bus) return <div className="text-center py-24 text-slate-400">Loading…</div>;

  return (
    <div className="max-w-3xl mx-auto px-4 py-10">
      <div className="mb-6">
        <Link to={`/buses/${busId}`} className="text-sm text-slate-400 hover:text-accent">← Bus Details</Link>
      </div>

      {/* Journey Summary */}
      <div className="card p-4 mb-6">
        <div className="flex items-center gap-4 text-sm">
          <div>
            <div className="font-semibold text-charcoal">{bus.source}</div>
            <div className="text-slate-400">{bus.depTime}</div>
          </div>
          <ArrowRight className="w-4 h-4 text-slate-300" />
          <div>
            <div className="font-semibold text-charcoal">{bus.destination}</div>
            <div className="text-slate-400">{bus.arrTime}</div>
          </div>
          <div className="ml-auto text-right">
            <div className="font-bold text-charcoal">{bus.busName}</div>
            <div className="text-slate-400 text-xs">{bus.busType}</div>
          </div>
        </div>
      </div>

      {/* Progress Steps */}
      <div className="flex items-center mb-8 gap-0">
        {STEPS.map((step, i) => (
          <React.Fragment key={step}>
            <div className="flex flex-col items-center">
              <div className={`w-8 h-8 rounded-full flex items-center justify-center text-sm font-semibold
                ${i < stepIndex ? 'bg-accent text-white' : i === stepIndex ? 'bg-navy text-white' : 'bg-slate-200 text-slate-400'}`}>
                {i < stepIndex ? <Check className="w-4 h-4" /> : i + 1}
              </div>
              <div className="text-xs mt-1 text-slate-500 hidden sm:block">{STEP_LABELS[i]}</div>
            </div>
            {i < STEPS.length - 1 && (
              <div className={`flex-1 h-0.5 mx-1 ${i < stepIndex ? 'bg-accent' : 'bg-slate-200'}`} />
            )}
          </React.Fragment>
        ))}
      </div>

      {/* Step Content */}
      <div className="card p-6">
        {currentStep === 'seats' && (
          <SeatStep
            bus={bus} date={date} seats={seats}
            selectedSeats={selectedSeats} today={today}
            onDateChange={setDate} onSeatToggle={handleSeatToggle}
            onNext={() => { if (selectedSeats.length > 0 && date) goNext(); }}
            error={!date ? 'Please select a journey date.' : selectedSeats.length === 0 ? 'Please select at least one seat.' : ''}
          />
        )}
        {currentStep === 'passengers' && (
          <PassengerStep
            selectedSeats={selectedSeats} passengers={passengers}
            setPassengers={setPassengers}
            onNext={() => { if (passengers.every(p => p.name.trim() && p.age > 0)) goNext(); }}
            onPrev={goPrev}
          />
        )}
        {currentStep === 'payment' && (
          <PaymentStep
            paymentMethod={paymentMethod} setPaymentMethod={setPaymentMethod}
            onNext={goNext} onPrev={goPrev}
          />
        )}
        {currentStep === 'review' && (
          <ReviewStep
            bus={bus} date={date} selectedSeats={selectedSeats}
            passengers={passengers} paymentMethod={paymentMethod}
            totalFare={totalFare} loading={loading} error={error}
            onConfirm={handleSubmit} onPrev={goPrev}
          />
        )}
      </div>
    </div>
  );
}

// ── Sub-components ──────────────────────────────────────────────────────

function SeatStep({ bus, date, seats, selectedSeats, today, onDateChange, onSeatToggle, onNext, error }: any) {
  const occupiedSet = new Set(seats?.occupied || []);
  const rows = Math.ceil(bus.totalSeats / 4);
  const seatRows = Array.from({ length: rows }, (_, r) =>
    [r*4+1, r*4+2, null, r*4+3, r*4+4].filter(s => s === null || (s as number) <= bus.totalSeats)
  );

  return (
    <div>
      <h2 className="section-title mb-4">Select Seats</h2>
      <div className="mb-5">
        <label className="label">Journey Date *</label>
        <input type="date" className="input-field max-w-xs" min={today} value={date} onChange={e => onDateChange(e.target.value)} />
      </div>
      {date && (
        <>
          <div className="flex items-center gap-6 mb-4 text-xs text-slate-500">
            <div className="flex items-center gap-1.5"><div className="w-5 h-5 rounded bg-white border border-slate-300" /> Available</div>
            <div className="flex items-center gap-1.5"><div className="w-5 h-5 rounded bg-accent/20 border border-accent/40" /> Selected</div>
            <div className="flex items-center gap-1.5"><div className="w-5 h-5 rounded bg-red-100 border border-red-200" /> Occupied</div>
          </div>
          <div className="bg-slate-50 rounded p-4 inline-block mb-5">
            {seatRows.map((row, ri) => (
              <div key={ri} className="flex gap-1.5 items-center mb-1.5">
                <span className="text-xs text-slate-400 w-5 text-right">{ri+1}</span>
                {row.map((seat, si) => seat === null
                  ? <div key={si} className="w-9" />
                  : (
                    <button
                      key={si}
                      type="button"
                      disabled={occupiedSet.has(seat as number)}
                      onClick={() => onSeatToggle(seat, occupiedSet.has(seat as number))}
                      className={`w-9 h-9 rounded text-xs font-medium border transition-colors
                        ${occupiedSet.has(seat as number) ? 'bg-red-100 border-red-200 text-red-400 cursor-not-allowed'
                          : selectedSeats.includes(seat) ? 'bg-accent border-accent text-white'
                          : 'bg-white border-slate-300 text-slate-600 hover:border-accent hover:bg-accent/5'}`}
                    >
                      {seat}
                    </button>
                  )
                )}
              </div>
            ))}
          </div>
          <div className="text-sm text-slate-500 mb-4">
            {selectedSeats.length} seat(s) selected: {selectedSeats.sort((a: number, b: number) => a - b).join(', ') || 'None'}
            {selectedSeats.length > 0 && (
              <span className="ml-3 font-semibold text-charcoal">
                Fare: ₹{(bus.fare * selectedSeats.length * 1.05).toFixed(2)} (incl. 5% GST)
              </span>
            )}
          </div>
        </>
      )}
      {error && <p className="text-red-600 text-sm mb-3">{error}</p>}
      <button className="btn-primary" onClick={onNext} disabled={!date || selectedSeats.length === 0}>
        Continue to Passenger Details <ChevronRight className="w-4 h-4 inline" />
      </button>
    </div>
  );
}

function PassengerStep({ selectedSeats, passengers, setPassengers, onNext, onPrev }: any) {
  const update = (i: number, field: keyof Passenger, value: any) => {
    const updated = [...passengers];
    updated[i] = { ...updated[i], [field]: value };
    setPassengers(updated);
  };
  const isValid = passengers.every((p: Passenger) => p.name.trim().length > 1 && p.age > 0 && p.age < 120);

  return (
    <div>
      <h2 className="section-title mb-4">Passenger Details</h2>
      <div className="space-y-5">
        {selectedSeats.map((seat: number, i: number) => (
          <div key={i} className="border border-slate-100 rounded p-4">
            <div className="text-xs font-semibold text-slate-500 mb-3 uppercase tracking-wide">
              Seat {seat} – Passenger {i + 1}
            </div>
            <div className="grid grid-cols-1 sm:grid-cols-3 gap-3">
              <div className="sm:col-span-1">
                <label className="label">Full Name *</label>
                <input className="input-field" value={passengers[i]?.name || ''} onChange={e => update(i, 'name', e.target.value)} placeholder="As per ID" />
              </div>
              <div>
                <label className="label">Age *</label>
                <input type="number" className="input-field" value={passengers[i]?.age || ''} onChange={e => update(i, 'age', parseInt(e.target.value) || 0)} min={1} max={120} />
              </div>
              <div>
                <label className="label">Gender *</label>
                <select className="input-field" value={passengers[i]?.gender || 'O'} onChange={e => update(i, 'gender', e.target.value)}>
                  <option value="M">Male</option>
                  <option value="F">Female</option>
                  <option value="O">Other</option>
                </select>
              </div>
            </div>
          </div>
        ))}
      </div>
      <div className="flex gap-3 mt-6">
        <button className="btn-secondary" onClick={onPrev}>← Back</button>
        <button className="btn-primary" onClick={onNext} disabled={!isValid}>
          Continue to Payment <ChevronRight className="w-4 h-4 inline" />
        </button>
      </div>
    </div>
  );
}

function PaymentStep({ paymentMethod, setPaymentMethod, onNext, onPrev }: any) {
  const methods = ['CASH', 'UPI', 'CARD', 'NETBANKING'];
  return (
    <div>
      <h2 className="section-title mb-4">Payment Method</h2>
      <div className="grid grid-cols-2 gap-3 mb-6">
        {methods.map(m => (
          <button
            key={m}
            type="button"
            onClick={() => setPaymentMethod(m)}
            className={`p-4 rounded border text-sm font-medium transition-all text-left
              ${paymentMethod === m ? 'border-accent bg-accent/5 text-accent' : 'border-slate-200 text-slate-600 hover:border-accent/40'}`}
          >
            {m}
          </button>
        ))}
      </div>
      <div className="bg-amber-50 border border-amber-100 rounded p-3 text-sm text-amber-700 mb-6">
        Payment is processed at the counter. This booking records your intent; the operator will confirm payment.
      </div>
      <div className="flex gap-3">
        <button className="btn-secondary" onClick={onPrev}>← Back</button>
        <button className="btn-primary" onClick={onNext}>Review Booking <ChevronRight className="w-4 h-4 inline" /></button>
      </div>
    </div>
  );
}

function ReviewStep({ bus, date, selectedSeats, passengers, paymentMethod, totalFare, loading, error, onConfirm, onPrev }: any) {
  return (
    <div>
      <h2 className="section-title mb-4">Review & Confirm</h2>
      <div className="space-y-3 mb-6 text-sm">
        <div className="flex justify-between py-2 border-b border-slate-50"><span className="text-slate-500">Bus</span><span className="font-medium">{bus.busName} ({bus.busType})</span></div>
        <div className="flex justify-between py-2 border-b border-slate-50"><span className="text-slate-500">Route</span><span className="font-medium">{bus.source} → {bus.destination}</span></div>
        <div className="flex justify-between py-2 border-b border-slate-50"><span className="text-slate-500">Date</span><span className="font-medium">{date}</span></div>
        <div className="flex justify-between py-2 border-b border-slate-50"><span className="text-slate-500">Departure</span><span className="font-medium">{bus.depTime}</span></div>
        <div className="flex justify-between py-2 border-b border-slate-50"><span className="text-slate-500">Seats</span><span className="font-medium">{selectedSeats.sort((a:number,b:number)=>a-b).join(', ')}</span></div>
        <div className="flex justify-between py-2 border-b border-slate-50"><span className="text-slate-500">Passengers</span><span className="font-medium">{passengers.map((p: Passenger) => p.name).join(', ')}</span></div>
        <div className="flex justify-between py-2 border-b border-slate-50"><span className="text-slate-500">Payment Method</span><span className="font-medium">{paymentMethod}</span></div>
        <div className="flex justify-between py-2 text-base">
          <span className="font-semibold text-charcoal">Total Fare</span>
          <span className="font-bold text-charcoal">₹{totalFare.toFixed(2)}</span>
        </div>
        <div className="text-xs text-slate-400">Includes ₹{(totalFare - bus.fare * selectedSeats.length).toFixed(2)} GST (5%)</div>
      </div>
      {error && <div className="mb-4 p-3 bg-red-50 border border-red-100 rounded text-red-700 text-sm">{error}</div>}
      <div className="flex gap-3">
        <button className="btn-secondary" onClick={onPrev}>← Back</button>
        <button className="btn-primary" onClick={onConfirm} disabled={loading}>
          {loading ? 'Confirming…' : 'Confirm Booking'}
        </button>
      </div>
    </div>
  );
}
