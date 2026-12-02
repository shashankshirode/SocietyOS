import type { OnboardingSociety } from './residentOnboarding.types';

export interface ResidentOnboardingRepository {
  searchSocieties(
    query?: string,
    page?: number,
    size?: number,
    signal?: AbortSignal
  ): Promise<OnboardingSociety[]>;
}
