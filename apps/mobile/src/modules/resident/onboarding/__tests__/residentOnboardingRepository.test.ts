import { ResidentOnboardingMockSource } from '../data/residentOnboarding.mockSource';
import { ResidentOnboardingApiSource } from '../data/residentOnboarding.apiSource';
import { apiClient } from '../../../../core/api/apiClient';

jest.mock('../../../../core/api/apiClient', () => ({
  apiClient: {
    get: jest.fn(),
  },
}));

describe('ResidentOnboardingMockSource', () => {
  const mockSource = new ResidentOnboardingMockSource();

  it('returns all mock societies when search query is empty', async () => {
    const results = await mockSource.searchSocieties('');
    expect(results.length).toBeGreaterThan(0);
    expect(results[0]).toHaveProperty('name');
    expect(results[0]).toHaveProperty('city');
  });

  it('filters societies by name case-insensitively', async () => {
    const results = await mockSource.searchSocieties('greenwood');
    expect(results.length).toBeGreaterThan(0);
    expect(results.every((s) => s.name.toLowerCase().includes('greenwood'))).toBe(true);
  });

  it('filters societies by city case-insensitively', async () => {
    const results = await mockSource.searchSocieties('pune');
    expect(results.length).toBeGreaterThan(0);
    expect(results.every((s) => s.city.toLowerCase().includes('pune') || s.name.toLowerCase().includes('pune'))).toBe(true);
  });

  it('returns empty array when query does not match', async () => {
    const results = await mockSource.searchSocieties('xyz-nonexistent-community-999');
    expect(results).toEqual([]);
  });
});

describe('ResidentOnboardingApiSource', () => {
  const apiSource = new ResidentOnboardingApiSource();
  const mockGet = apiClient.get as jest.Mock;

  beforeEach(() => {
    jest.clearAllMocks();
  });

  it('calls apiClient.get with correct endpoint and parameters and maps DTOs', async () => {
    const mockApiResponse = {
      items: [
        {
          id: 'test-id-1',
          name: 'Greenwood Heights',
          city: 'Pune',
          state: 'Maharashtra',
          category: 'Residential Community',
          totalUnits: 180,
          imageUrl: 'https://example.com/society.png',
          isVerified: true,
        },
      ],
      page: 0,
      size: 20,
      totalElements: 1,
      totalPages: 1,
      hasNext: false,
      hasPrevious: false,
    };
    mockGet.mockResolvedValueOnce(mockApiResponse);

    const results = await apiSource.searchSocieties('Greenwood', 0, 20);

    expect(mockGet).toHaveBeenCalledWith('/api/v1/public/societies', {
      query: {
        query: 'Greenwood',
        page: 0,
        size: 20,
      },
    });
    expect(results).toHaveLength(1);
    expect(results[0]).toEqual({
      id: 'test-id-1',
      name: 'Greenwood Heights',
      city: 'Pune',
      state: 'Maharashtra',
      category: 'Residential Community',
      totalUnits: 180,
      imageUrl: 'https://example.com/society.png',
      isVerified: true,
    });
  });

  it('omits empty query parameter when query is blank', async () => {
    mockGet.mockResolvedValueOnce({
      items: [],
      page: 0,
      size: 20,
      totalElements: 0,
      totalPages: 0,
      hasNext: false,
      hasPrevious: false,
    });

    await apiSource.searchSocieties('   ', 0, 20);

    expect(mockGet).toHaveBeenCalledWith('/api/v1/public/societies', {
      query: {
        page: 0,
        size: 20,
      },
    });
  });

  it('propagates API errors cleanly', async () => {
    mockGet.mockRejectedValueOnce(new Error('Network error'));
    await expect(apiSource.searchSocieties('Pune')).rejects.toThrow('Network error');
  });
});
