import type { PackageTemplateCode } from './types';

export const CANONICAL_PLANS: ReadonlyArray<PackageTemplateCode> = [
  'FREE_LAUNCH',
  'STARTER',
  'GROWTH',
  'PRO',
  'FULL_ENTERPRISE',
];

export function normalizePlanCode(raw?: string | null): PackageTemplateCode {
  const upper = (raw ?? '').trim().toUpperCase();
  if (upper === 'ENTERPRISE' || upper === 'FULL_ENTERPRISE' || upper === 'GATED_APARTMENT') {
    return 'FULL_ENTERPRISE';
  }
  if (upper === 'PRO' || upper === 'PROFESSIONAL') {
    return 'PRO';
  }
  if (upper === 'GROWTH') {
    return 'GROWTH';
  }
  if (upper === 'STARTER' || upper === 'BASIC') {
    return 'STARTER';
  }
  return 'FREE_LAUNCH';
}

const PLAN_LABELS: Record<string, string> = {
  FREE_LAUNCH: 'Free Launch',
  STARTER: 'Starter',
  BASIC: 'Starter',
  GROWTH: 'Growth',
  PRO: 'Professional',
  PROFESSIONAL: 'Professional',
  FULL_ENTERPRISE: 'Enterprise',
  ENTERPRISE: 'Enterprise',
};

export function formatPlanLabel(raw?: string | null): string {
  const upper = (raw ?? '').trim().toUpperCase();
  return PLAN_LABELS[upper] ?? 'Standard';
}

const STATUS_LABELS: Record<string, string> = {
  ACTIVE: 'Active',
  SUSPENDED: 'Suspended',
  PENDING: 'Pending',
  EXPIRED: 'Expired',
  ARCHIVED: 'Archived',
  DRAFT: 'Draft',
  REVIEW: 'Pending Review',
  READY_TO_ACTIVATE: 'Ready to Launch',
  ACTIVATED: 'Provisioned',
  REJECTED: 'Declined',
  OPEN: 'Open',
  IN_PROGRESS: 'In Progress',
  ESCALATED: 'Escalated',
  RESOLVED: 'Resolved',
  CLOSED: 'Closed',
  VERIFIED: 'Verified',
  ACKNOWLEDGED: 'Acknowledged',
  COMPLETED: 'Completed',
  HEALTHY: 'Operational',
  HIGH: 'High',
  MEDIUM: 'Medium',
  LOW: 'Low',
  CRITICAL: 'Critical',
  WARNING: 'Warning',
  INFO: 'Info',
  TOWER: 'Building / Tower',
  WING: 'Wing',
  BLOCK: 'Block',
  PHASE: 'Phase',
  FLOOR: 'Floor',
  ZONE: 'Zone',
  TRIAL: 'Trial',
  PARTIAL_CANCEL: 'Partially Cancelled',
  CANCEL_SCHEDULED: 'Cancel Scheduled',
  PAUSED: 'Paused',
  CANCELLED: 'Cancelled',
  BUG: 'Bug Report',
  ESCALATION: 'Escalation',
  FEATURE_REQUEST: 'Feature Request',
  HARDWARE_ISSUE: 'Hardware Issue',
  BILLING_DISPUTE: 'Billing Query',
  SUPPORT: 'Support',
};

const BILLING_CYCLE_LABELS: Record<string, string> = {
  MONTHLY: 'Monthly',
  QUARTERLY: 'Quarterly',
  ANNUAL: 'Annual',
  CUSTOM: 'Custom Term',
};

export function formatBillingCycle(raw?: string | null): string {
  const upper = (raw ?? '').trim().toUpperCase();
  return BILLING_CYCLE_LABELS[upper] ?? 'Annual';
}

const SERVICE_TIER_LABELS: Record<string, string> = {
  STANDARD: 'Standard Support SLA',
  PRIORITY: 'Priority Engineering SLA',
  DEDICATED_TAM: 'Dedicated Account Manager',
};

export function formatServiceTier(raw?: string | null): string {
  const upper = (raw ?? '').trim().toUpperCase();
  return SERVICE_TIER_LABELS[upper] ?? 'Standard Support SLA';
}

const SUBSCRIPTION_EVENT_LABELS: Record<string, string> = {
  CREATED: 'Subscription Initialized',
  PLAN_UPDATED: 'Plan & Terms Updated',
  PARTIAL_CANCEL: 'Partial Service Cancellation',
  CANCEL_SCHEDULED: 'Cancellation Scheduled',
  FULL_CANCEL: 'Subscription Cancelled',
  REACTIVATED: 'Subscription Reactivated',
  RENEWED: 'Subscription Renewed',
};

export function formatSubscriptionEventType(raw?: string | null): string {
  const upper = (raw ?? '').trim().toUpperCase();
  return SUBSCRIPTION_EVENT_LABELS[upper] ?? (raw ? raw.replace(/_/g, ' ') : 'Update');
}

export function formatStatusLabel(raw?: string | null): string {
  const upper = (raw ?? '').trim().toUpperCase();
  return STATUS_LABELS[upper] ?? raw ?? 'Unknown';
}

const ROLE_LABELS: Record<string, string> = {
  SUPER_ADMIN: 'Product Owner',
  SOCIETY_ADMIN: 'Society Admin',
  SECRETARY: 'Secretary',
  CHAIRPERSON: 'Chairperson',
  TREASURER: 'Treasurer',
  FACILITY_MANAGER: 'Facility Manager',
  SECURITY_SUPERVISOR: 'Security Supervisor',
  SECURITY_GUARD: 'Security Guard',
  RESIDENT: 'Resident',
  FLAT_OWNER: 'Flat Owner',
};

export function formatRoleLabel(raw?: string | null): string {
  const upper = (raw ?? '').trim().toUpperCase();
  return ROLE_LABELS[upper] ?? raw ?? 'Member';
}

const CATEGORY_LABELS: Record<string, string> = {
  MODULE: 'Resident & Committee',
  HARDWARE: 'Hardware & IoT',
  COMMERCIAL: 'Commercial Control',
  SECURITY: 'Security & Compliance',
  HARDWARE_INTEGRATION: 'Hardware Integration',
  TECHNICAL: 'Technical Support',
  BILLING: 'Billing & Finance',
  ONBOARDING: 'Onboarding Desk',
  GATE_SECURITY: 'Gate & Security',
  BILLING_LEDGER: 'Billing & Ledger',
  DOCUMENTS_VAULT: 'Documents & Vault',
  HARDWARE_ANPR: 'ANPR & Barriers',
  APP_UI: 'Mobile App UI',
  GENERAL: 'General Portal',
};

export function formatCategoryLabel(raw?: string | null): string {
  const upper = (raw ?? '').trim().toUpperCase();
  return CATEGORY_LABELS[upper] ?? (raw ? raw.replace(/_/g, ' ') : 'General');
}

const GLOBAL_FLAG_COPY: Record<string, { title: string; description: string; group: string }> = {
  'commercialHidden.pricingPage': {
    title: 'Conceal Subscription Pricing Page',
    description: 'Keeps external plan pricing tables hidden across public & resident portals during complimentary rollout.',
    group: 'Commercial Rollout',
  },
  'commercialHidden.subscriptionBillingUI': {
    title: 'Hide SaaS Subscription & Billing Menus',
    description: 'Suppresses platform SaaS invoice and subscription renewal menus inside society committee apps.',
    group: 'Commercial Rollout',
  },
  'commercialHidden.upgradePrompts': {
    title: 'Suppress In-App Upgrade Banners',
    description: 'Disables tier upgrade callouts for locked add-ons so residents see clean feature availability states.',
    group: 'Commercial Rollout',
  },
};

export function formatGlobalFlag(flagKey: string, fallbackDesc?: string) {
  const mapped = GLOBAL_FLAG_COPY[flagKey];
  if (mapped) return mapped;
  const cleanTitle = flagKey
    .split('.')
    .pop()!
    .replace(/([A-Z])/g, ' $1')
    .replace(/[_-]+/g, ' ')
    .replace(/^\w/, (c) => c.toUpperCase())
    .trim();
  return {
    title: cleanTitle || 'Platform Control',
    description: fallbackDesc || 'Platform-wide operational feature switch.',
    group: 'Platform Controls',
  };
}

export function formatFeatureDisplay(
  flagKey: string,
  rawTitle?: string | null,
  rawDescription?: string | null,
): { title: string; description: string } {
  const globalMatch = GLOBAL_FLAG_COPY[flagKey];
  if (globalMatch) {
    return {
      title: globalMatch.title,
      description: rawDescription?.trim() || globalMatch.description,
    };
  }
  const titleCandidate = (rawTitle ?? '').trim();
  const looksLikeRawKey =
    !titleCandidate || titleCandidate === flagKey || /^[a-zA-Z0-9_]+\.[a-zA-Z0-9_.]+$/.test(titleCandidate);
  if (looksLikeRawKey) {
    const formatted = formatGlobalFlag(flagKey, rawDescription ?? undefined);
    return { title: formatted.title, description: formatted.description };
  }
  return {
    title: titleCandidate,
    description: rawDescription?.trim() || 'Society module capability.',
  };
}

export function formatTierMinLabel(tier?: string | null): string {
  const norm = normalizePlanCode(tier);
  if (norm === 'FULL_ENTERPRISE') return 'Enterprise Tier';
  if (norm === 'FREE_LAUNCH') return 'All Packages';
  return `${formatPlanLabel(norm)}+`;
}
