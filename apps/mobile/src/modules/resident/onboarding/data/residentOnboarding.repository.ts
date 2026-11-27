import { createRepository } from '../../../../core/dataSource/repositoryFactory';
import { residentOnboardingMockSource } from './residentOnboarding.mockSource';
import { residentOnboardingApiSource } from './residentOnboarding.apiSource';
import type { ResidentOnboardingRepository } from './residentOnboarding.repository.types';

export const residentOnboardingRepository: ResidentOnboardingRepository = createRepository<
  ResidentOnboardingRepository,
  ResidentOnboardingRepository
>({
  moduleKey: 'residentOnboarding',
  mockRepository: residentOnboardingMockSource,
  apiRepository: residentOnboardingApiSource,
});
