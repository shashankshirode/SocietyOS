import {
  Boxes,
  Bug,
  Building2,
  Compass,
  Cpu,
  FileCheck2,
  Gift,
  GitFork,
  Grid,
  Hotel,
  Landmark,
  Layers,
  Receipt,
  Shield,
  ShieldCheck,
  Siren,
  Ticket,
  TrendingUp,
  Wallet,
  Wand2,
  Wrench,
  Zap,
  Crown,
} from 'lucide-react';

export function PackageTierIcon({ planCode, size = 15 }: { planCode: string; size?: number }) {
  const normalized = planCode.trim().toUpperCase();
  switch (normalized) {
    case 'FREE_LAUNCH':
    case 'FREE':
      return <Gift size={size} />;
    case 'STARTER':
      return <Shield size={size} />;
    case 'GROWTH':
      return <TrendingUp size={size} />;
    case 'PRO':
    case 'PROFESSIONAL':
      return <Crown size={size} />;
    case 'FULL_ENTERPRISE':
    case 'ENTERPRISE':
    default:
      return <Cpu size={size} />;
  }
}

export function HierarchyNodeIcon({ nodeType, size = 13 }: { nodeType?: string | null; size?: number }) {
  const normalized = (nodeType ?? 'TOWER').trim().toUpperCase();
  switch (normalized) {
    case 'WING':
      return <GitFork size={size} />;
    case 'BLOCK':
      return <Boxes size={size} />;
    case 'PHASE':
      return <Layers size={size} />;
    case 'FLOOR':
      return <Grid size={size} />;
    case 'ZONE':
      return <Compass size={size} />;
    case 'TOWER':
    default:
      return <Building2 size={size} />;
  }
}

export function CategoryIcon({ category, size = 13 }: { category?: string | null; size?: number }) {
  const normalized = (category ?? '').trim().toUpperCase();
  switch (normalized) {
    case 'SECURITY':
    case 'GATE_SECURITY':
      return <ShieldCheck size={size} />;
    case 'FINANCE':
    case 'BILLING':
    case 'BILLING_LEDGER':
      return <Wallet size={size} />;
    case 'GOVERNANCE':
    case 'COMPLIANCE':
      return <Landmark size={size} />;
    case 'HARDWARE':
    case 'HARDWARE_ANPR':
    case 'IOT':
      return <Cpu size={size} />;
    case 'DOCUMENTS':
    case 'DOCUMENTS_VAULT':
      return <FileCheck2 size={size} />;
    case 'COMMUNITY':
    case 'FACILITIES':
      return <Hotel size={size} />;
    default:
      return <Zap size={size} />;
  }
}

export function TicketIssueIcon({ issueType, size = 13 }: { issueType?: string | null; size?: number }) {
  const normalized = (issueType ?? 'SUPPORT').trim().toUpperCase();
  switch (normalized) {
    case 'BUG':
      return <Bug size={size} />;
    case 'ESCALATION':
      return <Siren size={size} />;
    case 'FEATURE_REQUEST':
      return <Wand2 size={size} />;
    case 'HARDWARE_ISSUE':
      return <Wrench size={size} />;
    case 'BILLING_DISPUTE':
      return <Receipt size={size} />;
    default:
      return <Ticket size={size} />;
  }
}
