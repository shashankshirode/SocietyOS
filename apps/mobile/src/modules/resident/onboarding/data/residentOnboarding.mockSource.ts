import { MOCK_SOCIETIES } from './residentOnboarding.mockData';
import type { OnboardingSociety } from './residentOnboarding.types';
import type { ResidentOnboardingRepository } from './residentOnboarding.repository.types';

export class ResidentOnboardingMockSource implements ResidentOnboardingRepository {
  searchSocietiesSync(query = ''): OnboardingSociety[] {
    if (!query.trim()) return MOCK_SOCIETIES;
    const q = query.toLowerCase().trim();
    return MOCK_SOCIETIES.filter(
      (s) =>
        s.name.toLowerCase().includes(q) ||
        s.city.toLowerCase().includes(q) ||
        s.state.toLowerCase().includes(q)
    );
  }

  async searchSocieties(
    query = '',
    _page = 0,
    _size = 20,
    _signal?: AbortSignal
  ): Promise<OnboardingSociety[]> {
    return this.searchSocietiesSync(query);
  }
}

export const residentOnboardingMockSource = new ResidentOnboardingMockSource();
