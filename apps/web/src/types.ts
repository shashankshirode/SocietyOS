export type PackageTemplateCode =
  | 'FREE_LAUNCH'
  | 'STARTER'
  | 'GROWTH'
  | 'PRO'
  | 'FULL_ENTERPRISE';

export interface MembershipSummary {
  societyId: string;
  societyCode?: string;
  societyName?: string;
  unitId?: string;
  unitLabel?: string;
  role: string;
  isHouseholdAdmin?: boolean;
}

export interface AuthSession {
  userId: string;
  name: string;
  role: string;
  availableRoles: string[];
  memberships?: MembershipSummary[];
  isPlatformAdmin: boolean;
  societyId?: string;
  societyName?: string;
  token: string;
  refreshToken?: string;
  expiresAt?: string;
}

export interface PlatformDashboard {
  totalSocieties: number;
  activeSocieties: number;
  activeUsers: number;
  openSupportTickets: number;
  activeAlerts: number;
  pendingOnboardingDrafts: number;
  systemHealth: string;
  lastUpdatedAt: string;
}

export interface PlatformSociety {
  id: string;
  slug: string;
  code?: string;
  name: string;
  legal_name?: string;
  category?: string;
  address_line1?: string;
  city: string;
  state: string;
  pincode?: string;
  total_units: number;
  unit_count?: number;
  member_count?: number;
  is_publicly_discoverable: boolean;
  is_verified: boolean;
  status: 'PENDING' | 'ACTIVE' | 'SUSPENDED' | 'EXPIRED' | 'ARCHIVED';
  plan_code: string;
}

export interface SocietyAdminUser {
  membership_id: string;
  user_id: string;
  full_name: string;
  phone_e164: string;
  email?: string;
  role: string;
  status: string;
  created_at?: string;
}

export interface SocietyFeatureFlag {
  id: string;
  societyId?: string | null;
  flagKey: string;
  enabled: boolean;
  category?: string;
  description?: string;
  auditNote?: string;
}

export interface FeatureEntitlementItem {
  flagKey: string;
  title: string;
  description: string;
  category: string;
  minimumTier: string;
  enabled: boolean;
  clientAliases: string[];
  auditNote?: string;
}

export interface SocietyEntitlements {
  societyId: string;
  societyName: string;
  planCode: string;
  enabledCount: number;
  missingCount: number;
  totalCount: number;
  enabledFeatures: FeatureEntitlementItem[];
  missingFeatures: FeatureEntitlementItem[];
  allFeatures: FeatureEntitlementItem[];
  flagsMap: Record<string, boolean>;
}

export interface InviteAdminResponse {
  membershipId: string;
  userId: string;
  societyId: string;
  phone: string;
  fullName: string;
  role: string;
  status: string;
}

export interface SocietyDetailResponse extends PlatformSociety {
  admins: SocietyAdminUser[];
  features: SocietyFeatureFlag[];
  entitlements?: SocietyEntitlements;
}

export interface OnboardingDraft {
  id: string;
  society_name: string;
  society_type: string;
  city: string;
  state: string;
  address?: string;
  number_of_towers_wings: number;
  approximate_unit_count: number;
  primary_contact_name: string;
  primary_contact_mobile: string;
  primary_contact_email: string;
  initial_admin_email: string;
  launch_mode: string;
  enabled_module_template: string;
  notes?: string;
  status: 'DRAFT' | 'REVIEW' | 'READY_TO_ACTIVATE' | 'ACTIVATED' | 'REJECTED';
  created_society_id?: string | null;
  created_at: string;
}

export interface PublicSocietyItem {
  id: string;
  name: string;
  city: string;
  state: string;
  category: string;
  totalUnits: number;
  isVerified: boolean;
}

export interface CreateOnboardingPayload {
  societyName: string;
  societyType: string;
  city: string;
  state: string;
  address?: string;
  numberOfTowersWings: number;
  approximateUnitCount: number;
  primaryContactName: string;
  primaryContactMobile: string;
  primaryContactEmail: string;
  initialAdminEmail: string;
  enabledModuleTemplate: PackageTemplateCode;
  notes?: string;
}

export interface ActivationResult {
  activated: boolean;
  societyId: string;
  slug: string;
  name: string;
  adminUserId: string;
  adminMobile: string;
  adminRole: string;
  packageTemplate: string;
  towersCreated: number;
  glAccountsSeeded: number;
}
