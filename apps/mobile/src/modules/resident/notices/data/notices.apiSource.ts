import { apiClient } from '../../../../core/api/apiClient';
import type { JsonObject } from '../../../../core/api/api.types';
import type { NoticeWorkflowParams } from './notices.mockSource';

function toBody(params?: NoticeWorkflowParams): JsonObject {
  return (params ?? {}) as JsonObject;
}

export class NoticesApiSource {
  async createNoticeDraft(params?: NoticeWorkflowParams) {
    return apiClient.post<JsonValue>('/admin/notices', { ...toBody(params), status: 'DRAFT' });
  }
  async updateNoticeAudience(params?: NoticeWorkflowParams) {
    return apiClient.post<JsonValue>('/admin/notices', toBody(params));
  }
  async publishNotice(params?: NoticeWorkflowParams) {
    const body = toBody(params);
    const id = String(body.noticeId ?? body.id ?? '');
    return id ? apiClient.post<JsonValue>(`/admin/notices/${id}/publish`, body) : apiClient.post<JsonValue>('/admin/notices', body);
  }
  async markNoticeRead(params?: NoticeWorkflowParams) {
    const body = toBody(params);
    const id = String(body.noticeId ?? body.id ?? '');
    return apiClient.post<JsonValue>(`/notices/${id}/acknowledge`, body);
  }
  async getNoticeAcknowledgementReport(_params?: NoticeWorkflowParams) {
    return apiClient.get<JsonValue>('/notices');
  }
}
