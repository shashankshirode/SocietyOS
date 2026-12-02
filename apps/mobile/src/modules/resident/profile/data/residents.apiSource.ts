import { apiClient } from '../../../../core/api/apiClient';
import type { JsonObject } from '../../../../core/api/api.types';

function toQuery(params?: JsonValue): Record<string, string> {
  if (params && typeof params === 'object' && !Array.isArray(params)) {
    const out: Record<string, string> = {};
    Object.entries(params as JsonObject).forEach(([k, v]) => {
      if (v !== null && v !== undefined) out[k] = String(v);
    });
    return out;
  }
  return {};
}

export class ResidentsApiSource {
  async listResidents(params?: JsonValue) {
    return apiClient.get<JsonValue>('/admin/residents', { query: toQuery(params) });
  }
  async getOwnerProfile(_params?: JsonValue) {
    return apiClient.get<JsonValue>('/auth/me');
  }
  async getTenantProfile(_params?: JsonValue) {
    return apiClient.get<JsonValue>('/resident/household');
  }
  async listFamilyMembers(_params?: JsonValue) {
    return apiClient.get<JsonValue>('/resident/household/family-members');
  }
  async getResidentKyc(_params?: JsonValue) {
    return apiClient.get<JsonValue>('/documents');
  }
  async listPendingResidentApprovals(_params?: JsonValue) {
    return apiClient.get<JsonValue>('/admin/approvals');
  }
}
