import { apiClient } from '../../../core/api/apiClient';
import { repositoryErrorFromUnknown, repositoryFailure, repositorySuccess, type RepositoryResult } from '../../../core/repositories/repository.types';
import type { AutomationController } from './smartAutomation.types';

export const smartAutomationApiSource = {
  async getControllers(): Promise<RepositoryResult<AutomationController[]>> {
    try {
      const data = await apiClient.get<AutomationController[]>('/automation/rules');
      return repositorySuccess(data);
    } catch (error) {
      return repositoryFailure(repositoryErrorFromUnknown(error instanceof Error ? error : new Error('Failed to load automation controllers')));
    }
  },

  async toggleController(id: string): Promise<RepositoryResult<AutomationController>> {
    try {
      const updated = await apiClient.put<AutomationController>('/admin/features', { flagKey: id, enabled: true, category: 'AUTOMATION' });
      return repositorySuccess(updated);
    } catch (error) {
      return repositoryFailure(repositoryErrorFromUnknown(error instanceof Error ? error : new Error('Failed to toggle automation controller')));
    }
  },
};
