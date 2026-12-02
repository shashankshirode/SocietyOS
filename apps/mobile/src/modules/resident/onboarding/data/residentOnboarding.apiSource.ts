import { apiClient } from '../../../../core/api/apiClient';
import { includeWhenPresent } from '../../../../shared/utils/presentProperty';
import type { OnboardingSociety } from './residentOnboarding.types';
import type { ResidentOnboardingRepository } from './residentOnboarding.repository.types';

interface ApiSocietyItem {
  id: string;
  name: string;
  city: string;
  state: string;
  category: string;
  totalUnits: number;
  imageUrl?: string;
  isVerified: boolean;
}

interface PagedSocietyResponse {
  items: ApiSocietyItem[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
  hasNext: boolean;
  hasPrevious: boolean;
}

function mapApiSociety(item: ApiSocietyItem): OnboardingSociety {
  return {
    id: item.id,
    name: item.name,
    city: item.city,
    state: item.state,
    category: item.category,
    totalUnits: item.totalUnits,
    ...(item.imageUrl != null ? { imageUrl: item.imageUrl } : {}),
    isVerified: item.isVerified,
  };
}

export class ResidentOnboardingApiSource implements ResidentOnboardingRepository {
  async searchSocieties(
    query = '',
    page = 0,
    size = 20,
    signal?: AbortSignal
  ): Promise<OnboardingSociety[]> {
    const q = query.trim() || undefined;
    const data = await apiClient.get<PagedSocietyResponse>('/api/v1/public/societies', {
      query: {
        ...(q != null ? { query: q } : {}),
        page,
        size,
      },
      ...includeWhenPresent('signal', signal),
    });
    return data.items.map(mapApiSociety);
  }
}

export const residentOnboardingApiSource = new ResidentOnboardingApiSource();
