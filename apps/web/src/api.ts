import type {
  ActivationResult,
  AuthSession,
  CreateOnboardingPayload,
  InviteAdminResponse,
  OnboardingDraft,
  PackageTemplateCode,
  PlatformDashboard,
  PlatformSociety,
  PublicSocietyItem,
  SocietyAdminUser,
  SocietyDetailResponse,
  SocietyEntitlements,
  SocietyFeatureFlag,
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

  updateSocietyStatus(societyId: string, status: 'ACTIVE' | 'SUSPENDED') {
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
};
