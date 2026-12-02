import { apiClient } from '../../../core/api/apiClient';
import type { JsonObject } from '../../../core/api/api.types';

function toBody(params?: JsonValue): JsonObject {
  if (params && typeof params === 'object' && !Array.isArray(params)) {
    return params as JsonObject;
  }
  return {};
}

export class SocietysetupApiSource {
  async getSocietyHierarchy(_params?: JsonValue) {
    return apiClient.get<JsonValue>('/society-setup/hierarchy');
  }
  async addTower(params?: JsonValue) {
    return apiClient.post<JsonValue>('/society-setup/hierarchy', { nodeType: 'TOWER', ...toBody(params) });
  }
  async listUnits(_params?: JsonValue) {
    return apiClient.get<JsonValue>('/society-setup/units');
  }
  async getUnitById(params?: JsonValue) {
    const id = typeof params === 'string' ? params : String((toBody(params).id ?? toBody(params).unitId ?? ''));
    return apiClient.get<JsonValue>(`/society-setup/units/${id}`);
  }
  async previewUnitImport(params?: JsonValue) {
    return apiClient.post<JsonValue>('/migration/batches', { entityType: 'UNITS', ...toBody(params) });
  }
}
