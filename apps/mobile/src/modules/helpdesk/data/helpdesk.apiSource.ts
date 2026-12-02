import { apiClient } from '../../../core/api/apiClient';
import { repositoryErrorFromUnknown, repositoryFailure, repositorySuccess, type RepositoryResult } from '../../../core/repositories/repository.types';
import type { FaqItem } from '../../../shared/types/helpdesk.types';

export const helpdeskApiSource = {
  async faqs(): Promise<RepositoryResult<FaqItem[]>> {
    try {
      const data = await apiClient.get<FaqItem[]>('/helpdesk/faqs');
      return repositorySuccess(data);
    } catch (error) {
      return repositoryFailure(repositoryErrorFromUnknown(error instanceof Error ? error : new Error('Failed to load helpdesk FAQs')));
    }
  },
};
