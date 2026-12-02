import { apiClient } from '../../../core/api/apiClient';
import type { JsonObject } from '../../../core/api/api.types';

function toBody(params?: JsonValue): JsonObject {
  if (params && typeof params === 'object' && !Array.isArray(params)) {
    return params as JsonObject;
  }
  return {};
}

export class GuardApiSource {
  async listExpectedVisitors(params?: JsonValue) {
    return apiClient.get<JsonValue>('/gate/passes', { query: { status: 'EXPECTED', ...(toBody(params) as Record<string, string>) } });
  }
  async verifyVisitorPass(params?: JsonValue) {
    return apiClient.post<JsonValue>('/gate/verify-pass', toBody(params));
  }
  async createManualGateEntry(params?: JsonValue) {
    return apiClient.post<JsonValue>('/gate/entries', { entryType: 'VISITOR', ...toBody(params) });
  }
  async createDeliveryEntry(params?: JsonValue) {
    return apiClient.post<JsonValue>('/gate/entries', { entryType: 'DELIVERY', ...toBody(params) });
  }
  async createCabEntry(params?: JsonValue) {
    return apiClient.post<JsonValue>('/gate/entries', { entryType: 'CAB', ...toBody(params) });
  }
  async createVendorGateEntry(params?: JsonValue) {
    return apiClient.post<JsonValue>('/gate/entries', { entryType: 'VENDOR', ...toBody(params) });
  }
  async createMaterialGatePass(params?: JsonValue) {
    return apiClient.post<JsonValue>('/gate/entries', { entryType: 'MATERIAL_PASS', ...toBody(params) });
  }
  async listGateLogs(_params?: JsonValue) {
    const dashboard = await apiClient.get<{ activityLogs?: JsonValue }>('/gate/dashboard');
    return dashboard.activityLogs ?? [];
  }
  async listOfflineGateEntries(_params?: JsonValue) {
    const dashboard = await apiClient.get<{ offlineQueue?: JsonValue }>('/gate/dashboard');
    return dashboard.offlineQueue ?? [];
  }
  async listWatchlistEntries(_params?: JsonValue) {
    return apiClient.get<JsonValue>('/gate/watchlist');
  }
  async syncOfflineBatch(items: JsonObject[]) {
    return apiClient.post<JsonValue>('/gate/offline-queue/sync', { items });
  }
  async resolveOfflineConflict(itemId: string, resolution: string) {
    return apiClient.post<JsonValue>(`/gate/offline-queue/${itemId}/resolve`, { resolution });
  }
}
