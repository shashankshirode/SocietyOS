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
  subscription_status?: string | null;
  billing_cycle?: string | null;
  service_tier?: string | null;
  monthly_fee_inr?: number | null;
  current_period_end?: string | null;
  auto_renew?: boolean | null;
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

export interface FeatureCatalogItem {
  flagKey: string;
  title: string;
  description: string;
  category: string;
  minimumTier: PackageTemplateCode | string;
  clientAliases: string[];
  isSystem: boolean;
  sortOrder: number;
  includedPackages: string[];
  updatedAt?: string;
}

export interface SaveFeatureCatalogPayload {
  flagKey?: string;
  title: string;
  description: string;
  category: string;
  minimumTier: PackageTemplateCode;
  syncExistingSocieties: boolean;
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

export interface SocietySubscription {
  id: string;
  society_id: string;
  plan_code: string;
  subscription_status:
    | 'ACTIVE'
    | 'TRIAL'
    | 'PARTIAL_CANCEL'
    | 'CANCEL_SCHEDULED'
    | 'PAUSED'
    | 'CANCELLED'
    | 'EXPIRED';
  billing_cycle: 'MONTHLY' | 'QUARTERLY' | 'ANNUAL' | 'CUSTOM';
  service_tier: 'STANDARD' | 'PRIORITY' | 'DEDICATED_TAM';
  monthly_fee_inr: number;
  max_units_quota: number;
  auto_renew: boolean;
  current_period_start: string;
  current_period_end: string;
  scheduled_cancel_mode?: string | null;
  scheduled_cancel_at?: string | null;
  cancelledModules?: string[];
  suspendedModules?: string[];
  cancellation_reason?: string | null;
  cancelled_by?: string | null;
  cancelled_at?: string | null;
  notes?: string | null;
}

export interface SocietySubscriptionEvent {
  id: string;
  society_id: string;
  subscription_id: string;
  event_type: string;
  previous_status?: string | null;
  new_status?: string | null;
  previous_plan?: string | null;
  new_plan?: string | null;
  affectedModules?: string[];
  effective_mode: string;
  reason?: string | null;
  actor_name: string;
  created_at: string;
}

export interface SocietySubscriptionResponse {
  subscription: SocietySubscription;
  events: SocietySubscriptionEvent[];
  entitlements: SocietyEntitlements;
}

export interface SocietyDetailResponse extends PlatformSociety {
  admins: SocietyAdminUser[];
  features: SocietyFeatureFlag[];
  entitlements?: SocietyEntitlements;
  subscription?: SocietySubscription;
  subscriptionEvents?: SocietySubscriptionEvent[];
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
  buildingNames?: string[];
  buildingNamesText?: string;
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

export interface TicketEvidenceItem {
  id: string;
  fileName: string;
  mimeType: string;
  sizeBytes?: number;
  caption?: string | null;
  dataUri?: string | null;
  uploadedBy: string;
  uploadedAt: string;
}

export interface TicketCommentItem {
  id: string;
  authorName: string;
  authorRole: string;
  message: string;
  createdAt: string;
}

export interface PlatformSupportTicket {
  id: string;
  ticket_number: string;
  society_id?: string | null;
  society_name: string;
  reporter_name: string;
  subject: string;
  issue_type?: string | null;
  description?: string | null;
  steps_to_reproduce?: string | null;
  module_area?: string | null;
  environment_info?: string | null;
  category: string;
  priority: string;
  status: string;
  assigned_to?: string | null;
  escalation_level: number;
  escalation_reason?: string | null;
  resolution_summary?: string | null;
  evidences?: TicketEvidenceItem[];
  comments?: TicketCommentItem[];
  created_at: string;
}

export interface PlatformOperationalAlert {
  id: string;
  society_id?: string | null;
  alert_type: string;
  severity: string;
  title: string;
  description: string;
  source: string;
  status: string;
  created_at: string;
}

export interface PlatformDrBackup {
  id: string;
  backup_label: string;
  backup_type: string;
  size_bytes: number;
  checksum_sha256: string;
  verification_status: string;
  restore_tested_at?: string | null;
  created_by: string;
  created_at: string;
}

export interface PlatformDataExport {
  id: string;
  society_id?: string | null;
  export_type: string;
  date_range_start: string;
  date_range_end: string;
  reason?: string | null;
  requested_by: string;
  status: string;
  completed_at?: string | null;
  created_at: string;
}

export interface SocietyHierarchyNode {
  id: string;
  parentNodeId?: string | null;
  nodeType: string;
  node_type?: string;
  name: string;
  code: string;
  sortOrder: number;
}
