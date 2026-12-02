import { act, renderHook } from '@testing-library/react-native';
import { apiClient } from '../../api/apiClient';
import { setCurrentSession, clearCurrentSession } from '../../auth/sessionStore';
import { useFeatureFlags } from '../featureFlags';
import { resetEntitlementsState, syncSocietyEntitlements } from '../societyEntitlementsStore';

jest.mock('../../api/apiClient', () => ({
  apiClient: {
    get: jest.fn(),
  },
}));

jest.mock('../../config/runtimePolicy', () => ({
  runtimePolicy: {
    isApiMode: () => true,
    isProduction: () => false,
    isMockMode: () => false,
    getDataMode: () => 'api',
    assertDemoAllowed: jest.fn(),
  },
}));

describe('Multi-society feature entitlements sync', () => {
  beforeEach(async () => {
    jest.clearAllMocks();
    resetEntitlementsState();
    await clearCurrentSession();
  });

  it('hydrates STARTER included vs missing features from /features/my and updates mobile feature flags', async () => {
    (apiClient.get as jest.Mock).mockResolvedValue({
      societyId: 'soc-rohan-ananta',
      societyName: 'Rohan Ananta',
      planCode: 'STARTER',
      enabledCount: 4,
      missingCount: 2,
      totalCount: 6,
      enabledFeatures: [
        {
          flagKey: 'resident.visitorPasses',
          title: 'Visitor & Gate Passes',
          description: 'Gate pass management',
          category: 'MODULE',
          minimumTier: 'STARTER',
          enabled: true,
          clientAliases: ['visitorManagement'],
        },
      ],
      missingFeatures: [
        {
          flagKey: 'resident.facilityBooking',
          title: 'Clubhouse & Facility Booking',
          description: 'Amenity reservations',
          category: 'MODULE',
          minimumTier: 'GROWTH',
          enabled: false,
          clientAliases: ['facilityBooking'],
        },
      ],
      allFeatures: [
        {
          flagKey: 'resident.visitorPasses',
          title: 'Visitor & Gate Passes',
          description: 'Gate pass management',
          category: 'MODULE',
          minimumTier: 'STARTER',
          enabled: true,
          clientAliases: ['visitorManagement'],
        },
        {
          flagKey: 'resident.facilityBooking',
          title: 'Clubhouse & Facility Booking',
          description: 'Amenity reservations',
          category: 'MODULE',
          minimumTier: 'GROWTH',
          enabled: false,
          clientAliases: ['facilityBooking'],
        },
      ],
      flagsMap: {
        'resident.visitorPasses': true,
        visitorManagement: true,
        'resident.facilityBooking': false,
        facilityBooking: false,
        'resident.emergency': false,
        residentEmergency: false,
      },
    });

    await setCurrentSession({
      userId: 'user-rohan-1',
      name: 'Kiran Joshi',
      role: 'SOCIETY_ADMIN',
      isPlatformAdmin: false,
      societyId: 'soc-rohan-ananta',
      societyName: 'Rohan Ananta',
      token: 'jwt-token-rohan',
    });

    await act(async () => {
      await syncSocietyEntitlements(true);
    });

    const { result } = await renderHook(() => useFeatureFlags());

    expect(result.current.planCode).toBe('STARTER');
    expect(result.current.societyName).toBe('Rohan Ananta');
    expect(result.current.isEnabled('visitorManagement')).toBe(true);
    expect(result.current.isEnabled('facilityBooking')).toBe(false);
    expect(result.current.isEnabled('guestRoomBooking')).toBe(false);
    expect(result.current.isEnabled('residentEmergency')).toBe(false);
    expect(result.current.enabledFeatures).toHaveLength(1);
    expect(result.current.missingFeatures).toHaveLength(1);
    expect(result.current.missingFeatures[0]?.minimumTier).toBe('GROWTH');
  });
});
