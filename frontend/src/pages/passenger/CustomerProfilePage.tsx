import React from 'react';
import { ProfileManagementSection } from '../../components/ProfileManagementSection';

export function CustomerProfilePage() {
  return (
    <div className="space-y-6">
      <div>
        <h2 className="page-title">View Profile / Edit Contact Info</h2>
        <p className="text-sm text-slate-500 mt-1">
          Manage your personal details, verify your email for PDF e-tickets, and update your password.
        </p>
      </div>
      <ProfileManagementSection />
    </div>
  );
}
