import type {
  ActivationResult,
  AuthSession,
  CreateOnboardingPayload,
  FeatureCatalogItem,
  InviteAdminResponse,
  OnboardingDraft,
  PackageTemplateCode,
  PlatformDashboard,
  PlatformDataExport,
  PlatformDrBackup,
  PlatformOperationalAlert,
  PlatformSociety,
  PlatformSupportTicket,
  PublicSocietyItem,
  SaveFeatureCatalogPayload,
  SocietyAdminUser,
  SocietyDetailResponse,
  SocietyEntitlements,
  SocietyFeatureFlag,
  SocietyHierarchyNode,
  SocietySubscriptionResponse,
} from './types';

const API_BASE = (import.meta.env.VITE_API_BASE_URL as string | undefined) ?? '/api/v1';

interface ApiEnvelope<T> {
  success: boolean;
  data: T;
  error?: {
    code: string;
    message: string;
  } | null;
}

let activeToken: string | null = null;

export function setAuthToken(token: string | null): void {
  activeToken = token;
}

async function requestJson<T>(path: string, init: RequestInit = {}): Promise<T> {
  const headers = new Headers(init.headers);
  if (!headers.has('Content-Type') && init.body) {
    headers.set('Content-Type', 'application/json');
  }
  if (activeToken) {
    headers.set('Authorization', `Bearer ${activeToken}`);
  }

  const response = await fetch(`${API_BASE}${path}`, {
    ...init,
    headers,
  });

  const rawText = await response.text();
  let payload: ApiEnvelope<T> | null = null;
  if (rawText) {
    try {
      payload = JSON.parse(rawText) as ApiEnvelope<T>;
    } catch {
      payload = null;
    }
  }
  if (!response.ok || !payload?.success) {
    const message =
      payload?.error?.message ??
      (rawText && rawText.length < 240 ? rawText : `Request failed (${response.status})`);
    throw new Error(message);
  }
  return payload.data;
}

export const webApi = {
  requestOtp(mobileNumber: string) {
    return requestJson<{ success: boolean; challengeId: string; demoOtp?: string }>('/auth/otp/request', {
      method: 'POST',
      body: JSON.stringify({ mobileNumber }),
    });
  },

  verifyOtp(challengeId: string, mobileNumber: string, otp: string) {
    return requestJson<{ success: boolean; isNewUser: boolean; session?: AuthSession }>('/auth/otp/verify', {
      method: 'POST',
      body: JSON.stringify({ challengeId, mobileNumber, otp }),
    });
  },

  getPublicSocieties(query = '') {
    const encoded = encodeURIComponent(query);
    return requestJson<{ items: PublicSocietyItem[] }>(`/public/societies?query=${encoded}&size=50`);
  },

  submitPublicSocietyRequest(payload: CreateOnboardingPayload) {
    return requestJson<OnboardingDraft>('/public/societies/register-request', {
      method: 'POST',
      body: JSON.stringify(payload),
    });
  },

  getDashboard() {
    return requestJson<PlatformDashboard>('/platform/dashboard');
  },

  listSocieties() {
    return requestJson<PlatformSociety[]>('/platform/societies');
  },

  getSocietyDetail(societyId: string) {
    return requestJson<SocietyDetailResponse>(`/platform/societies/${societyId}`);
  },

  updateSociety(
    societyId: string,
    payload: {
      name?: string;
      addressLine1?: string;
      city?: string;
      state?: string;
      pincode?: string;
      totalUnits?: number;
      planCode?: string;
      publiclyDiscoverable?: boolean;
    },
  ) {
    return requestJson<PlatformSociety>(`/platform/societies/${societyId}`, {
      method: 'PUT',
      body: JSON.stringify(payload),
    });
  },

  updateSocietyStatus(societyId: string, status: 'ACTIVE' | 'SUSPENDED' | 'ARCHIVED') {
    return requestJson<{ societyId: string; status: string }>(`/platform/societies/${societyId}/status`, {
      method: 'POST',
      body: JSON.stringify({ status }),
    });
  },

  listSocietyAdmins(societyId: string) {
    return requestJson<SocietyAdminUser[]>(`/platform/societies/${societyId}/admins`);
  },

  inviteSocietyAdmin(
    societyId: string,
    payload: { fullName: string; mobileNumber: string; email?: string; role: string },
  ) {
    return requestJson<InviteAdminResponse>(`/platform/societies/${societyId}/admins`, {
      method: 'POST',
      body: JSON.stringify(payload),
    });
  },

  updateSocietyAdminStatus(societyId: string, userId: string, status: 'ACTIVE' | 'SUSPENDED') {
    return requestJson<{ status: string }>(`/platform/societies/${societyId}/admins/${userId}/status`, {
      method: 'POST',
      body: JSON.stringify({ status }),
    });
  },

  listSocietyFeatures(societyId: string) {
    return requestJson<SocietyFeatureFlag[]>(`/platform/societies/${societyId}/features`);
  },

  getSocietyEntitlements(societyId: string) {
    return requestJson<SocietyEntitlements>(`/platform/societies/${societyId}/entitlements`);
  },

  toggleSocietyFeature(societyId: string, flagKey: string, enabled: boolean, reason: string) {
    return requestJson<SocietyFeatureFlag>(`/platform/societies/${societyId}/features`, {
      method: 'PUT',
      body: JSON.stringify({ flagKey, enabled, reason }),
    });
  },

  applySocietyPackage(societyId: string, packageTemplate: PackageTemplateCode) {
    return requestJson<{ success: boolean; packageTemplate: string }>(`/platform/societies/${societyId}/features`, {
      method: 'PUT',
      body: JSON.stringify({ packageTemplate }),
    });
  },

  listDrafts() {
    return requestJson<OnboardingDraft[]>('/platform/onboarding-drafts');
  },

  createDraft(payload: CreateOnboardingPayload) {
    return requestJson<OnboardingDraft>('/platform/onboarding-drafts', {
      method: 'POST',
      body: JSON.stringify(payload),
    });
  },

  activateDraft(draftId: string) {
    return requestJson<ActivationResult>(`/platform/onboarding-drafts/${draftId}/activate`, {
      method: 'POST',
      body: JSON.stringify({}),
    });
  },

  rejectDraft(draftId: string, reason: string) {
    return requestJson<{ id: string; status: string }>(`/platform/onboarding-drafts/${draftId}/reject`, {
      method: 'POST',
      body: JSON.stringify({ reason }),
    });
  },

  listSupportTickets() {
    return requestJson<PlatformSupportTicket[]>('/platform/support-tickets');
  },

  escalateSupportTicket(ticketId: string, reason: string) {
    return requestJson<PlatformSupportTicket>(`/platform/support-tickets/${ticketId}/escalate`, {
      method: 'POST',
      body: JSON.stringify({ reason }),
    });
  },

  resolveSupportTicket(ticketId: string, resolutionSummary: string) {
    return requestJson<PlatformSupportTicket>(`/platform/support-tickets/${ticketId}/resolve`, {
      method: 'POST',
      body: JSON.stringify({ resolutionSummary }),
    });
  },

  createSupportTicket(payload: {
    societyId: string;
    societyName: string;
    subject: string;
    issueType?: string;
    description?: string;
    stepsToReproduce?: string;
    moduleArea?: string;
    category: string;
    priority: string;
  }) {
    return requestJson<PlatformSupportTicket>('/platform/support-tickets', {
      method: 'POST',
      body: JSON.stringify(payload),
    });
  },

  addSupportTicketComment(ticketId: string, message: string) {
    return requestJson<PlatformSupportTicket>(`/platform/support-tickets/${ticketId}/comments`, {
      method: 'POST',
      body: JSON.stringify({ message }),
    });
  },

  listPlatformAlerts() {
    return requestJson<PlatformOperationalAlert[]>('/platform/alerts');
  },

  listBackups() {
    return requestJson<PlatformDrBackup[]>('/platform/backups');
  },

  verifyBackup() {
    return requestJson<PlatformDrBackup>('/platform/backups/verify', {
      method: 'POST',
      body: JSON.stringify({}),
    });
  },

  listDataExports() {
    return requestJson<PlatformDataExport[]>('/platform/data-exports');
  },

  createDataExport(payload: {
    societyId?: string;
    type: string;
    reason: string;
  }) {
    return requestJson<PlatformDataExport>('/platform/data-exports', {
      method: 'POST',
      body: JSON.stringify(payload),
    });
  },

  listGlobalFlags() {
    return requestJson<SocietyFeatureFlag[]>('/platform/feature-flags');
  },

  updateGlobalFlag(payload: { flagKey: string; enabled: boolean; reason: string }) {
    return requestJson<SocietyFeatureFlag>('/platform/feature-flags', {
      method: 'PUT',
      body: JSON.stringify(payload),
    });
  },

  listFeatureCatalog() {
    return requestJson<FeatureCatalogItem[]>('/platform/feature-catalog');
  },

  createFeatureCatalogItem(payload: SaveFeatureCatalogPayload) {
    return requestJson<FeatureCatalogItem & { syncedSocieties?: number }>('/platform/feature-catalog', {
      method: 'POST',
      body: JSON.stringify(payload),
    });
  },

  updateFeatureCatalogItem(flagKey: string, payload: SaveFeatureCatalogPayload) {
    return requestJson<FeatureCatalogItem & { syncedSocieties?: number }>(
      `/platform/feature-catalog/${encodeURIComponent(flagKey)}`,
      {
        method: 'PUT',
        body: JSON.stringify(payload),
      },
    );
  },

  getSocietyHierarchy(societyId: string) {
    return requestJson<SocietyHierarchyNode[]>(`/societies/${societyId}/hierarchy`);
  },

  addHierarchyNode(
    societyId: string,
    payload: { nodeType: string; name: string; code?: string; sortOrder?: number },
  ) {
    return requestJson<SocietyHierarchyNode>(`/societies/${societyId}/hierarchy`, {
      method: 'POST',
      body: JSON.stringify(payload),
    });
  },

  updateHierarchyNode(
    societyId: string,
    nodeId: string,
    payload: { name?: string; nodeType?: string; code?: string },
  ) {
    return requestJson<SocietyHierarchyNode>(`/societies/${societyId}/hierarchy/${nodeId}`, {
      method: 'PUT',
      body: JSON.stringify(payload),
    });
  },

  deleteHierarchyNode(societyId: string, nodeId: string) {
    return requestJson<{ deleted: boolean; id: string }>(`/societies/${societyId}/hierarchy/${nodeId}`, {
      method: 'DELETE',
    });
  },

  getSocietySubscription(societyId: string) {
    return requestJson<SocietySubscriptionResponse>(`/platform/societies/${societyId}/subscription`);
  },

  updateSocietySubscription(
    societyId: string,
    payload: {
      planCode?: string;
      subscriptionStatus?: string;
      billingCycle?: string;
      serviceTier?: string;
      monthlyFeeInr?: number;
      maxUnitsQuota?: number;
      autoRenew?: boolean;
      currentPeriodEnd?: string;
      publiclyDiscoverable?: boolean;
      notes?: string;
      reason?: string;
    },
  ) {
    return requestJson<SocietySubscriptionResponse>(`/platform/societies/${societyId}/subscription`, {
      method: 'PUT',
      body: JSON.stringify(payload),
    });
  },

  partialCancelSubscription(
    societyId: string,
    payload: {
      moduleKeys: string[];
      targetPlanCode?: string;
      effectiveMode: 'IMMEDIATE' | 'END_OF_PERIOD';
      adjustedMonthlyFeeInr?: number;
      reason: string;
    },
  ) {
    return requestJson<SocietySubscriptionResponse>(
      `/platform/societies/${societyId}/subscription/partial-cancel`,
      {
        method: 'POST',
        body: JSON.stringify(payload),
      },
    );
  },

  cancelSubscription(
    societyId: string,
    payload: {
      effectiveMode: 'IMMEDIATE' | 'END_OF_PERIOD';
      suspendSocietyPortal: boolean;
      reason: string;
    },
  ) {
    return requestJson<SocietySubscriptionResponse>(
      `/platform/societies/${societyId}/subscription/cancel`,
      {
        method: 'POST',
        body: JSON.stringify(payload),
      },
    );
  },

  reactivateSubscription(
    societyId: string,
    payload: {
      planCode?: string;
      restorePackageModules?: boolean;
      monthlyFeeInr?: number;
      reason?: string;
    } = {},
  ) {
    return requestJson<SocietySubscriptionResponse>(
      `/platform/societies/${societyId}/subscription/reactivate`,
      {
        method: 'POST',
        body: JSON.stringify(payload),
      },
    );
  },
};
