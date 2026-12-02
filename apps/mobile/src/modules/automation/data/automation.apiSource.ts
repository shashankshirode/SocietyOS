import { apiClient } from '../../../core/api/apiClient';
import { repositoryErrorFromUnknown, repositoryFailure, repositorySuccess, type RepositoryResult } from '../../../core/repositories/repository.types';
import type { AutomationAuditLogEntry, AutomationPreview } from './automation.types';

type PreviewInput = { input: string };

async function runAutomationCall<T>(path: string, body: Record<string, string>): Promise<RepositoryResult<T>> {
  try {
    const data = await apiClient.post<T>(path, body);
    return repositorySuccess(data);
  } catch (error) {
    return repositoryFailure(repositoryErrorFromUnknown(error instanceof Error ? error : new Error('Automation failed')));
  }
}

export const automationApiSource = {
  generateSmartComplaintRoutingPreview: (input: PreviewInput) =>
    runAutomationCall<AutomationPreview>('/automation/triage-complaint', { description: input.input, title: input.input }),
  generateAutomatedNoticeDraftPreview: (input: PreviewInput) =>
    runAutomationCall<AutomationPreview>('/automation/draft-notice', { topic: input.input }),
  generateSmartDocumentSearchPreview: async (input: PreviewInput): Promise<RepositoryResult<AutomationPreview>> => {
    try {
      const data = await apiClient.get<AutomationPreview>('/search', { query: { query: input.input } });
      return repositorySuccess(data);
    } catch (error) {
      return repositoryFailure(repositoryErrorFromUnknown(error instanceof Error ? error : new Error('Search failed')));
    }
  },
  generateBillExplanationPreview: async (input: PreviewInput): Promise<RepositoryResult<AutomationPreview>> => {
    try {
      const data = await apiClient.get<AutomationPreview>('/bills');
      return repositorySuccess({ ...data, query: input.input } as AutomationPreview);
    } catch (error) {
      return repositoryFailure(repositoryErrorFromUnknown(error instanceof Error ? error : new Error('Bill explanation failed')));
    }
  },
  generateMeetingSummaryPreview: (input: PreviewInput) =>
    runAutomationCall<AutomationPreview>('/automation/draft-notice', { topic: `Meeting Summary: ${input.input}` }),
  generateMaintenanceRiskAlertsPreview: async (): Promise<RepositoryResult<AutomationPreview>> => {
    try {
      const data = await apiClient.get<AutomationPreview>('/reports/health-score');
      return repositorySuccess(data);
    } catch (error) {
      return repositoryFailure(repositoryErrorFromUnknown(error instanceof Error ? error : new Error('Risk alert failed')));
    }
  },
  listAutomationAuditLogs: async (): Promise<RepositoryResult<AutomationAuditLogEntry[]>> => {
    try {
      const logs = await apiClient.get<AutomationAuditLogEntry[]>('/admin/audit-logs');
      return repositorySuccess(logs);
    } catch (error) {
      return repositoryFailure(repositoryErrorFromUnknown(error instanceof Error ? error : new Error('Audit log fetch failed')));
    }
  },
};
