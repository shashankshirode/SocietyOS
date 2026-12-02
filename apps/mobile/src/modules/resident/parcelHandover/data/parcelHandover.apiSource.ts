import { apiClient } from '../../../../core/api/apiClient';
import type { JsonObject } from '../../../../core/api/api.types';
import { repositoryErrorFromUnknown, repositoryFailure, repositorySuccess, type RepositoryResult } from '../../../../core/repositories/repository.types';
import type { Parcel } from './parcelHandover.types';

function toBody(params?: JsonValue): JsonObject {
  if (params && typeof params === 'object' && !Array.isArray(params)) {
    return params as JsonObject;
  }
  return {};
}

export const parcelApiSource = {
  async getParcels(): Promise<RepositoryResult<Parcel[]>> {
    try {
      const data = await apiClient.get<Parcel[]>('/parcel-handovers');
      return repositorySuccess(data);
    } catch (error) {
      return repositoryFailure(repositoryErrorFromUnknown(error instanceof Error ? error : new Error('Failed to load parcels')));
    }
  },

  async confirmPickup(id: string, otp: string): Promise<RepositoryResult<Parcel>> {
    try {
      const data = await apiClient.post<Parcel>(`/parcel-handovers/${id}/collect`, { otpCode: otp });
      return repositorySuccess(data);
    } catch (error) {
      return repositoryFailure(repositoryErrorFromUnknown(error instanceof Error ? error : new Error('Failed to confirm pickup')));
    }
  },

  async createParcelHandoverRequest(params?: JsonValue) {
    return apiClient.post<JsonValue>('/parcel-handovers', toBody(params));
  },

  async getParcelOtpQr(params?: JsonValue) {
    const items = await apiClient.get<JsonValue[]>('/parcel-handovers');
    const id = String(toBody(params).id ?? '');
    return id ? items.find((i) => typeof i === 'object' && i !== null && !Array.isArray(i) && (i as JsonObject).id === id) ?? items : items;
  },

  async confirmParcelPickup(params?: JsonValue) {
    const body = toBody(params);
    const id = String(body.id ?? body.parcelId ?? '');
    return apiClient.post<JsonValue>(`/parcel-handovers/${id}/collect`, body);
  },
};
