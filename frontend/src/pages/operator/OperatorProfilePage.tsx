import React, { useEffect, useState } from 'react';
import { operatorApi } from '../../services/api';
import { ProfileManagementSection } from '../../components/ProfileManagementSection';

export function OperatorProfilePage() {
  const [shiftInfo, setShiftInfo] = useState('Loading shift policy…');

  useEffect(() => {
    operatorApi.shiftStatus()
      .then(r => {
        const p = r.data;
        const pad = (n: number) => String(n).padStart(2, '0');
        const days = Array.isArray(p.operatorAllowedDays) ? p.operatorAllowedDays.map((d: string) => d.slice(0, 3)).join(', ') : '';
        const status = p.emergencyOverride24x7 ? '24×7 Override Active' : p.operatorWindowActive ? 'OPEN' : 'RESTRICTED';
        setShiftInfo(`${pad(p.operatorStartHour)}:${pad(p.operatorStartMinute)}–${pad(p.operatorEndHour)}:${pad(p.operatorEndMinute)} (${days}) · Status: ${status}`);
      })
      .catch(() => setShiftInfo('Standard Operator Counter Shift'));
  }, []);

  return (
    <div className="space-y-6">
      <div>
        <h2 className="page-title">Operator Profile &amp; Security</h2>
        <p className="text-sm text-slate-500 mt-1">
          Manage your counter operator contact info, verify email, and review your assigned TRBAC shift window.
        </p>
      </div>
      <ProfileManagementSection
        roleDetails={[
          { label: 'Assigned Shift Window (Read-Only)', value: shiftInfo },
          { label: 'Counter Permissions', value: 'Register Passengers, Issue/Reschedule/Cancel Tickets, PNR Verify, WhatsApp Audit' },
        ]}
      />
    </div>
  );
}
