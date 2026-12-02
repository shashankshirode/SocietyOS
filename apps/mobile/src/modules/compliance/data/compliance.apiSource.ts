import { apiClient } from '../../../core/api/apiClient';
import type { JsonObject } from '../../../core/api/api.types';
import { repositoryErrorFromUnknown, repositoryFailure, repositorySuccess, type RepositoryResult } from '../../../core/repositories/repository.types';
import type { ComplianceItem } from './compliance.types';

function toBody(params?: JsonValue): JsonObject {
  if (params && typeof params === 'object' && !Array.isArray(params)) {
    return params as JsonObject;
  }
  return {};
}

export const complianceApiSource = {
  async getComplianceItems(): Promise<RepositoryResult<ComplianceItem[]>> {
    try {
      const data = await apiClient.get<ComplianceItem[]>('/compliance/tasks');
      return repositorySuccess(data);
    } catch (error) {
      return repositoryFailure(repositoryErrorFromUnknown(error instanceof Error ? error : new Error('Failed to fetch compliance tasks')));
    }
  },

  async submitComplianceCheck(id: string, status: 'COMPLIANT' | 'NON_COMPLIANT'): Promise<RepositoryResult<ComplianceItem>> {
    try {
      const data = await apiClient.post<ComplianceItem>(`/compliance/tasks/${id}/complete`, { status });
      return repositorySuccess(data);
    } catch (error) {
      return repositoryFailure(repositoryErrorFromUnknown(error instanceof Error ? error : new Error('Failed to submit compliance check')));
    }
  },

  async acknowledgeSocietyRules(params?: JsonValue) {
    const body = toBody(params);
    const id = String(body.ruleId ?? body.id ?? '');
    return apiClient.post<JsonValue>(`/rules/${id}/acknowledge`, body);
  },

  async getRuleAcknowledgementReport(_params?: JsonValue) {
    return apiClient.get<JsonValue>('/rules');
  },

  async createRenovationRequest(params?: JsonValue) {
    return apiClient.post<JsonValue>('/work-orders', { category: 'RENOVATION', ...toBody(params) });
  },

  async createContractorPass(params?: JsonValue) {
    return apiClient.post<JsonValue>('/visitors', { visitorType: 'CONTRACTOR', ...toBody(params) });
  },

  async updateDebrisClearanceChecklist(params?: JsonValue) {
    return apiClient.post<JsonValue>('/facility-ops/logs', { logType: 'WASTE', ...toBody(params) });
  },

  async submitDamageInspection(params?: JsonValue) {
    return apiClient.post<JsonValue>('/facility-ops/logs', { logType: 'INCIDENT', ...toBody(params) });
  },
};
