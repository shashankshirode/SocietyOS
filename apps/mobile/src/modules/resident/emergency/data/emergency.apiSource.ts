import { apiClient } from '../../../../core/api/apiClient';
import { apiEndpoints } from '../../../../core/api/apiEndpoints';
import { repositoryErrorFromUnknown, repositoryFailure, repositorySuccess, type RepositoryResult } from '../../../../core/repositories/repository.types';
import type { EmergencyContact } from '../../../../shared/types/emergency.types';
import type { EmergencyContactDto } from './emergency.dto';
import { mapEmergencyContactDtoToDomain } from './emergency.mapper';

export const emergencyApiSource = {
  async contacts(): Promise<RepositoryResult<EmergencyContact[]>> {
    try {
      const dtos = await apiClient.get<EmergencyContactDto[]>(apiEndpoints.emergencies.active);
      return repositorySuccess(dtos.map(mapEmergencyContactDtoToDomain));
    } catch (error) {
      return repositoryFailure(repositoryErrorFromUnknown(error as Error));
    }
  },

  async triggerSosAlert(params?: JsonValue) {
    const body = (params && typeof params === 'object' && !Array.isArray(params) ? params : {}) as Record<string, string>;
    return apiClient.post<JsonValue>('/emergency/incidents', { emergencyType: 'SECURITY_SOS', ...body });
  },

  async triggerMedicalEmergency(params?: JsonValue) {
    const body = (params && typeof params === 'object' && !Array.isArray(params) ? params : {}) as Record<string, string>;
    return apiClient.post<JsonValue>('/emergency/incidents', { emergencyType: 'MEDICAL', ...body });
  },

  async triggerFireAlert(params?: JsonValue) {
    const body = (params && typeof params === 'object' && !Array.isArray(params) ? params : {}) as Record<string, string>;
    return apiClient.post<JsonValue>('/emergency/incidents', { emergencyType: 'FIRE', ...body });
  },

  async triggerLiftStuckAlert(params?: JsonValue) {
    const body = (params && typeof params === 'object' && !Array.isArray(params) ? params : {}) as Record<string, string>;
    return apiClient.post<JsonValue>('/emergency/incidents', { emergencyType: 'LIFT_STUCK', ...body });
  },

  async acknowledgeEmergencyAlert(params?: JsonValue) {
    const body = (params && typeof params === 'object' && !Array.isArray(params) ? params : {}) as Record<string, string>;
    const id = body.incidentId ?? body.id ?? '';
    return apiClient.post<JsonValue>(`/emergency/incidents/${id}/acknowledge`, body);
  },

  async getIncidentTimeline(_params?: JsonValue) {
    return apiClient.get<JsonValue>('/emergency/incidents');
  },

  async submitSeniorDailyCheckIn(params?: JsonValue) {
    const body = (params && typeof params === 'object' && !Array.isArray(params) ? params : {}) as Record<string, string>;
    const profileId = body.profileId ?? body.id ?? '';
    return apiClient.post<JsonValue>(`/safety/senior-care/${profileId}/check-in`, body);
  },

  async listEmergencyVolunteers(_params?: JsonValue) {
    return apiClient.get<JsonValue>('/emergency/volunteers');
  },
};

