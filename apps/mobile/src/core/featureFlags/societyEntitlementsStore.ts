import { apiClient } from '../api/apiClient';
import { getCurrentSession, subscribeToSession } from '../auth/sessionStore';
import { runtimePolicy } from '../config/runtimePolicy';

export interface FeatureEntitlementItem {
  flagKey: string;
  title: string;
  description: string;
  category: string;
  minimumTier: string;
  enabled: boolean;
  clientAliases: string[];
  auditNote?: string;
}

export interface SocietyEntitlementsPayload {
  societyId: string;
  societyName: string;
  planCode: string;
  enabledCount: number;
  missingCount: number;
  totalCount: number;
  enabledFeatures: FeatureEntitlementItem[];
  missingFeatures: FeatureEntitlementItem[];
  allFeatures: FeatureEntitlementItem[];
  flagsMap: Record<string, boolean>;
}

export interface SocietyEntitlementsState {
  societyId: string | null;
  societyName: string | null;
  planCode: string | null;
  enabledFeatures: FeatureEntitlementItem[];
  missingFeatures: FeatureEntitlementItem[];
  allFeatures: FeatureEntitlementItem[];
  flagsMap: Record<string, boolean>;
  isLoading: boolean;
  error: string | null;
  lastSyncedKey: string | null;
}

const INITIAL_STATE: SocietyEntitlementsState = {
  societyId: null,
  societyName: null,
  planCode: null,
  enabledFeatures: [],
  missingFeatures: [],
  allFeatures: [],
  flagsMap: {},
  isLoading: false,
  error: null,
  lastSyncedKey: null,
};

let state: SocietyEntitlementsState = { ...INITIAL_STATE };
let inflightSync: Promise<void> | null = null;
const listeners = new Set<() => void>();

function emit(): void {
  for (const listener of listeners) {
    listener();
  }
}

function setState(patch: Partial<SocietyEntitlementsState>): void {
  state = { ...state, ...patch };
  emit();
}

export function subscribeEntitlements(listener: () => void): () => void {
  listeners.add(listener);
  return () => {
    listeners.delete(listener);
  };
}

export function getEntitlementsSnapshot(): SocietyEntitlementsState {
  return state;
}

export function resetEntitlementsState(): void {
  state = { ...INITIAL_STATE };
  emit();
}

export async function syncSocietyEntitlements(force = false): Promise<void> {
  const session = getCurrentSession();
  if (!session || session.isMockSession || !runtimePolicy.isApiMode() || !session.societyId) {
    if (state.lastSyncedKey !== null || state.allFeatures.length > 0) {
      resetEntitlementsState();
    }
    return;
  }

  const syncKey = `${session.societyId}:${session.userId}:${session.role}`;
  if (!force && state.lastSyncedKey === syncKey && !state.error) {
    return;
  }
  if (inflightSync && !force) {
    return inflightSync;
  }

  setState({ isLoading: true, error: null });
  const requestPromise = apiClient
    .get<SocietyEntitlementsPayload>('/features/my')
    .then((payload) => {
      setState({
        societyId: payload.societyId ?? session.societyId ?? null,
        societyName: payload.societyName ?? session.societyName ?? null,
        planCode: payload.planCode ?? 'FREE_LAUNCH',
        enabledFeatures: Array.isArray(payload.enabledFeatures) ? payload.enabledFeatures : [],
        missingFeatures: Array.isArray(payload.missingFeatures) ? payload.missingFeatures : [],
        allFeatures: Array.isArray(payload.allFeatures) ? payload.allFeatures : [],
        flagsMap: payload.flagsMap ?? {},
        isLoading: false,
        error: null,
        lastSyncedKey: syncKey,
      });
    })
    .catch((err: unknown) => {
      const msg = err instanceof Error ? err.message : 'Unable to sync society feature entitlements';
      setState({
        isLoading: false,
        error: msg,
        lastSyncedKey: syncKey,
      });
    })
    .finally(() => {
      if (inflightSync === requestPromise) {
        inflightSync = null;
      }
    });

  inflightSync = requestPromise;
  return requestPromise;
}

subscribeToSession(() => {
  const session = getCurrentSession();
  if (!session) {
    resetEntitlementsState();
    return;
  }
  void syncSocietyEntitlements(true);
});
