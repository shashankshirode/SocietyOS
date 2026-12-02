import { apiClient } from '../../../core/api/apiClient';
import type { JsonObject } from '../../../core/api/api.types';

export const workforceRepository = {
  listStaff: () => apiClient.get<JsonValue[]>('/staff'),
  createStaff: (body: JsonObject) => apiClient.post<JsonValue>('/staff', body),
  checkInStaff: (staffId: string, gateName?: string) =>
    apiClient.post<JsonValue>(`/staff/${staffId}/check-in`, gateName ? { gateName } : {}),
  checkOutStaff: (staffId: string) => apiClient.post<JsonValue>(`/staff/${staffId}/check-out`, {}),
  listAttendancePunches: () => apiClient.get<JsonValue[]>('/attendance/punches'),
};

export default workforceRepository;
