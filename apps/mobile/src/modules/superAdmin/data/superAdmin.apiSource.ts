import { apiClient } from '../../../core/api/apiClient';
import type { JsonObject } from '../../../core/api/api.types';
import { repositoryErrorFromUnknown, repositoryFailure, repositorySuccess, type RepositoryResult } from '../../../core/repositories/repository.types';
import type { PlatformDashboardMetrics, SuperAdminHomeData, PlatformAuditLogEntry, PlatformOperationalAlert, DataExportRequest, PlatformSettingsGroup, PlatformReleaseRecord } from '../../../shared/types/platform.types';
import type { PlatformSociety, SocietyOnboardingDraft, HierarchyTemplate, SocietyModuleConfig, PlatformFeatureFlag, SocietyAdminUser, PlatformUserRecord } from '../../../shared/types/platformSociety.types';
import type { HiddenCommercialControl } from '../../../shared/types/platformCommercial.types';
import type { SupportTicket, IntegrationRecord, NotificationChannelRecord } from '../../../shared/types/platformSupport.types';
import type { UsageAnalyticsMetrics, ModuleAdoptionRow, SocietyHealthRow } from '../../../shared/types/platformAnalytics.types';
import type { CreateOnboardingDraftRequest, FeatureFlagChangeRequestDto, SupportTicketEscalationDto, DataExportRequestCreateDto, SocietyFeatureFlagUpdateDto } from './superAdmin.dto';

async function wrapGet<T>(path: string, query?: Record<string, string>): Promise<RepositoryResult<T>> {
  try {
    const data = await apiClient.get<T>(path, query ? { query } : undefined);
    return repositorySuccess(data);
  } catch (error) {
    return repositoryFailure(repositoryErrorFromUnknown(error instanceof Error ? error : new Error('Platform API error')));
  }
}

function toPayload<T>(val: T): JsonObject {
  return JSON.parse(JSON.stringify(val ?? {})) as JsonObject;
}

async function wrapPost<T>(path: string, body: JsonObject): Promise<RepositoryResult<T>> {
  try {
    const data = await apiClient.post<T>(path, body);
    return repositorySuccess(data);
  } catch (error) {
    return repositoryFailure(repositoryErrorFromUnknown(error instanceof Error ? error : new Error('Platform API error')));
  }
}

async function wrapPut<T>(path: string, body: JsonObject): Promise<RepositoryResult<T>> {
  try {
    const data = await apiClient.put<T>(path, body);
    return repositorySuccess(data);
  } catch (error) {
    return repositoryFailure(repositoryErrorFromUnknown(error instanceof Error ? error : new Error('Platform API error')));
  }
}

export const superAdminApiSource = {
  getDashboard: () => wrapGet<PlatformDashboardMetrics>('/platform/dashboard'),
  getHome: () => wrapGet<SuperAdminHomeData>('/platform/dashboard'),
  getSocieties: () => wrapGet<PlatformSociety[]>('/platform/societies'),
  listSocieties: () => wrapGet<PlatformSociety[]>('/platform/societies'),
  getSocietyDetail: (id: string) => wrapGet<PlatformSociety>(`/platform/societies/${id}`),
  getOnboardingDrafts: () => wrapGet<SocietyOnboardingDraft[]>('/platform/onboarding-drafts'),
  getOnboardingDraftDetail: (id: string) => wrapGet<SocietyOnboardingDraft>(`/platform/onboarding-drafts/${id}`),
  createOnboardingDraft: (req: CreateOnboardingDraftRequest) => wrapPost<SocietyOnboardingDraft>('/platform/onboarding-drafts', toPayload(req)),
  activateOnboardingDraft: (id: string) => wrapPost<{ activated: boolean; societyId: string }>(`/platform/onboarding-drafts/${id}/activate`, {}),
  getHierarchyTemplates: () => wrapGet<HierarchyTemplate[]>('/society-setup/hierarchy'),
  getModuleConfiguration: (id: string) => wrapGet<SocietyModuleConfig[]>(`/platform/societies/${id}/features`),
  getFeatureFlags: () => wrapGet<PlatformFeatureFlag[]>('/platform/feature-flags'),
  changeFeatureFlag: (req: FeatureFlagChangeRequestDto) => wrapPut<{ success: boolean }>('/platform/feature-flags', toPayload(req)),
  updateSocietyFeatureFlag: (req: SocietyFeatureFlagUpdateDto) =>
    wrapPut<{ success: boolean }>(
      req.societyId ? `/platform/societies/${req.societyId}/features` : '/platform/feature-flags',
      toPayload(req),
    ),
  getCommercialControls: () => wrapGet<HiddenCommercialControl[]>('/platform/commercial-controls'),
  getCommercialControlDetail: (_id: string) => wrapGet<HiddenCommercialControl>('/platform/commercial-controls'),
  getSupportTickets: () => wrapGet<SupportTicket[]>('/platform/support-tickets'),
  getSupportTicketDetail: (id: string) => wrapGet<SupportTicket>(`/platform/support-tickets/${id}`),
  escalateSupportTicket: (req: SupportTicketEscalationDto) =>
    wrapPost<{ success: boolean }>(`/platform/support-tickets/${req.ticketId}/escalate`, toPayload(req)),
  resolveSupportTicket: (ticketId: string, resolutionSummary: string) =>
    wrapPost<{ status: string }>(`/platform/support-tickets/${ticketId}/resolve`, { resolutionSummary }),
  getSocietyAdmins: (id: string) => wrapGet<SocietyAdminUser[]>(`/platform/societies/${id}/admins`),
  searchUsers: (q: string) => wrapGet<PlatformUserRecord[]>('/search', { query: q }),
  getOperationalAlerts: () => wrapGet<PlatformOperationalAlert[]>('/platform/alerts'),
  getUsageAnalytics: () => wrapGet<UsageAnalyticsMetrics>('/platform/dashboard'),
  getModuleAdoption: () => wrapGet<ModuleAdoptionRow[]>('/platform/feature-flags'),
  getSocietyHealth: () => wrapGet<SocietyHealthRow[]>('/reports/health-score'),
  getIntegrations: () => wrapGet<IntegrationRecord[]>('/hardware/vendor-templates'),
  getNotificationChannels: () => wrapGet<NotificationChannelRecord[]>('/notifications/preferences'),
  createDataExportRequest: (req: DataExportRequestCreateDto) => wrapPost<DataExportRequest>('/platform/data-exports', toPayload(req)),
  getAuditLogs: () => wrapGet<PlatformAuditLogEntry[]>('/admin/audit-logs'),
  getSettings: () => wrapGet<PlatformSettingsGroup[]>('/platform/feature-flags'),
  getReleases: () => wrapGet<PlatformReleaseRecord[]>('/platform/backups'),
  verifyDrBackup: () => wrapPost<PlatformReleaseRecord>('/platform/backups/verify', {}),
};
