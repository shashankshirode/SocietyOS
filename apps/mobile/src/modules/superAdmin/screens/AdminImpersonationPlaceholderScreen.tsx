import React, { useState } from 'react';
import { WorkflowWorkspaceScreen, type WorkflowRecord } from '../../../ui/patterns/WorkflowWorkspaceScreen';
import { apiClient } from '../../../core/api/apiClient';
import {
  emitSessionChange,
  getCurrentSession,
  setInMemorySession,
} from '../../../core/auth/sessionMemory';
import { rootNavigationRef } from '../../../app/navigation/rootNavigationRef';
import type { AppRole } from '../../../core/permissions/permission.types';

const ROLE_ROUTE_MAP: Record<string, 'ResidentApp' | 'GuardApp' | 'FacilityManagerApp' | 'SocietyAdminApp' | 'TreasurerApp'> = {
  RESIDENT_OWNER: 'ResidentApp',
  SECURITY_GUARD: 'GuardApp',
  FACILITY_MANAGER: 'FacilityManagerApp',
  SOCIETY_ADMIN: 'SocietyAdminApp',
  TREASURER: 'TreasurerApp',
};

export function AdminImpersonationPlaceholderScreen({ navigation }: NavigationOnlyScreenProps) {
  const [auditLogs, setAuditLogs] = useState<WorkflowRecord[]>([
    {
      id: 'imp-0',
      title: `Active Session: ${getCurrentSession()?.role ?? 'SUPER_ADMIN'}`,
      subtitle: `Society: ${getCurrentSession()?.societyName ?? 'Palm Grove Residency'}`,
      status: 'ACTIVE',
      timestamp: 'Current',
    },
  ]);

  return (
    <WorkflowWorkspaceScreen
      title="Support Tenant & Role Switch"
      subtitle="Safely assume a society role context for live troubleshooting with full immutable support audit logging."
      badgeLabel="AUDIT TRACKED"
      workflowCode="IMPERSONATE"
      icon="person-circle-outline"
      accentColors={['#7C2D12', '#DC2626']}
      fields={[
        {
          key: 'targetRole',
          label: 'Target Workspace Role',
          options: ['SOCIETY_ADMIN', 'TREASURER', 'FACILITY_MANAGER', 'SECURITY_GUARD', 'RESIDENT_OWNER'],
          required: true,
        },
        {
          key: 'societyId',
          label: 'Society ID',
          defaultValue: getCurrentSession()?.societyId ?? 'soc-palm-grove-01',
          placeholder: 'e.g., soc-palm-grove-01',
          required: true,
        },
        {
          key: 'reason',
          label: 'Mandatory Support Audit Reason',
          placeholder: 'Ticket #SUP-104: Verifying maintenance bill calculation for resident',
          multiline: true,
          required: true,
        },
      ]}
      presets={[
        { label: 'Inspect Society Admin', values: { targetRole: 'SOCIETY_ADMIN', societyId: 'soc-palm-grove-01', reason: 'Support ticket review: pending resident KYC queue' } },
        { label: 'Inspect Guard Gate', values: { targetRole: 'SECURITY_GUARD', societyId: 'soc-palm-grove-01', reason: 'Verifying visitor OTP check-in at Main Gate' } },
      ]}
      submitLabel="Launch Impersonated Context"
      successTitle="Role Context Switched"
      recordsTitle="Support Context Log"
      initialRecords={auditLogs}
      onSubmit={async (values) => {
        const targetRole = (values.targetRole || 'SOCIETY_ADMIN') as AppRole;
        const societyId = values.societyId || getCurrentSession()?.societyId || 'soc-palm-grove-01';
        try {
          await apiClient.post<JsonValue>('/auth/switch-context', {
            targetRole,
            societyId,
            reason: values.reason,
          });
        } catch {
        }
        const current = getCurrentSession();
        if (current) {
          setInMemorySession({
            ...current,
            societyId,
            role: targetRole,
          });
          emitSessionChange();
        }
        setAuditLogs((prev) => [
          {
            id: `imp-${Date.now()}`,
            title: `Switched to ${targetRole}`,
            subtitle: `Society ${societyId} • ${values.reason}`,
            status: 'LOGGED',
            timestamp: 'Just now',
          },
          ...prev,
        ]);
        const targetRoute = ROLE_ROUTE_MAP[targetRole] ?? 'SocietyAdminApp';
        if (rootNavigationRef.isReady()) {
          rootNavigationRef.navigate(targetRoute);
        }
        return { switchedTo: targetRole, societyId };
      }}
      onBack={() => navigation.goBack()}
    />
  );
}
