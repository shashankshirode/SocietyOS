import { apiClient } from '../../../../core/api/apiClient';
import type { JsonObject } from '../../../../core/api/api.types';
import type { ResidentHouseholdRepository } from './residentHousehold.repository.types';
import type {
  FamilyMember,
  HouseholdOverview,
  TenantEligibilityResult,
  TenantManagementSummary,
  TenantOnboardingRequest,
  TenantProfile,
} from './residentHousehold.types';

function toJsonBody<T>(input: T, extra?: Record<string, string>): JsonObject {
  const base = JSON.parse(JSON.stringify(input ?? {})) as JsonObject;
  return extra ? { ...base, ...extra } : base;
}

export const residentHouseholdApiSource: ResidentHouseholdRepository = {
  getHouseholdOverview: async () => apiClient.get<HouseholdOverview>('/resident/household'),
  getFamilyMembers: async () => apiClient.get<FamilyMember[]>('/resident/household/family-members'),
  getFamilyMemberById: async (familyMemberId) => {
    const members = await apiClient.get<FamilyMember[]>('/resident/household/family-members');
    const found = members.find((m) => m.id === familyMemberId);
    if (!found) throw new Error('Family member not found');
    return found;
  },
  addFamilyMember: async (input) =>
    apiClient.post<FamilyMember>('/resident/household/family-members', toJsonBody(input)),
  updateFamilyMember: async (familyMemberId, input) =>
    apiClient.patch<FamilyMember>(`/resident/household/family-members/${familyMemberId}`, toJsonBody(input)),
  updateFamilyMemberPermissions: async (familyMemberId, input) =>
    apiClient.patch<FamilyMember>(`/resident/household/family-members/${familyMemberId}`, toJsonBody(input)),
  removeFamilyMemberAccess: async (familyMemberId) =>
    apiClient.patch<FamilyMember>(`/resident/household/family-members/${familyMemberId}`, { status: 'REVOKED' }),
  getTenantManagementSummary: async () => apiClient.get<TenantManagementSummary>('/resident/household'),
  runTenantEligibilityCheck: async () => apiClient.get<TenantEligibilityResult>('/noc-requests'),
  createTenantOnboardingDraft: async () =>
    apiClient.post<TenantOnboardingRequest>('/residence-access/requests', { requestedRole: 'RESIDENT_TENANT' }),
  updateTenantPersonalInfo: async (requestId, input) =>
    apiClient.post<TenantOnboardingRequest>('/residence-access/requests', toJsonBody(input, { requestId })),
  updateTenantAgreementInfo: async (requestId, input) =>
    apiClient.post<TenantOnboardingRequest>('/residence-access/requests', toJsonBody(input, { requestId })),
  uploadTenantDocumentMock: async (requestId, input) =>
    apiClient.post<TenantOnboardingRequest>('/documents', toJsonBody(input, { requestId })),
  updateTenantAccessPermissions: async (requestId, input) =>
    apiClient.post<TenantOnboardingRequest>('/residence-access/requests', toJsonBody(input, { requestId })),
  submitTenantOnboardingRequest: async (requestId, input) =>
    apiClient.post<TenantOnboardingRequest>('/residence-access/requests', toJsonBody(input, { requestId })),
  getTenantOnboardingRequestById: async (requestId) =>
    apiClient.get<TenantOnboardingRequest>(`/resident/residences/${requestId}`),
  getCurrentTenant: async () => apiClient.get<TenantProfile | null>('/resident/household'),
  getTenantById: async (tenantId) => apiClient.get<TenantProfile>(`/resident-directory/flats/${tenantId}`),
  cancelTenantOnboardingRequest: async (requestId) =>
    apiClient.post<TenantOnboardingRequest>(`/resident/residences/${requestId}/withdraw`, {}),
  initiateTenantExit: async () => {
    await apiClient.post('/move-out-requests', { notes: 'Tenant exit initiated' });
  },
  completeTenantExit: async () => {
    await apiClient.post('/move-out-requests', { notes: 'Tenant exit completed' });
  },
};
