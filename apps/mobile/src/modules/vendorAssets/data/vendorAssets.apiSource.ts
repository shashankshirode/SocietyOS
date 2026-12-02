import { apiClient } from '../../../core/api/apiClient';
import type { JsonObject } from '../../../core/api/api.types';
import { repositoryErrorFromUnknown, repositoryFailure, repositorySuccess, type RepositoryResult } from '../../../core/repositories/repository.types';
import type { Vendor, Asset } from './vendorAssets.types';

function toBody(params?: JsonValue): JsonObject {
  if (params && typeof params === 'object' && !Array.isArray(params)) {
    return params as JsonObject;
  }
  return {};
}

export const vendorAssetsApiSource = {
  async getVendors(): Promise<RepositoryResult<Vendor[]>> {
    try {
      const data = await apiClient.get<Vendor[]>('/vendors');
      return repositorySuccess(data);
    } catch (error) {
      return repositoryFailure(repositoryErrorFromUnknown(error instanceof Error ? error : new Error('Failed to fetch vendors')));
    }
  },

  async logAssetMaintenance(id: string): Promise<RepositoryResult<Asset>> {
    try {
      const wo = await apiClient.post<Asset>('/work-orders', { assetId: id, title: 'Asset Preventive Maintenance', category: 'PREVENTIVE' });
      return repositorySuccess(wo);
    } catch (error) {
      return repositoryFailure(repositoryErrorFromUnknown(error instanceof Error ? error : new Error('Failed to log asset maintenance')));
    }
  },

  async listVendors(_params?: JsonValue) {
    return apiClient.get<JsonValue>('/vendors');
  },

  async getVendorContract(_params?: JsonValue) {
    return apiClient.get<JsonValue>('/amc-contracts');
  },

  async listAmcReminders(_params?: JsonValue) {
    return apiClient.get<JsonValue>('/amc-contracts');
  },

  async listAssets(_params?: JsonValue) {
    return apiClient.get<JsonValue>('/assets');
  },

  async listAssetServiceSchedules(_params?: JsonValue) {
    return apiClient.get<JsonValue>('/work-orders');
  },

  async issueInventoryItem(params?: JsonValue) {
    return apiClient.post<JsonValue>('/purchase-requests', toBody(params));
  },

  async getVendorScorecard(_params?: JsonValue) {
    return apiClient.get<JsonValue>('/vendors');
  },
};
