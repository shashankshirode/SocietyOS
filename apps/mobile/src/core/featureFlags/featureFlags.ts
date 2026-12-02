import * as React from 'react';
import { residentHomeContextStore } from '../../modules/resident/homeContext/state/residentHomeContext.store';
import { getResidentHomeFeatureFlagOverrides } from '../../modules/resident/homeContext/utils/residentHomeContextFeatureFlags';
import {
  getEntitlementsSnapshot,
  subscribeEntitlements,
  syncSocietyEntitlements,
  type FeatureEntitlementItem,
} from './societyEntitlementsStore';

export const featureFlags = {
  coreMvp: {
    residentAuthentication: true,
    residentMemberships: true,
    multiHome: true,
    familyPortability: true,
    rentalDeclaration: true,
    shortStayManagement: false,
    residentDomesticHelp: true,
    residentEmergency: true,
    residentNotifications: true,
    visitorManagement: true,
    guardApp: true,
    complaints: true,
    notices: true,
    maintenanceBilling: true,
    documentVault: true,
    nocRequests: true,
    ownerTenantManagement: true,
    familyMemberManagement: true,
    tenantOnboarding: true,
    tenantDocumentUpload: true,
    tenantAccessPermissionManagement: true,
    staffManagement: true,
    attendanceBasic: true,
    societyOffice: true,
    treasurerDashboard: true,
    facilityDashboard: true,
  },
  advanced: {
    communityMarketplace: true,
    hardwareIntegrationReadiness: false,
    smartAutomation: true,
    advancedAnalytics: false,
    automation: true,
    aiAssistance: true,
    smartComplaintRouting: true,
    automatedNoticeDrafting: true,
    smartDocumentSearch: true,
    billExplanation: true,
    meetingSummary: true,
    maintenanceRiskAlerts: true,
    physicalAutomation: false,
    vendorIntelligence: false,
    collectionIntelligence: false,
    operationsInsights: false,
  },
  commercialHidden: {
    subscriptionBillingUI: false,
    pricingPage: false,
    upgradePrompts: false,
  },
  realIntegrations: {
    realPayments: false,
    realNotifications: false,
    realFileUpload: false,
    realBiometricIntegration: false,
  },
};


export const defaultFeatureFlags = {
  ...featureFlags.coreMvp,
  ...featureFlags.advanced,
  ...featureFlags.commercialHidden,
  ...featureFlags.realIntegrations,
  
  
  residentMessenger: true,
  publicResidentDirectory: true,
  controlledGroupChat: true,
  parking: true,
  visitorParking: true,
  visitorExitAssurance: true,
  visitorOverstayAlerts: true,
  visitorExpectedExitTime: true,
  visitorExitEscalation: true,
  wrongParkingReports: true,
  rfidReadiness: true,
  anprReadiness: true,
  facilityBooking: true,
  guestRoomBooking: true,
  facilityDeposits: true,
  facilityQrCheckIn: true,
  facilityAdminApproval: true,
  vendorManagement: true,
  amcManagement: true,
  assetManagement: true,
  inventoryManagement: true,
  purchaseRequests: true,
  vendorScorecards: true,
  complianceExpiryDashboard: true,
  governance: true,
  meetingRecords: true,
  polls: true,
  resolutionTracker: true,
  proxyAuthorization: true,
  ownerOnlyVoting: true,
  committeeElection: true,
  eVoting: false,
  legalNoticeTracker: true,
  governanceAuditLogs: true,
  predictiveMaintenance: true,
  biometricAttendanceIntegration: true,
  hardwareIntegration: true,
  
  
  societySetup: true,
  unitMaster: true,
  profileSettings: true,
  darkMode: true,
  pushNotificationsFrontend: true,
  cameraCaptureFrontend: true,
  documentPickerFrontend: true,
  ownerTenantHistory: true,
  occupancyHistory: true,
  residentDocumentArchive: true,
  moveInMoveOutLogistics: true,
  moveOutNocMandatory: true,
  privacyDirectory: true,
  parcelHandover: true,
  digitalNocRequests: true,
  certificateRequests: true,
  societyRulesAcknowledgement: true,
  parkingVehicles: true,
  vendorAmcAssets: true,
  renovationWorkflow: true,
  agmSgmMeetings: true,
  advancedReports: true,
  attendanceDeviceSyncReadiness: true,
  staffShiftRoster: true,
  attendanceCorrectionWorkflow: true,
  seniorCitizenCare: true,
  emergencyVolunteers: true,
  marketplace: true,
  societyHealthScore: true,
  hardwareIntegrationReadiness: true,
  cctvAccessPlaceholder: true,
  anprRfidIntegrationReadiness: true,
  boomBarrierReadiness: true,
  smartMetersReadiness: true,
  evChargingReadiness: true,
  eVotingPlaceholder: true,
  trialExpiryWarnings: false,
  lockedFeatureBadges: false,
  realNotificationsBackend: false,
  realHardwareControl: false,
  realSmartAutomationEngine: false,

  
  societyOfficeMode: true,
  adminUnitMaster: true,
  adminResidentDirectory: true,
  adminPendingApprovals: true,
  adminNoticeControl: true,
  adminComplaintControl: true,
  adminAuditLogs: true,
  chargeHeadManagement: true,
  billingCycleManagement: true,
  manualPaymentEntry: true,
  flatLedger: true,
  defaulterReport: true,
  bankReconciliation: false,
  financialReports: false,
  exportCenter: false,
  adjustmentEntry: true,
  featureConfigurationUI: false,

  
  domesticHelpManagement: true,
  staffAttendance: true,
  manualAttendanceEntry: true,
  attendanceCorrections: true,
  attendanceReports: true,
  biometricDeviceManagement: false,
  vendorAttendanceVerification: true,
  staffIdCard: false,
  attendanceExport: false,

  
  interFlatIssues: false,
  disputeMediation: false,
  facilityInspectionForDisputes: false,
  ruleLibrary: false,
  ruleAcknowledgement: false,
  adminRuleAcknowledgementReport: false,
  ruleViolationPlaceholder: false,
  penaltyReadinessPlaceholder: false,
  realPenaltyBilling: false,
  realEvidenceUpload: false,
  realNeighbourNotifications: false,

  
  complianceOperations: false,
  wasteCompliance: false,
  housekeepingCompliance: false,
  liftSafetyManagement: false,
  fireSafetyManagement: false,
  complianceCalendar: false,
  complianceReports: false,
  complianceAuditLogs: false,
  wasteViolationPlaceholder: false,
  realWastePenaltyBilling: false,
  realCertificateUpload: false,
  realFireAlarmIntegration: false,
  realLiftHardwareIntegration: false,
  realComplianceExport: false,

  
  marketplaceListings: true,
  residentSkillDirectory: true,
  residentServiceListings: true,
  borrowLendCommunityItems: true,
  lostAndFound: true,
  verifiedVendorListingsPlaceholder: true,
  marketplaceModeration: true,
  communityMarketplaceAuditLogs: true,
  realMarketplacePayments: false,
  realVendorOnboarding: false,
  realListingImageUpload: false,
  realMarketplaceDelivery: false,
  publicContactDetails: false,

  
  superAdminConsole: false,
  platformDashboard: false,
  platformSocietyManagement: false,
  platformSocietyOnboarding: false,
  platformFeatureFlagManagement: false,
  hiddenCommercialControls: false,
  platformSupportConsole: false,
  platformUsageAnalytics: false,
  platformModuleAdoptionAnalytics: false,
  platformSocietyHealthOverview: false,
  platformOperationalAlerts: false,
  platformIntegrationStatusPlaceholder: false,
  platformNotificationStatusPlaceholder: false,
  platformDataExportPlaceholder: false,
  platformImpersonationPlaceholder: false,
  platformReleaseRolloutPlaceholder: false,

  
  deviceRegistry: true,
  gateHardwareReadiness: true,
  boomBarrierPlaceholder: true,
  smartMeterReadiness: true,
  biometricConnectorAlignment: true,
  hardwareSyncLogs: true,
  hardwareEventLogs: true,
  hardwareAuditLogs: true,
  realRfidIntegration: false,
  realAnprIntegration: false,
  realBoomBarrierControl: false,
  realCctvStreaming: false,
  realSmartMeterConnector: false,
  realEvChargingConnector: false,
  realHardwareCommandExecution: false,
} as const;

export type FeatureFlags = typeof defaultFeatureFlags;
export type FeatureFlagKey = keyof FeatureFlags;

const BACKEND_TO_CLIENT_FLAG_MAP: Record<string, readonly FeatureFlagKey[]> = {
  'resident.visitorPasses': ['visitorManagement', 'parcelHandover'],
  'resident.complaints': ['complaints'],
  'resident.billing': ['maintenanceBilling'],
  'resident.notices': ['notices'],
  'resident.facilityBooking': ['facilityBooking', 'guestRoomBooking', 'facilityDeposits', 'facilityQrCheckIn'],
  'resident.documents': ['documentVault', 'residentDocumentArchive'],
  'resident.noc': ['nocRequests', 'digitalNocRequests'],
  'resident.parking': ['parking', 'parkingVehicles', 'visitorParking'],
  'workforce.attendance': ['staffAttendance', 'domesticHelpManagement'],
  'resident.governance': ['governance', 'polls', 'meetingRecords', 'resolutionTracker', 'committeeElection', 'agmSgmMeetings'],
  'resident.emergency': ['residentEmergency'],
  'community.marketplace': ['communityMarketplace', 'marketplace'],
  'hardware.universalAdapters': [
    'hardwareIntegration',
    'hardwareIntegrationReadiness',
    'deviceRegistry',
    'gateHardwareReadiness',
    'anprReadiness',
    'rfidReadiness',
    'boomBarrierPlaceholder',
    'smartMeterReadiness',
  ],
};

function expandServerFlagOverrides(flagsMap: Record<string, boolean>): Partial<Record<FeatureFlagKey, boolean>> {
  const overrides: Partial<Record<FeatureFlagKey, boolean>> = {};
  for (const [key, enabled] of Object.entries(flagsMap)) {
    if (key in defaultFeatureFlags) {
      overrides[key as FeatureFlagKey] = enabled;
    }
    const mapped = BACKEND_TO_CLIENT_FLAG_MAP[key];
    if (mapped) {
      for (const clientKey of mapped) {
        overrides[clientKey] = enabled;
      }
    }
  }
  return overrides;
}

const OFFLINE_CATALOG_META: ReadonlyArray<{
  flagKey: string;
  clientKey: FeatureFlagKey;
  title: string;
  description: string;
  category: string;
  minimumTier: string;
}> = [
  { flagKey: 'resident.visitorPasses', clientKey: 'visitorManagement', title: 'Visitor & Gate Passes', description: 'Pre-approved QR gate passes, deliveries & security entry logs.', category: 'MODULE', minimumTier: 'STARTER' },
  { flagKey: 'resident.complaints', clientKey: 'complaints', title: 'Helpdesk & Complaints', description: 'Resident issue ticketing, SLA tracking & proof of resolution.', category: 'MODULE', minimumTier: 'STARTER' },
  { flagKey: 'resident.billing', clientKey: 'maintenanceBilling', title: 'Maintenance Billing & Ledger', description: 'Monthly dues, receipts & society accounting ledger.', category: 'MODULE', minimumTier: 'STARTER' },
  { flagKey: 'resident.notices', clientKey: 'notices', title: 'Notice Board & Broadcasts', description: 'Official circulars and community announcements.', category: 'MODULE', minimumTier: 'STARTER' },
  { flagKey: 'resident.facilityBooking', clientKey: 'facilityBooking', title: 'Clubhouse & Facility Booking', description: 'Amenity slot reservations, deposits & availability.', category: 'MODULE', minimumTier: 'GROWTH' },
  { flagKey: 'resident.documents', clientKey: 'documentVault', title: 'Society Document Vault', description: 'Bylaws, AGM minutes & share certificate repository.', category: 'MODULE', minimumTier: 'GROWTH' },
  { flagKey: 'resident.noc', clientKey: 'nocRequests', title: 'NOC & Move-In Workflows', description: 'Move-in/move-out permissions & digital NOC approvals.', category: 'MODULE', minimumTier: 'GROWTH' },
  { flagKey: 'resident.parking', clientKey: 'parking', title: 'Parking & Vehicle Registry', description: 'Slot allocation & resident vehicle directory.', category: 'MODULE', minimumTier: 'GROWTH' },
  { flagKey: 'workforce.attendance', clientKey: 'staffAttendance', title: 'Staff & Domestic Help Registry', description: 'Housekeeping, guard & domestic staff attendance tracking.', category: 'MODULE', minimumTier: 'GROWTH' },
  { flagKey: 'resident.governance', clientKey: 'governance', title: 'Governance, AGM & Polls', description: 'Committee resolutions, elections & society voting.', category: 'MODULE', minimumTier: 'GROWTH' },
  { flagKey: 'resident.emergency', clientKey: 'residentEmergency', title: 'Emergency SOS & Panic Alerts', description: 'One-tap panic button and responder escalation.', category: 'MODULE', minimumTier: 'PRO' },
  { flagKey: 'community.marketplace', clientKey: 'communityMarketplace', title: 'Community Marketplace', description: 'Verified resident listings & neighborhood marketplace.', category: 'MODULE', minimumTier: 'PRO' },
  { flagKey: 'hardware.universalAdapters', clientKey: 'hardwareIntegrationReadiness', title: 'ANPR, Boom Barrier & IoT Hardware', description: 'Automated gate barriers, ANPR cameras & smart meters.', category: 'HARDWARE', minimumTier: 'FULL_ENTERPRISE' },
];

export function useFeatureFlags() {
  const activeHome = React.useSyncExternalStore(
    residentHomeContextStore.subscribe,
    residentHomeContextStore.getActiveContext,
    residentHomeContextStore.getActiveContext
  );
  const entitlements = React.useSyncExternalStore(
    subscribeEntitlements,
    getEntitlementsSnapshot,
    getEntitlementsSnapshot
  );

  React.useEffect(() => {
    void syncSocietyEntitlements(false);
  }, []);

  const refetch = React.useCallback(async () => {
    await syncSocietyEntitlements(true);
  }, []);

  const serverOverrides = React.useMemo(
    () => expandServerFlagOverrides(entitlements.flagsMap),
    [entitlements.flagsMap]
  );

  const runtimeFeatureFlags: Record<FeatureFlagKey, boolean> = React.useMemo(
    () => ({
      ...defaultFeatureFlags,
      ...getResidentHomeFeatureFlagOverrides(activeHome),
      ...serverOverrides,
    }),
    [activeHome, serverOverrides]
  );

  const resolvedCatalog = React.useMemo((): {
    enabledFeatures: FeatureEntitlementItem[];
    missingFeatures: FeatureEntitlementItem[];
    allFeatures: FeatureEntitlementItem[];
  } => {
    if (entitlements.allFeatures.length > 0) {
      return {
        enabledFeatures: entitlements.enabledFeatures,
        missingFeatures: entitlements.missingFeatures,
        allFeatures: entitlements.allFeatures,
      };
    }
    const fallbackAll: FeatureEntitlementItem[] = OFFLINE_CATALOG_META.map((item) => ({
      flagKey: item.flagKey,
      title: item.title,
      description: item.description,
      category: item.category,
      minimumTier: item.minimumTier,
      enabled: Boolean(runtimeFeatureFlags[item.clientKey]),
      clientAliases: [String(item.clientKey)],
    }));
    return {
      enabledFeatures: fallbackAll.filter((f) => f.enabled),
      missingFeatures: fallbackAll.filter((f) => !f.enabled),
      allFeatures: fallbackAll,
    };
  }, [entitlements.allFeatures, entitlements.enabledFeatures, entitlements.missingFeatures, runtimeFeatureFlags]);

  return {
    flags: runtimeFeatureFlags,
    isEnabled: (flag: FeatureFlagKey) => Boolean(runtimeFeatureFlags[flag]),
    planCode: entitlements.planCode ?? 'FREE_LAUNCH',
    societyName: entitlements.societyName ?? activeHome.societyName ?? 'SocietyOS',
    enabledFeatures: resolvedCatalog.enabledFeatures,
    missingFeatures: resolvedCatalog.missingFeatures,
    allFeatures: resolvedCatalog.allFeatures,
    isLoading: entitlements.isLoading,
    error: entitlements.error,
    refetch,
  };
}
