import { useCallback, useEffect, useMemo, useState, type FormEvent } from 'react';
import {
  Archive,
  Boxes,
  Building2,
  Check,
  CheckCircle2,
  Copy,
  CreditCard,
  GitFork,
  MapPin,
  Pencil,
  Plus,
  RotateCcw,
  Search,
  Settings2,
  ShieldAlert,
  ShieldCheck,
  Trash2,
  UserCog,
  UserPlus,
  X,
  XCircle,
} from 'lucide-react';
import { webApi } from '../api';
import { CategoryIcon, HierarchyNodeIcon, PackageTierIcon } from '../icons';
import {
  formatCategoryLabel,
  formatFeatureDisplay,
  formatPlanLabel,
  formatRoleLabel,
  formatStatusLabel,
  formatTierMinLabel,
  normalizePlanCode,
} from '../display';
import type {
  CreateOnboardingPayload,
  FeatureCatalogItem,
  InviteAdminResponse,
  OnboardingDraft,
  PackageTemplateCode,
  PlatformDashboard,
  PlatformDataExport,
  PlatformDrBackup,
  PlatformOperationalAlert,
  PlatformSociety,
  PlatformSupportTicket,
  SaveFeatureCatalogPayload,
  SocietyDetailResponse,
  SocietyFeatureFlag,
  SocietyHierarchyNode,
} from '../types';
import {
  isValidEmail,
  isValidIndianMobile,
  normalizeIndianMobile,
  parseBuildingNamesList,
  slugifySocietyName,
  toE164Indian,
} from '../validation';
import { GovernancePanel } from './GovernancePanel';
import { OperationsPanel } from './OperationsPanel';
import { OverviewPanel } from './OverviewPanel';
import { SocietySubscriptionPanel } from './SocietySubscriptionPanel';

export type ConsoleSection = 'overview' | 'societies' | 'onboarding' | 'governance' | 'operations';

interface ProductOwnerConsoleProps {
  activeSection: ConsoleSection;
  onSectionChange: (section: ConsoleSection) => void;
  onCountsChange?: (counts: {
    societies: number;
    pendingDrafts: number;
    openOps: number;
  }) => void;
  refreshSignal: number;
  onLastSynced?: (isoTime: string) => void;
}

interface ToastItem {
  id: number;
  kind: 'success' | 'error';
  message: string;
}

const EMPTY_DRAFT: CreateOnboardingPayload = {
  societyName: '',
  societyType: 'RESIDENTIAL_APARTMENT',
  city: '',
  state: '',
  address: '',
  numberOfTowersWings: 2,
  approximateUnitCount: 60,
  primaryContactName: '',
  primaryContactMobile: '',
  primaryContactEmail: '',
  initialAdminEmail: '',
  enabledModuleTemplate: 'FULL_ENTERPRISE',
  buildingNamesText: '',
  notes: '',
};

const PACKAGE_CATALOG: ReadonlyArray<{ code: PackageTemplateCode; label: string; tagline: string }> = [
  { code: 'FREE_LAUNCH', label: 'Free Launch', tagline: 'All modules open' },
  { code: 'STARTER', label: 'Starter', tagline: 'Gate, Billing & Notices' },
  { code: 'GROWTH', label: 'Growth', tagline: '+ Facilities & Governance' },
  { code: 'PRO', label: 'Professional', tagline: '+ SOS & Marketplace' },
  { code: 'FULL_ENTERPRISE', label: 'Enterprise', tagline: '+ ANPR & IoT Gate' },
];

type InspectorTab = 'features' | 'subscription' | 'admins' | 'structure' | 'profile';
type FeatureFilter = 'all' | 'enabled' | 'missing';
type SocietyStatusFilter = 'ALL' | 'ACTIVE' | 'SUSPENDED' | 'ARCHIVED';

export function ProductOwnerConsole({
  activeSection,
  onSectionChange,
  onCountsChange,
  refreshSignal,
  onLastSynced,
}: ProductOwnerConsoleProps) {
  const [inspectorTab, setInspectorTab] = useState<InspectorTab>('features');
  const [featureFilter, setFeatureFilter] = useState<FeatureFilter>('all');
  const [featureCategoryFilter, setFeatureCategoryFilter] = useState<string>('ALL');
  const [featureSearch, setFeatureSearch] = useState('');
  const [adminSearch, setAdminSearch] = useState('');
  const [hierarchySearch, setHierarchySearch] = useState('');
  const [draftSearch, setDraftSearch] = useState('');
  const [pendingPackage, setPendingPackage] = useState<PackageTemplateCode | null>(null);

  const [statusFilter, setStatusFilter] = useState<SocietyStatusFilter>('ALL');
  const [planFilter, setPlanFilter] = useState<string | null>(null);
  const [societyFilter, setSocietyFilter] = useState('');
  const [copiedPhone, setCopiedPhone] = useState<string | null>(null);

  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);

  const [dashboard, setDashboard] = useState<PlatformDashboard | null>(null);
  const [societies, setSocieties] = useState<PlatformSociety[]>([]);
  const [drafts, setDrafts] = useState<OnboardingDraft[]>([]);
  const [tickets, setTickets] = useState<PlatformSupportTicket[]>([]);
  const [alerts, setAlerts] = useState<PlatformOperationalAlert[]>([]);
  const [backups, setBackups] = useState<PlatformDrBackup[]>([]);
  const [exportsList, setExportsList] = useState<PlatformDataExport[]>([]);
  const [globalFlags, setGlobalFlags] = useState<SocietyFeatureFlag[]>([]);
  const [catalogFeatures, setCatalogFeatures] = useState<FeatureCatalogItem[]>([]);

  const [selectedId, setSelectedId] = useState<string | null>(null);
  const [selectedDetail, setSelectedDetail] = useState<SocietyDetailResponse | null>(null);
  const [hierarchyNodes, setHierarchyNodes] = useState<SocietyHierarchyNode[]>([]);
  const [newNodeForm, setNewNodeForm] = useState({ nodeType: 'TOWER', name: '', code: '' });
  const [editingNode, setEditingNode] = useState<{
    id: string;
    name: string;
    nodeType: string;
    code: string;
  } | null>(null);

  const [newDraft, setNewDraft] = useState<CreateOnboardingPayload>(EMPTY_DRAFT);
  const [inviteForm, setInviteForm] = useState({
    fullName: '',
    mobileNumber: '',
    email: '',
    role: 'SOCIETY_ADMIN',
  });
  const [editForm, setEditForm] = useState({
    name: '',
    city: '',
    state: '',
    addressLine1: '',
    totalUnits: 0,
    planCode: 'FREE_LAUNCH',
  });

  const [generatedAdmin, setGeneratedAdmin] = useState<InviteAdminResponse | null>(null);
  const [toasts, setToasts] = useState<ToastItem[]>([]);

  const [statusConfirmTarget, setStatusConfirmTarget] = useState<{
    society: PlatformSociety;
    targetStatus: 'ACTIVE' | 'SUSPENDED' | 'ARCHIVED';
  } | null>(null);
  const [rejectTarget, setRejectTarget] = useState<OnboardingDraft | null>(null);
  const [rejectReason, setRejectReason] = useState('');
  const [rejectError, setRejectError] = useState<string | null>(null);

  const pushToast = useCallback((kind: 'success' | 'error', message: string) => {
    const id = Date.now() + Math.floor(Math.random() * 1000);
    setToasts((prev) => [...prev.slice(-3), { id, kind, message }]);
    setTimeout(() => {
      setToasts((prev) => prev.filter((t) => t.id !== id));
    }, 4500);
  }, []);

  const copyPhone = async (phone: string) => {
    try {
      await navigator.clipboard.writeText(phone);
      setCopiedPhone(phone);
      pushToast('success', `Copied ${phone} to clipboard.`);
      setTimeout(() => setCopiedPhone((curr) => (curr === phone ? null : curr)), 1800);
    } catch {
      pushToast('error', 'Clipboard access is restricted in this browser context.');
    }
  };

  const loadSelectedSociety = useCallback(async (id: string) => {
    const [detail, nodes] = await Promise.all([
      webApi.getSocietyDetail(id),
      webApi.getSocietyHierarchy(id).catch(() => [] as SocietyHierarchyNode[]),
    ]);
    setSelectedDetail(detail);
    setHierarchyNodes(nodes);
    setEditForm({
      name: detail.name,
      city: detail.city,
      state: detail.state,
      addressLine1: detail.address_line1 ?? '',
      totalUnits: detail.total_units ?? 0,
      planCode: normalizePlanCode(detail.plan_code),
    });
  }, []);

  const refreshAll = useCallback(async () => {
    setLoading(true);
    try {
      const [kpiRes, socRes, draftRes, ticketRes, alertRes, backupRes, exportRes, flagRes, catalogRes] =
        await Promise.all([
          webApi.getDashboard(),
          webApi.listSocieties(),
          webApi.listDrafts(),
          webApi.listSupportTickets(),
          webApi.listPlatformAlerts(),
          webApi.listBackups(),
          webApi.listDataExports(),
          webApi.listGlobalFlags(),
          webApi.listFeatureCatalog().catch(() => [] as FeatureCatalogItem[]),
        ]);

      setDashboard(kpiRes);
      setSocieties(socRes);
      setDrafts(draftRes);
      setTickets(ticketRes);
      setAlerts(alertRes);
      setBackups(backupRes);
      setExportsList(exportRes);
      setGlobalFlags(flagRes);
      setCatalogFeatures(catalogRes);

      const nonArchived = socRes.filter((s) => s.status !== 'ARCHIVED');
      const pendingCount = draftRes.filter(
        (d) => d.status !== 'ACTIVATED' && d.status !== 'REJECTED'
      ).length;
      const openTickets = ticketRes.filter(
        (t) => t.status !== 'RESOLVED' && t.status !== 'CLOSED'
      ).length;
      const activeAlerts = alertRes.filter(
        (a) => a.status !== 'RESOLVED' && a.status !== 'ACKNOWLEDGED'
      ).length;

      onCountsChange?.({
        societies: nonArchived.length,
        pendingDrafts: pendingCount,
        openOps: openTickets + activeAlerts,
      });
      onLastSynced?.(new Date().toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' }));

      const visibleDefault = nonArchived.length > 0 ? nonArchived : socRes;
      const nextSelected =
        selectedId && socRes.some((s) => s.id === selectedId)
          ? selectedId
          : (visibleDefault[0]?.id ?? null);
      setSelectedId(nextSelected);
      if (nextSelected) {
        await loadSelectedSociety(nextSelected);
      } else {
        setSelectedDetail(null);
        setHierarchyNodes([]);
      }
    } catch (err) {
      pushToast('error', err instanceof Error ? err.message : 'Failed to synchronize platform data');
    } finally {
      setLoading(false);
    }
  }, [loadSelectedSociety, onCountsChange, onLastSynced, pushToast, selectedId]);

  useEffect(() => {
    void refreshAll();
  }, [refreshAll, refreshSignal]);

  const handleSelectSociety = async (societyId: string) => {
    setSelectedId(societyId);
    setPendingPackage(null);
    try {
      await loadSelectedSociety(societyId);
    } catch (err) {
      pushToast('error', err instanceof Error ? err.message : 'Unable to load society details');
    }
  };

  const draftValidation = useMemo(() => {
    const mobileOk = !newDraft.primaryContactMobile || isValidIndianMobile(newDraft.primaryContactMobile);
    const emailOk = !newDraft.primaryContactEmail || isValidEmail(newDraft.primaryContactEmail);
    const unitsOk = newDraft.approximateUnitCount >= 1 && newDraft.numberOfTowersWings >= 1;
    const ready =
      newDraft.societyName.trim().length >= 3 &&
      newDraft.city.trim().length >= 2 &&
      newDraft.state.trim().length >= 2 &&
      newDraft.primaryContactName.trim().length >= 2 &&
      isValidIndianMobile(newDraft.primaryContactMobile) &&
      isValidEmail(newDraft.primaryContactEmail) &&
      unitsOk;
    return { mobileOk, emailOk, unitsOk, ready };
  }, [newDraft]);

  const inviteValidation = useMemo(() => {
    const mobileProvided = inviteForm.mobileNumber.trim().length > 0;
    const mobileOk = !mobileProvided || isValidIndianMobile(inviteForm.mobileNumber);
    const e164 = toE164Indian(inviteForm.mobileNumber);
    const duplicate =
      Boolean(e164) &&
      (selectedDetail?.admins ?? []).some((a) => a.phone_e164 === e164);
    const emailOk = !inviteForm.email.trim() || isValidEmail(inviteForm.email);
    const ready =
      inviteForm.fullName.trim().length >= 2 &&
      isValidIndianMobile(inviteForm.mobileNumber) &&
      !duplicate &&
      emailOk;
    return { mobileOk, duplicate, emailOk, ready };
  }, [inviteForm, selectedDetail?.admins]);

  const profileValidation = useMemo(() => {
    return {
      ready:
        editForm.name.trim().length >= 3 &&
        editForm.city.trim().length >= 2 &&
        editForm.state.trim().length >= 2 &&
        editForm.totalUnits >= 1,
    };
  }, [editForm]);

  const handleCreateAndActivate = async (event: FormEvent, activateImmediately: boolean) => {
    event.preventDefault();
    if (!draftValidation.ready) {
      pushToast('error', 'Please complete all required onboarding fields accurately.');
      return;
    }
    setBusy(true);
    try {
      const created = await webApi.createDraft({
        ...newDraft,
        primaryContactMobile: normalizeIndianMobile(newDraft.primaryContactMobile),
        initialAdminEmail: (newDraft.initialAdminEmail || newDraft.primaryContactEmail).trim(),
      });
      if (activateImmediately) {
        const result = await webApi.activateDraft(created.id);
        pushToast(
          'success',
          `Provisioned ${result.name} (${result.towersCreated} towers, Admin ${result.adminMobile}).`
        );
        setSelectedId(result.societyId);
        onSectionChange('societies');
        setInspectorTab('features');
      } else {
        pushToast('success', `Saved onboarding draft for ${created.society_name}.`);
      }
      setNewDraft(EMPTY_DRAFT);
      await refreshAll();
    } catch (err) {
      pushToast('error', err instanceof Error ? err.message : 'Failed to onboard society');
    } finally {
      setBusy(false);
    }
  };

  const handleActivateDraft = async (draftId: string) => {
    setBusy(true);
    try {
      const res = await webApi.activateDraft(draftId);
      pushToast(
        'success',
        `Activated ${res.name} with Society Admin ${res.adminMobile} on ${formatPlanLabel(res.packageTemplate)}.`
      );
      setSelectedId(res.societyId);
      onSectionChange('societies');
      await refreshAll();
    } catch (err) {
      pushToast('error', err instanceof Error ? err.message : 'Activation failed');
    } finally {
      setBusy(false);
    }
  };

  const handleConfirmRejectDraft = async (e: FormEvent) => {
    e.preventDefault();
    if (!rejectTarget) return;
    const trimmed = rejectReason.trim();
    if (trimmed.length < 5) {
      setRejectError('Please specify a clear rejection reason (min 5 characters).');
      return;
    }
    setRejectError(null);
    setBusy(true);
    try {
      await webApi.rejectDraft(rejectTarget.id, trimmed);
      pushToast('success', `Declined onboarding request for ${rejectTarget.society_name}.`);
      setRejectTarget(null);
      setRejectReason('');
      await refreshAll();
    } catch (err) {
      pushToast('error', err instanceof Error ? err.message : 'Rejection failed');
    } finally {
      setBusy(false);
    }
  };

  const handleSaveSocietyProfile = async (event: FormEvent) => {
    event.preventDefault();
    if (!selectedDetail || !profileValidation.ready) return;
    setBusy(true);
    try {
      await webApi.updateSociety(selectedDetail.id, editForm);
      pushToast('success', `Saved profile and package changes for ${editForm.name}.`);
      await refreshAll();
    } catch (err) {
      pushToast('error', err instanceof Error ? err.message : 'Failed to update society profile');
    } finally {
      setBusy(false);
    }
  };

  const handleConfirmSocietyStatus = async () => {
    if (!statusConfirmTarget) return;
    const { society, targetStatus } = statusConfirmTarget;
    setBusy(true);
    try {
      await webApi.updateSocietyStatus(society.id, targetStatus);
      pushToast('success', `${society.name} status updated to ${formatStatusLabel(targetStatus)}.`);
      setStatusConfirmTarget(null);
      await refreshAll();
    } catch (err) {
      pushToast('error', err instanceof Error ? err.message : 'Failed to update society status');
    } finally {
      setBusy(false);
    }
  };

  const handleInviteAdmin = async (event: FormEvent) => {
    event.preventDefault();
    if (!selectedDetail || !inviteValidation.ready) return;
    setBusy(true);
    setGeneratedAdmin(null);
    try {
      const created = await webApi.inviteSocietyAdmin(selectedDetail.id, {
        ...inviteForm,
        mobileNumber: normalizeIndianMobile(inviteForm.mobileNumber),
      });
      setInviteForm({ fullName: '', mobileNumber: '', email: '', role: 'SOCIETY_ADMIN' });
      setGeneratedAdmin(created);
      pushToast(
        'success',
        `Created ${formatRoleLabel(created.role)} account for ${created.fullName} (${created.phone}).`
      );
      await loadSelectedSociety(selectedDetail.id);
    } catch (err) {
      pushToast('error', err instanceof Error ? err.message : 'Failed to create admin account');
    } finally {
      setBusy(false);
    }
  };

  const handleToggleAdminStatus = async (userId: string, currentStatus: string, fullName: string) => {
    if (!selectedDetail) return;
    setBusy(true);
    try {
      const next = currentStatus === 'ACTIVE' ? 'SUSPENDED' : 'ACTIVE';
      await webApi.updateSocietyAdminStatus(selectedDetail.id, userId, next);
      pushToast('success', `${fullName} access updated to ${formatStatusLabel(next)}.`);
      await loadSelectedSociety(selectedDetail.id);
    } catch (err) {
      pushToast('error', err instanceof Error ? err.message : 'Unable to update admin status');
    } finally {
      setBusy(false);
    }
  };

  const handleApplyPackage = async (pkg: PackageTemplateCode) => {
    if (!selectedDetail) return;
    setBusy(true);
    try {
      await webApi.applySocietyPackage(selectedDetail.id, pkg);
      setPendingPackage(null);
      pushToast('success', `Saved ${formatPlanLabel(pkg)} package plan for ${selectedDetail.name}.`);
      await refreshAll();
    } catch (err) {
      pushToast('error', err instanceof Error ? err.message : 'Failed to apply package template');
    } finally {
      setBusy(false);
    }
  };

  const handleSaveCatalogFeature = async (
    payload: SaveFeatureCatalogPayload,
    existingFlagKey?: string,
  ) => {
    setBusy(true);
    try {
      const saved = existingFlagKey
        ? await webApi.updateFeatureCatalogItem(existingFlagKey, payload)
        : await webApi.createFeatureCatalogItem(payload);
      const syncMsg =
        saved.syncedSocieties && saved.syncedSocieties > 0
          ? ` (synced across ${saved.syncedSocieties} active societies)`
          : '';
      pushToast(
        'success',
        `Saved feature "${saved.title}" under ${formatPlanLabel(saved.minimumTier)}${syncMsg}.`,
      );
      await refreshAll();
    } catch (err) {
      pushToast('error', err instanceof Error ? err.message : 'Failed to save feature catalog entry');
    } finally {
      setBusy(false);
    }
  };

  const handleToggleFlag = async (flagKey: string, title: string, nextEnabled: boolean) => {
    if (!selectedDetail) return;
    setBusy(true);
    try {
      await webApi.toggleSocietyFeature(
        selectedDetail.id,
        flagKey,
        nextEnabled,
        'Updated via Product Owner web console'
      );
      pushToast('success', `${title} ${nextEnabled ? 'enabled' : 'locked'} for ${selectedDetail.name}.`);
      await loadSelectedSociety(selectedDetail.id);
    } catch (err) {
      pushToast('error', err instanceof Error ? err.message : 'Feature toggle failed');
    } finally {
      setBusy(false);
    }
  };

  const handleToggleGlobalFlag = async (flagKey: string, title: string, nextEnabled: boolean) => {
    setBusy(true);
    try {
      await webApi.updateGlobalFlag({
        flagKey,
        enabled: nextEnabled,
        reason: 'Updated via Platform Governance console',
      });
      pushToast('success', `${title} is now ${nextEnabled ? 'enabled' : 'disabled'} globally.`);
      await refreshAll();
    } catch (err) {
      pushToast('error', err instanceof Error ? err.message : 'Global policy update failed');
    } finally {
      setBusy(false);
    }
  };

  const handleUpdateSubscription = async (payload: {
    planCode?: string;
    subscriptionStatus?: string;
    billingCycle?: string;
    serviceTier?: string;
    monthlyFeeInr?: number;
    maxUnitsQuota?: number;
    autoRenew?: boolean;
    currentPeriodEnd?: string;
    publiclyDiscoverable?: boolean;
    notes?: string;
    reason?: string;
  }) => {
    if (!selectedDetail) return;
    setBusy(true);
    try {
      await webApi.updateSocietySubscription(selectedDetail.id, payload);
      pushToast('success', `Saved subscription & service terms for ${selectedDetail.name}.`);
      await refreshAll();
    } catch (err) {
      pushToast('error', err instanceof Error ? err.message : 'Failed to update subscription');
    } finally {
      setBusy(false);
    }
  };

  const handlePartialCancel = async (payload: {
    moduleKeys: string[];
    targetPlanCode?: string;
    effectiveMode: 'IMMEDIATE' | 'END_OF_PERIOD';
    adjustedMonthlyFeeInr?: number;
    reason: string;
  }) => {
    if (!selectedDetail) return;
    setBusy(true);
    try {
      await webApi.partialCancelSubscription(selectedDetail.id, payload);
      pushToast(
        'success',
        `Partial service cancellation applied (${payload.effectiveMode === 'END_OF_PERIOD' ? 'scheduled at period end' : 'immediate'}).`
      );
      await refreshAll();
    } catch (err) {
      pushToast('error', err instanceof Error ? err.message : 'Partial cancellation failed');
    } finally {
      setBusy(false);
    }
  };

  const handleCancelSubscription = async (payload: {
    effectiveMode: 'IMMEDIATE' | 'END_OF_PERIOD';
    suspendSocietyPortal: boolean;
    reason: string;
  }) => {
    if (!selectedDetail) return;
    setBusy(true);
    try {
      await webApi.cancelSubscription(selectedDetail.id, payload);
      pushToast(
        'success',
        payload.effectiveMode === 'END_OF_PERIOD'
          ? `Full cancellation scheduled for ${selectedDetail.name}.`
          : `Subscription cancelled immediately for ${selectedDetail.name}.`
      );
      await refreshAll();
    } catch (err) {
      pushToast('error', err instanceof Error ? err.message : 'Subscription cancellation failed');
    } finally {
      setBusy(false);
    }
  };

  const handleReactivateSubscription = async (payload: {
    planCode?: string;
    restorePackageModules?: boolean;
    reason?: string;
  }) => {
    if (!selectedDetail) return;
    setBusy(true);
    try {
      await webApi.reactivateSubscription(selectedDetail.id, payload);
      pushToast('success', `Subscription & package services reactivated for ${selectedDetail.name}.`);
      await refreshAll();
    } catch (err) {
      pushToast('error', err instanceof Error ? err.message : 'Reactivation failed');
    } finally {
      setBusy(false);
    }
  };

  const handleCreateTicket = async (payload: {
    societyId: string;
    societyName: string;
    subject: string;
    issueType: string;
    description: string;
    stepsToReproduce?: string;
    moduleArea: string;
    category: string;
    priority: string;
  }) => {
    setBusy(true);
    try {
      const created = await webApi.createSupportTicket(payload);
      pushToast('success', `Logged support case ${created.ticket_number}.`);
      await refreshAll();
    } catch (err) {
      pushToast('error', err instanceof Error ? err.message : 'Failed to create support case');
    } finally {
      setBusy(false);
    }
  };

  const handleAddTicketComment = async (ticketId: string, message: string) => {
    setBusy(true);
    try {
      await webApi.addSupportTicketComment(ticketId, message);
      pushToast('success', 'Reply added to support ticket thread.');
      await refreshAll();
    } catch (err) {
      pushToast('error', err instanceof Error ? err.message : 'Failed to add reply');
    } finally {
      setBusy(false);
    }
  };

  const handleAddBuildingNode = async (e: FormEvent) => {
    e.preventDefault();
    if (!selectedDetail || newNodeForm.name.trim().length < 2) return;
    setBusy(true);
    try {
      await webApi.addHierarchyNode(selectedDetail.id, {
        nodeType: newNodeForm.nodeType,
        name: newNodeForm.name.trim(),
        code: newNodeForm.code.trim() || undefined,
        sortOrder: hierarchyNodes.length + 1,
      });
      pushToast('success', `Added ${newNodeForm.name.trim()} to ${selectedDetail.name}.`);
      setNewNodeForm({ nodeType: 'TOWER', name: '', code: '' });
      await loadSelectedSociety(selectedDetail.id);
    } catch (err) {
      pushToast('error', err instanceof Error ? err.message : 'Unable to add building / wing');
    } finally {
      setBusy(false);
    }
  };

  const handleRenameBuildingNode = async (e: FormEvent) => {
    e.preventDefault();
    if (!selectedDetail || !editingNode || editingNode.name.trim().length < 2) return;
    setBusy(true);
    try {
      await webApi.updateHierarchyNode(selectedDetail.id, editingNode.id, {
        name: editingNode.name.trim(),
        nodeType: editingNode.nodeType,
        code: editingNode.code.trim() || undefined,
      });
      pushToast('success', `Renamed building to ${editingNode.name.trim()}.`);
      setEditingNode(null);
      await loadSelectedSociety(selectedDetail.id);
    } catch (err) {
      pushToast('error', err instanceof Error ? err.message : 'Unable to rename building');
    } finally {
      setBusy(false);
    }
  };

  const handleDeleteBuildingNode = async (node: SocietyHierarchyNode) => {
    if (!selectedDetail) return;
    setBusy(true);
    try {
      await webApi.deleteHierarchyNode(selectedDetail.id, node.id);
      pushToast('success', `Removed ${node.name} from ${selectedDetail.name}.`);
      await loadSelectedSociety(selectedDetail.id);
    } catch (err) {
      pushToast('error', err instanceof Error ? err.message : 'Unable to delete building');
    } finally {
      setBusy(false);
    }
  };

  const handleEscalateTicket = async (ticketId: string, reason: string) => {
    setBusy(true);
    try {
      await webApi.escalateSupportTicket(ticketId, reason);
      pushToast('success', 'Support case escalated to next tier.');
      await refreshAll();
    } catch (err) {
      pushToast('error', err instanceof Error ? err.message : 'Ticket escalation failed');
    } finally {
      setBusy(false);
    }
  };

  const handleResolveTicket = async (ticketId: string, resolutionSummary: string) => {
    setBusy(true);
    try {
      await webApi.resolveSupportTicket(ticketId, resolutionSummary);
      pushToast('success', 'Support case marked resolved.');
      await refreshAll();
    } catch (err) {
      pushToast('error', err instanceof Error ? err.message : 'Ticket resolution failed');
    } finally {
      setBusy(false);
    }
  };

  const handleVerifyBackup = async () => {
    setBusy(true);
    try {
      const rec = await webApi.verifyBackup();
      pushToast('success', `Snapshot ${rec.backup_label} verified cleanly.`);
      await refreshAll();
    } catch (err) {
      pushToast('error', err instanceof Error ? err.message : 'Backup verification failed');
    } finally {
      setBusy(false);
    }
  };

  const handleCreateExport = async (payload: { societyId?: string; type: string; reason: string }) => {
    setBusy(true);
    try {
      await webApi.createDataExport(payload);
      pushToast('success', 'Compliance audit export generated.');
      await refreshAll();
    } catch (err) {
      pushToast('error', err instanceof Error ? err.message : 'Data export request failed');
    } finally {
      setBusy(false);
    }
  };

  const archivedCount = useMemo(
    () => societies.filter((s) => s.status === 'ARCHIVED').length,
    [societies]
  );

  const filteredSocieties = useMemo(() => {
    return societies.filter((s) => {
      if (statusFilter === 'ALL' && s.status === 'ARCHIVED') return false;
      if (statusFilter !== 'ALL' && s.status !== statusFilter) return false;
      if (planFilter && normalizePlanCode(s.plan_code) !== planFilter) return false;
      const q = societyFilter.trim().toLowerCase();
      if (!q) return true;
      return (
        s.name.toLowerCase().includes(q) ||
        s.city.toLowerCase().includes(q) ||
        s.state.toLowerCase().includes(q) ||
        formatPlanLabel(s.plan_code).toLowerCase().includes(q) ||
        s.slug.toLowerCase().includes(q)
      );
    });
  }, [planFilter, societies, societyFilter, statusFilter]);

  const entitlements = selectedDetail?.entitlements;
  const canonicalActivePlan = normalizePlanCode(
    entitlements?.planCode ?? selectedDetail?.plan_code ?? 'FREE_LAUNCH'
  );
  const totalFeaturesCount = entitlements?.totalCount ?? 0;
  const enabledCount = entitlements?.enabledCount ?? 0;
  const missingCount = entitlements?.missingCount ?? 0;
  const coveragePct =
    totalFeaturesCount > 0 ? Math.round((enabledCount / totalFeaturesCount) * 100) : 100;

  const featureCategories = useMemo(() => {
    const cats = new Set<string>();
    for (const item of entitlements?.allFeatures ?? []) {
      if (item.category) cats.add(item.category);
    }
    return ['ALL', ...Array.from(cats)];
  }, [entitlements?.allFeatures]);

  const visibleFeatures = useMemo(() => {
    const q = featureSearch.trim().toLowerCase();
    return (entitlements?.allFeatures ?? [])
      .map((item) => ({
        item,
        display: formatFeatureDisplay(item.flagKey, item.title, item.description),
      }))
      .filter(({ item, display }) => {
        if (featureFilter === 'enabled' && !item.enabled) return false;
        if (featureFilter === 'missing' && item.enabled) return false;
        if (featureCategoryFilter !== 'ALL' && item.category !== featureCategoryFilter) return false;
        if (!q) return true;
        return (
          display.title.toLowerCase().includes(q) ||
          display.description.toLowerCase().includes(q) ||
          formatCategoryLabel(item.category).toLowerCase().includes(q) ||
          formatTierMinLabel(item.minimumTier).toLowerCase().includes(q)
        );
      });
  }, [entitlements?.allFeatures, featureCategoryFilter, featureFilter, featureSearch]);

  const filteredAdmins = useMemo(() => {
    const list = selectedDetail?.admins ?? [];
    const q = adminSearch.trim().toLowerCase();
    if (!q) return list;
    return list.filter(
      (adm) =>
        adm.full_name.toLowerCase().includes(q) ||
        adm.phone_e164.toLowerCase().includes(q) ||
        (adm.email ?? '').toLowerCase().includes(q) ||
        formatRoleLabel(adm.role).toLowerCase().includes(q),
    );
  }, [selectedDetail?.admins, adminSearch]);

  const filteredHierarchy = useMemo(() => {
    const q = hierarchySearch.trim().toLowerCase();
    if (!q) return hierarchyNodes;
    return hierarchyNodes.filter(
      (node) =>
        node.name.toLowerCase().includes(q) ||
        node.code.toLowerCase().includes(q) ||
        formatStatusLabel(node.nodeType ?? node.node_type ?? 'TOWER').toLowerCase().includes(q),
    );
  }, [hierarchyNodes, hierarchySearch]);

  const filteredDrafts = useMemo(() => {
    const q = draftSearch.trim().toLowerCase();
    if (!q) return drafts;
    return drafts.filter(
      (d) =>
        d.society_name.toLowerCase().includes(q) ||
        d.city.toLowerCase().includes(q) ||
        d.state.toLowerCase().includes(q) ||
        d.primary_contact_name.toLowerCase().includes(q) ||
        d.primary_contact_mobile.toLowerCase().includes(q),
    );
  }, [drafts, draftSearch]);

  const ringRadius = 26;
  const ringCircumference = 2 * Math.PI * ringRadius;
  const ringOffset = ringCircumference - (coveragePct / 100) * ringCircumference;

  return (
    <>
      {activeSection === 'overview' && (
        <OverviewPanel
          dashboard={dashboard}
          societies={societies}
          drafts={drafts}
          tickets={tickets}
          alerts={alerts}
          loading={loading}
          onOpenSociety={(id) => {
            void handleSelectSociety(id);
            onSectionChange('societies');
          }}
          onOpenOnboarding={() => onSectionChange('onboarding')}
          onOpenOperations={() => onSectionChange('operations')}
          onOpenGovernance={() => onSectionChange('governance')}
          onFilterPlan={(plan) => {
            setStatusFilter('ALL');
            setPlanFilter(plan);
            onSectionChange('societies');
          }}
        />
      )}

      {activeSection === 'societies' && (
        <div className="split-layout anim-enter">
          <div className="card">
            <div className="panel-header">
              <div>
                <h2>Managed Societies ({filteredSocieties.length})</h2>
                <p className="muted">
                  Configure modules, committee admins, building structure &amp; lifecycle access.
                </p>
              </div>
              {planFilter && (
                <button
                  type="button"
                  className="btn btn-ghost btn-sm"
                  onClick={() => setPlanFilter(null)}
                >
                  Package: {formatPlanLabel(planFilter)} <X size={13} />
                </button>
              )}
            </div>

            <div className="stack" style={{ gap: 10, marginBottom: 14 }}>
              <div style={{ position: 'relative' }}>
                <Search
                  size={15}
                  style={{
                    position: 'absolute',
                    left: 11,
                    top: '50%',
                    transform: 'translateY(-50%)',
                    color: '#64748b',
                  }}
                />
                <input
                  className="search-input"
                  style={{ paddingLeft: 34 }}
                  placeholder="Search society by name, city, or package..."
                  value={societyFilter}
                  onChange={(e) => setSocietyFilter(e.target.value)}
                />
              </div>
              <div
                className="sub-tabs"
                style={{ marginBottom: 0, borderBottom: 'none', paddingBottom: 0 }}
              >
                {(['ALL', 'ACTIVE', 'SUSPENDED', 'ARCHIVED'] as const).map((st) => (
                  <button
                    key={st}
                    type="button"
                    className={`sub-tab-btn ${statusFilter === st ? 'active' : ''}`}
                    onClick={() => setStatusFilter(st)}
                  >
                    {st === 'ALL'
                      ? 'Active & Paused'
                      : st === 'ARCHIVED'
                      ? `Archived (${archivedCount})`
                      : formatStatusLabel(st)}
                  </button>
                ))}
              </div>
            </div>

            {loading && societies.length === 0 ? (
              <div className="stack-list">
                {[0, 1, 2].map((i) => (
                  <div key={i} className="skeleton-block" style={{ height: 74 }} />
                ))}
              </div>
            ) : filteredSocieties.length === 0 ? (
              <div className="empty-state">
                <Building2 size={26} style={{ marginBottom: 8 }} />
                <div style={{ fontWeight: 700, color: '#0b1120' }}>No societies match this view</div>
                <p className="muted" style={{ marginTop: 4 }}>
                  Clear your filters or launch a new society from the onboarding desk.
                </p>
              </div>
            ) : (
              <div className="society-list">
                {filteredSocieties.map((soc, idx) => {
                  const isSelected = selectedId === soc.id;
                  return (
                    <div
                      key={soc.id}
                      className={`society-item stagger-item ${isSelected ? 'selected' : ''}`}
                      style={{ animationDelay: `${idx * 30}ms` }}
                      onClick={() => void handleSelectSociety(soc.id)}
                    >
                      <div className="society-item-main">
                        <div className="society-title-row">
                          <strong>{soc.name}</strong>
                          <span className="badge badge-plan">{formatPlanLabel(soc.plan_code)}</span>
                          <span
                            className={`badge ${
                              soc.status === 'ACTIVE'
                                ? 'badge-active'
                                : soc.status === 'ARCHIVED'
                                ? 'badge-review'
                                : 'badge-suspended'
                            }`}
                          >
                            {formatStatusLabel(soc.status)}
                          </span>
                          {soc.subscription_status && soc.subscription_status !== 'ACTIVE' && (
                            <span
                              className={`badge ${
                                soc.subscription_status === 'CANCELLED'
                                  ? 'badge-rejected'
                                  : 'badge-review'
                              }`}
                            >
                              {formatStatusLabel(soc.subscription_status)}
                            </span>
                          )}
                        </div>
                        <div className="society-meta-row">
                          <span>
                            <MapPin size={12} style={{ verticalAlign: 'middle', marginRight: 3 }} />
                            {soc.city}, {soc.state}
                          </span>
                          <span>&middot;</span>
                          <span>{soc.total_units} declared units</span>
                          <span>&middot;</span>
                          <span>{soc.member_count ?? 0} active members</span>
                        </div>
                      </div>

                      <div className="row-actions" style={{ flexShrink: 0 }}>
                        {soc.status !== 'ARCHIVED' ? (
                          <button
                            type="button"
                            className={`btn btn-sm ${
                              soc.status === 'ACTIVE' ? 'btn-ghost' : 'btn-success'
                            }`}
                            disabled={busy}
                            onClick={(e) => {
                              e.stopPropagation();
                              setStatusConfirmTarget({
                                society: soc,
                                targetStatus: soc.status === 'ACTIVE' ? 'SUSPENDED' : 'ACTIVE',
                              });
                            }}
                          >
                            {soc.status === 'ACTIVE' ? 'Suspend' : 'Activate'}
                          </button>
                        ) : (
                          <button
                            type="button"
                            className="btn btn-success btn-sm"
                            disabled={busy}
                            onClick={(e) => {
                              e.stopPropagation();
                              setStatusConfirmTarget({
                                society: soc,
                                targetStatus: 'ACTIVE',
                              });
                            }}
                          >
                            <RotateCcw size={13} /> Restore
                          </button>
                        )}
                      </div>
                    </div>
                  );
                })}
              </div>
            )}
          </div>

          {selectedDetail ? (
            <div className="card card-elevated anim-enter">
              <div className="inspector-hero">
                <div>
                  <div className="society-title-row">
                    <h3>{selectedDetail.name}</h3>
                    <span className="badge badge-plan">{formatPlanLabel(canonicalActivePlan)}</span>
                  </div>
                  <div className="muted-light">
                    {selectedDetail.city}, {selectedDetail.state} &middot; {selectedDetail.total_units}{' '}
                    declared units
                  </div>
                </div>
                <div className="row-actions">
                  <span
                    className={`badge ${
                      selectedDetail.status === 'ACTIVE'
                        ? 'badge-active'
                        : selectedDetail.status === 'ARCHIVED'
                        ? 'badge-review'
                        : 'badge-suspended'
                    }`}
                  >
                    {formatStatusLabel(selectedDetail.status)}
                  </span>
                  {selectedDetail.status !== 'ARCHIVED' && (
                    <button
                      type="button"
                      className="btn btn-topbar btn-sm"
                      disabled={busy}
                      onClick={() =>
                        setStatusConfirmTarget({
                          society: selectedDetail,
                          targetStatus: 'ARCHIVED',
                        })
                      }
                    >
                      <Archive size={13} /> Archive
                    </button>
                  )}
                </div>
              </div>

              <div className="sub-tabs" role="tablist">
                <button
                  type="button"
                  className={`sub-tab-btn ${inspectorTab === 'features' ? 'active' : ''}`}
                  onClick={() => setInspectorTab('features')}
                >
                  <Boxes size={14} /> Packages &amp; Modules ({enabledCount}/{totalFeaturesCount})
                </button>
                <button
                  type="button"
                  className={`sub-tab-btn ${inspectorTab === 'subscription' ? 'active' : ''}`}
                  onClick={() => setInspectorTab('subscription')}
                >
                  <CreditCard size={14} /> Subscription &amp; Services
                </button>
                <button
                  type="button"
                  className={`sub-tab-btn ${inspectorTab === 'admins' ? 'active' : ''}`}
                  onClick={() => setInspectorTab('admins')}
                >
                  <UserCog size={14} /> Committee Admins ({selectedDetail.admins.length})
                </button>
                <button
                  type="button"
                  className={`sub-tab-btn ${inspectorTab === 'structure' ? 'active' : ''}`}
                  onClick={() => setInspectorTab('structure')}
                >
                  <GitFork size={14} /> Towers &amp; Wings ({hierarchyNodes.length})
                </button>
                <button
                  type="button"
                  className={`sub-tab-btn ${inspectorTab === 'profile' ? 'active' : ''}`}
                  onClick={() => setInspectorTab('profile')}
                >
                  <Settings2 size={14} /> Edit Profile
                </button>
              </div>

              {inspectorTab === 'subscription' && (
                <SocietySubscriptionPanel
                  society={selectedDetail}
                  subscription={selectedDetail.subscription}
                  events={selectedDetail.subscriptionEvents ?? []}
                  features={entitlements?.allFeatures ?? []}
                  busy={busy}
                  onUpdateSubscription={handleUpdateSubscription}
                  onPartialCancel={handlePartialCancel}
                  onCancelSubscription={handleCancelSubscription}
                  onReactivateSubscription={handleReactivateSubscription}
                />
              )}

              {inspectorTab === 'features' && (
                <div>
                  <div className="ring-card">
                    <svg width="68" height="68" className="ring-svg" viewBox="0 0 68 68">
                      <circle
                        cx="34"
                        cy="34"
                        r={ringRadius}
                        fill="none"
                        stroke="#e2e8f0"
                        strokeWidth="6"
                      />
                      <circle
                        cx="34"
                        cy="34"
                        r={ringRadius}
                        fill="none"
                        stroke="#4f46e5"
                        strokeWidth="6"
                        strokeLinecap="round"
                        strokeDasharray={ringCircumference}
                        strokeDashoffset={ringOffset}
                        className="ring-progress"
                      />
                    </svg>
                    <div style={{ flex: 1 }}>
                      <div style={{ fontWeight: 800, fontSize: 15 }}>
                        {coveragePct}% Module Coverage ({enabledCount} Enabled, {missingCount} Locked)
                      </div>
                      <div className="muted" style={{ marginTop: 2 }}>
                        Changes sync immediately to mobile apps and portals for {selectedDetail.name}.
                      </div>
                    </div>
                  </div>

                  <div className="package-grid">
                    {PACKAGE_CATALOG.map((pkg) => {
                      const isCurrent = canonicalActivePlan === pkg.code;
                      const isSelected = (pendingPackage ?? canonicalActivePlan) === pkg.code;
                      return (
                        <button
                          key={pkg.code}
                          type="button"
                          className={`package-card-btn ${isSelected ? 'active' : ''}`}
                          disabled={busy}
                          onClick={() =>
                            setPendingPackage(pkg.code === canonicalActivePlan ? null : pkg.code)
                          }
                        >
                          <div className="pkg-name" style={{ display: 'inline-flex', alignItems: 'center', gap: 6 }}>
                            <PackageTierIcon planCode={pkg.code} size={14} />
                            {pkg.label}
                          </div>
                          <div className="pkg-sub">
                            {isCurrent
                              ? 'Current Plan'
                              : isSelected
                              ? 'Selected (Click Save below)'
                              : pkg.tagline}
                          </div>
                        </button>
                      );
                    })}
                  </div>

                  {pendingPackage && pendingPackage !== canonicalActivePlan && (
                    <div className="package-save-bar">
                      <div style={{ fontSize: 13 }}>
                        Ready to update plan from{' '}
                        <strong>{formatPlanLabel(canonicalActivePlan)}</strong> to{' '}
                        <strong>{formatPlanLabel(pendingPackage)}</strong>. Saving will apply that tier&apos;s module entitlements.
                      </div>
                      <div className="row-actions">
                        <button
                          type="button"
                          className="btn btn-ghost btn-sm"
                          disabled={busy}
                          onClick={() => setPendingPackage(null)}
                        >
                          Cancel
                        </button>
                        <button
                          type="button"
                          className="btn btn-primary btn-sm"
                          disabled={busy}
                          onClick={() => void handleApplyPackage(pendingPackage)}
                        >
                          <Check size={14} /> Save Package Plan
                        </button>
                      </div>
                    </div>
                  )}

                  <div className="row-actions" style={{ marginBottom: 12 }}>
                    <input
                      className="search-input"
                      style={{ flex: 1, minWidth: 160 }}
                      placeholder="Search module name or description..."
                      value={featureSearch}
                      onChange={(e) => setFeatureSearch(e.target.value)}
                    />
                    <select
                      className="search-input"
                      style={{ width: 'auto', minWidth: 165 }}
                      value={featureCategoryFilter}
                      onChange={(e) => setFeatureCategoryFilter(e.target.value)}
                    >
                      {featureCategories.map((cat) => (
                        <option key={cat} value={cat}>
                          {cat === 'ALL' ? 'All Categories' : formatCategoryLabel(cat)}
                        </option>
                      ))}
                    </select>
                  </div>

                  <div
                    className="sub-tabs"
                    style={{ marginBottom: 12, borderBottom: 'none', paddingBottom: 0 }}
                  >
                    {(['all', 'enabled', 'missing'] as const).map((f) => (
                      <button
                        key={f}
                        type="button"
                        className={`sub-tab-btn ${featureFilter === f ? 'active' : ''}`}
                        onClick={() => setFeatureFilter(f)}
                      >
                        {f === 'all'
                          ? `All (${totalFeaturesCount})`
                          : f === 'enabled'
                          ? `Included (${enabledCount})`
                          : `Locked (${missingCount})`}
                      </button>
                    ))}
                  </div>

                  {visibleFeatures.length === 0 ? (
                    <div className="empty-state">No modules match your search criteria.</div>
                  ) : (
                    visibleFeatures.map(({ item, display }) => (
                      <div
                        key={item.flagKey}
                        className={`feature-item ${item.enabled ? '' : 'locked'}`}
                      >
                        <div>
                          <div className="society-title-row">
                            <strong>{display.title}</strong>
                            <span className="badge badge-plan">
                              {formatTierMinLabel(item.minimumTier)}
                            </span>
                            <span className="badge badge-review" style={{ display: 'inline-flex', alignItems: 'center', gap: 4 }}>
                              <CategoryIcon category={item.category} size={11} />
                              {formatCategoryLabel(item.category)}
                            </span>
                            <span
                              className={`badge ${
                                item.enabled ? 'badge-active' : 'badge-rejected'
                              }`}
                            >
                              {item.enabled ? 'Included' : 'Locked'}
                            </span>
                          </div>
                          <div className="muted" style={{ marginTop: 4 }}>
                            {display.description}
                          </div>
                        </div>
                        <button
                          type="button"
                          role="switch"
                          aria-checked={item.enabled}
                          aria-label={`Toggle ${display.title}`}
                          className={`switch-btn ${item.enabled ? 'on' : ''}`}
                          disabled={busy}
                          onClick={() =>
                            void handleToggleFlag(item.flagKey, display.title, !item.enabled)
                          }
                        >
                          <span className="switch-thumb" />
                        </button>
                      </div>
                    ))
                  )}
                </div>
              )}

              {inspectorTab === 'admins' && (
                <div className="stack">
                  {selectedDetail.admins.length > 0 && (
                    <div style={{ position: 'relative' }}>
                      <Search
                        size={15}
                        style={{
                          position: 'absolute',
                          left: 11,
                          top: '50%',
                          transform: 'translateY(-50%)',
                          color: '#64748b',
                        }}
                      />
                      <input
                        className="search-input"
                        style={{ paddingLeft: 34 }}
                        placeholder="Real-time search committee admins by name, mobile, or role..."
                        value={adminSearch}
                        onChange={(e) => setAdminSearch(e.target.value)}
                      />
                    </div>
                  )}

                  {filteredAdmins.length === 0 ? (
                    <div className="empty-state">
                      {selectedDetail.admins.length === 0
                        ? 'No committee admins assigned yet. Issue an admin account below to grant portal access.'
                        : 'No committee admins match your search.'}
                    </div>
                  ) : (
                    <div className="stack-list">
                      {filteredAdmins.map((adm) => (
                        <div key={adm.membership_id} className="feature-item">
                          <div>
                            <div className="society-title-row">
                              <strong>{adm.full_name}</strong>
                              <span className="badge badge-plan">{formatRoleLabel(adm.role)}</span>
                            </div>
                            <div className="row-actions" style={{ marginTop: 6 }}>
                              <button
                                type="button"
                                className="copy-chip"
                                onClick={() => void copyPhone(adm.phone_e164)}
                              >
                                {copiedPhone === adm.phone_e164 ? (
                                  <>
                                    <Check size={12} /> Copied
                                  </>
                                ) : (
                                  <>
                                    <Copy size={12} /> {adm.phone_e164}
                                  </>
                                )}
                              </button>
                              {adm.email && <span className="muted">{adm.email}</span>}
                            </div>
                          </div>
                          <div className="row-actions">
                            <span
                              className={`badge ${
                                adm.status === 'ACTIVE' ? 'badge-active' : 'badge-suspended'
                              }`}
                            >
                              {formatStatusLabel(adm.status)}
                            </span>
                            <button
                              type="button"
                              className="btn btn-ghost btn-sm"
                              disabled={busy}
                              onClick={() =>
                                void handleToggleAdminStatus(adm.user_id, adm.status, adm.full_name)
                              }
                            >
                              {adm.status === 'ACTIVE' ? 'Suspend' : 'Enable'}
                            </button>
                          </div>
                        </div>
                      ))}
                    </div>
                  )}

                  <form
                    onSubmit={handleInviteAdmin}
                    className="form-grid"
                    style={{ borderTop: '1px solid var(--border)', paddingTop: 16 }}
                  >
                    <div className="field full">
                      <h3 style={{ margin: '0 0 4px', fontSize: 15 }}>
                        <UserPlus size={15} style={{ verticalAlign: 'middle', marginRight: 6 }} />
                        Assign New Committee Admin Account
                      </h3>
                    </div>

                    <div className="field">
                      <label htmlFor="adm-name">Full Name *</label>
                      <input
                        id="adm-name"
                        required
                        placeholder="e.g. Rajesh Kulkarni"
                        value={inviteForm.fullName}
                        onChange={(e) => setInviteForm((p) => ({ ...p, fullName: e.target.value }))}
                      />
                    </div>

                    <div className="field">
                      <label htmlFor="adm-phone">
                        <span>Mobile Number (10 digits) *</span>
                        {inviteForm.mobileNumber && (
                          <span
                            className={`field-check ${
                              inviteValidation.mobileOk && !inviteValidation.duplicate
                                ? 'valid'
                                : 'invalid'
                            }`}
                          >
                            {inviteValidation.duplicate
                              ? 'Already assigned'
                              : inviteValidation.mobileOk
                              ? 'Valid'
                              : '10 digits required'}
                          </span>
                        )}
                      </label>
                      <input
                        id="adm-phone"
                        required
                        className={
                          inviteForm.mobileNumber &&
                          (!inviteValidation.mobileOk || inviteValidation.duplicate)
                            ? 'input-invalid'
                            : ''
                        }
                        placeholder="10-digit mobile"
                        value={inviteForm.mobileNumber}
                        onChange={(e) =>
                          setInviteForm((p) => ({ ...p, mobileNumber: e.target.value }))
                        }
                      />
                    </div>

                    <div className="field">
                      <label htmlFor="adm-email">
                        <span>Official Email</span>
                        {inviteForm.email && (
                          <span
                            className={`field-check ${
                              inviteValidation.emailOk ? 'valid' : 'invalid'
                            }`}
                          >
                            {inviteValidation.emailOk ? 'Valid email' : 'Invalid format'}
                          </span>
                        )}
                      </label>
                      <input
                        id="adm-email"
                        type="email"
                        className={
                          inviteForm.email && !inviteValidation.emailOk ? 'input-invalid' : ''
                        }
                        placeholder="secretary@aureliacrest.in"
                        value={inviteForm.email}
                        onChange={(e) => setInviteForm((p) => ({ ...p, email: e.target.value }))}
                      />
                    </div>

                    <div className="field">
                      <label htmlFor="adm-role">Committee Role</label>
                      <select
                        id="adm-role"
                        value={inviteForm.role}
                        onChange={(e) => setInviteForm((p) => ({ ...p, role: e.target.value }))}
                      >
                        <option value="SOCIETY_ADMIN">Society Admin</option>
                        <option value="SECRETARY">Secretary</option>
                        <option value="TREASURER">Treasurer</option>
                        <option value="CHAIRPERSON">Chairperson</option>
                      </select>
                    </div>

                    <div className="field full">
                      <button
                        className="btn btn-primary"
                        type="submit"
                        disabled={busy || !inviteValidation.ready}
                      >
                        <UserPlus size={15} /> Create Committee Admin
                      </button>
                    </div>
                  </form>

                  {generatedAdmin && generatedAdmin.societyId === selectedDetail.id && (
                    <div className="alert alert-success">
                      <CheckCircle2 size={18} style={{ flexShrink: 0, marginTop: 1 }} />
                      <span>
                        <strong>Admin Account Created:</strong> {generatedAdmin.fullName} (
                        {formatRoleLabel(generatedAdmin.role)}) &middot; OTP Login Mobile:{' '}
                        <button
                          type="button"
                          className="copy-chip"
                          onClick={() => void copyPhone(generatedAdmin.phone)}
                        >
                          <Copy size={11} /> {generatedAdmin.phone}
                        </button>
                      </span>
                    </div>
                  )}
                </div>
              )}

              {inspectorTab === 'structure' && (
                <div className="stack">
                  <div className="panel-header" style={{ marginBottom: 4 }}>
                    <div>
                      <h3 style={{ fontSize: 15 }}>Buildings, Towers &amp; Wings</h3>
                      <p className="muted">
                        Add custom building names (e.g. Ashwa, Shastra, Kanha) or rename existing towers anytime.
                      </p>
                    </div>
                  </div>

                  <form
                    onSubmit={handleAddBuildingNode}
                    className="form-grid"
                    style={{
                      padding: 14,
                      border: '1px solid var(--border)',
                      borderRadius: 12,
                      background: 'var(--surface-muted)',
                    }}
                  >
                    <div className="field">
                      <label htmlFor="node-type">Structure Type</label>
                      <select
                        id="node-type"
                        value={newNodeForm.nodeType}
                        onChange={(e) => setNewNodeForm((p) => ({ ...p, nodeType: e.target.value }))}
                      >
                        <option value="TOWER">Building / Tower</option>
                        <option value="WING">Wing</option>
                        <option value="BLOCK">Block</option>
                        <option value="PHASE">Phase</option>
                        <option value="FLOOR">Floor</option>
                        <option value="ZONE">Zone</option>
                      </select>
                    </div>
                    <div className="field">
                      <label htmlFor="node-name">Building / Wing Name *</label>
                      <input
                        id="node-name"
                        required
                        placeholder="e.g. Ashwa, Shastra, Kanha"
                        value={newNodeForm.name}
                        onChange={(e) => setNewNodeForm((p) => ({ ...p, name: e.target.value }))}
                      />
                    </div>
                    <div className="field">
                      <label htmlFor="node-code">Short Code (optional)</label>
                      <input
                        id="node-code"
                        placeholder="e.g. ASW-01"
                        value={newNodeForm.code}
                        onChange={(e) => setNewNodeForm((p) => ({ ...p, code: e.target.value }))}
                      />
                    </div>
                    <div className="field" style={{ justifyContent: 'flex-end' }}>
                      <button
                        type="submit"
                        className="btn btn-primary"
                        disabled={busy || newNodeForm.name.trim().length < 2}
                      >
                        <Plus size={14} /> Add Building / Wing
                      </button>
                    </div>
                  </form>

                  {hierarchyNodes.length > 0 && (
                    <div style={{ position: 'relative', marginBottom: 12 }}>
                      <Search
                        size={15}
                        style={{
                          position: 'absolute',
                          left: 11,
                          top: '50%',
                          transform: 'translateY(-50%)',
                          color: '#64748b',
                        }}
                      />
                      <input
                        className="search-input"
                        style={{ paddingLeft: 34 }}
                        placeholder="Real-time search buildings, wings, blocks, or codes..."
                        value={hierarchySearch}
                        onChange={(e) => setHierarchySearch(e.target.value)}
                      />
                    </div>
                  )}

                  {filteredHierarchy.length === 0 ? (
                    <div className="empty-state">
                      {hierarchyNodes.length === 0
                        ? 'No buildings or wings registered yet. Add custom building names above.'
                        : 'No buildings or wings match your search.'}
                    </div>
                  ) : (
                    <div className="structure-grid">
                      {filteredHierarchy.map((node) => {
                        const rawType = node.nodeType ?? node.node_type ?? 'TOWER';
                        const isEditing = editingNode?.id === node.id;
                        return (
                          <div key={node.id} className="structure-card">
                            {isEditing ? (
                              <form onSubmit={handleRenameBuildingNode} className="stack" style={{ gap: 8 }}>
                                <select
                                  value={editingNode.nodeType}
                                  onChange={(e) =>
                                    setEditingNode((p) =>
                                      p ? { ...p, nodeType: e.target.value } : null
                                    )
                                  }
                                  style={{
                                    border: '1px solid var(--border-strong)',
                                    borderRadius: 8,
                                    padding: '6px 8px',
                                    fontSize: 12.5,
                                  }}
                                >
                                  <option value="TOWER">Building / Tower</option>
                                  <option value="WING">Wing</option>
                                  <option value="BLOCK">Block</option>
                                  <option value="PHASE">Phase</option>
                                  <option value="FLOOR">Floor</option>
                                  <option value="ZONE">Zone</option>
                                </select>
                                <input
                                  required
                                  value={editingNode.name}
                                  onChange={(e) =>
                                    setEditingNode((p) => (p ? { ...p, name: e.target.value } : null))
                                  }
                                  style={{
                                    border: '1px solid var(--border-strong)',
                                    borderRadius: 8,
                                    padding: '6px 8px',
                                    fontSize: 13,
                                  }}
                                />
                                <div className="row-actions">
                                  <button type="submit" className="btn btn-primary btn-sm" disabled={busy}>
                                    Save
                                  </button>
                                  <button
                                    type="button"
                                    className="btn btn-ghost btn-sm"
                                    onClick={() => setEditingNode(null)}
                                  >
                                    Cancel
                                  </button>
                                </div>
                              </form>
                            ) : (
                              <>
                                <div className="row-actions" style={{ justifyContent: 'space-between' }}>
                                  <span className="badge badge-plan" style={{ display: 'inline-flex', alignItems: 'center', gap: 5 }}>
                                    <HierarchyNodeIcon nodeType={rawType} size={12} />
                                    {formatStatusLabel(rawType)}
                                  </span>
                                  <div className="row-actions" style={{ gap: 4 }}>
                                    <button
                                      type="button"
                                      className="btn btn-ghost btn-sm"
                                      style={{ padding: '4px 6px' }}
                                      aria-label={`Rename ${node.name}`}
                                      onClick={() =>
                                        setEditingNode({
                                          id: node.id,
                                          name: node.name,
                                          nodeType: rawType,
                                          code: node.code,
                                        })
                                      }
                                    >
                                      <Pencil size={12} />
                                    </button>
                                    <button
                                      type="button"
                                      className="btn btn-ghost btn-sm"
                                      style={{ padding: '4px 6px', color: '#dc2626' }}
                                      aria-label={`Remove ${node.name}`}
                                      disabled={busy}
                                      onClick={() => void handleDeleteBuildingNode(node)}
                                    >
                                      <Trash2 size={12} />
                                    </button>
                                  </div>
                                </div>
                                <strong style={{ fontSize: 14.5, marginTop: 4 }}>{node.name}</strong>
                                <span className="muted" style={{ fontSize: 12 }}>
                                  Code: {node.code}
                                </span>
                              </>
                            )}
                          </div>
                        );
                      })}
                    </div>
                  )}
                </div>
              )}

              {inspectorTab === 'profile' && (
                <form onSubmit={handleSaveSocietyProfile} className="form-grid">
                  <div className="field">
                    <label htmlFor="prof-name">Society Name *</label>
                    <input
                      id="prof-name"
                      required
                      value={editForm.name}
                      onChange={(e) => setEditForm((p) => ({ ...p, name: e.target.value }))}
                    />
                  </div>
                  <div className="field">
                    <label htmlFor="prof-plan">Subscription Package</label>
                    <select
                      id="prof-plan"
                      value={editForm.planCode}
                      onChange={(e) => setEditForm((p) => ({ ...p, planCode: e.target.value }))}
                    >
                      <option value="FREE_LAUNCH">Free Launch</option>
                      <option value="STARTER">Starter</option>
                      <option value="GROWTH">Growth</option>
                      <option value="PRO">Professional</option>
                      <option value="FULL_ENTERPRISE">Enterprise</option>
                    </select>
                  </div>
                  <div className="field">
                    <label htmlFor="prof-city">City *</label>
                    <input
                      id="prof-city"
                      required
                      value={editForm.city}
                      onChange={(e) => setEditForm((p) => ({ ...p, city: e.target.value }))}
                    />
                  </div>
                  <div className="field">
                    <label htmlFor="prof-state">State *</label>
                    <input
                      id="prof-state"
                      required
                      value={editForm.state}
                      onChange={(e) => setEditForm((p) => ({ ...p, state: e.target.value }))}
                    />
                  </div>
                  <div className="field">
                    <label htmlFor="prof-addr">Street Address</label>
                    <input
                      id="prof-addr"
                      value={editForm.addressLine1}
                      onChange={(e) => setEditForm((p) => ({ ...p, addressLine1: e.target.value }))}
                    />
                  </div>
                  <div className="field">
                    <label htmlFor="prof-units">Declared Units / Flats *</label>
                    <input
                      id="prof-units"
                      type="number"
                      min={1}
                      required
                      value={editForm.totalUnits}
                      onChange={(e) =>
                        setEditForm((p) => ({ ...p, totalUnits: Number(e.target.value) || 0 }))
                      }
                    />
                  </div>
                  <div className="field full">
                    <button
                      className="btn btn-primary"
                      type="submit"
                      disabled={busy || !profileValidation.ready}
                    >
                      Save Society Profile
                    </button>
                  </div>
                </form>
              )}
            </div>
          ) : (
            <div className="card">
              <div className="empty-state">
                Select a society from the left directory to inspect packages, admins, and structure.
              </div>
            </div>
          )}
        </div>
      )}

      {activeSection === 'onboarding' && (
        <div className="split-layout anim-enter">
          <div className="card card-elevated">
            <div className="panel-header">
              <div>
                <h2>Provision New Society</h2>
                <p className="muted">
                  Creates multi-tenant society space, towers, GL chart of accounts, package flags &amp; initial admin.
                </p>
              </div>
              {newDraft.societyName.trim() && (
                <span className="badge badge-plan">
                  Handle: {slugifySocietyName(newDraft.societyName) || '...'}
                </span>
              )}
            </div>

            <form
              onSubmit={(e) => void handleCreateAndActivate(e, true)}
              className="form-grid"
            >
              <div className="field">
                <label htmlFor="onb-name">
                  <span>Society Name *</span>
                  {newDraft.societyName && (
                    <span
                      className={`field-check ${
                        newDraft.societyName.trim().length >= 3 ? 'valid' : 'invalid'
                      }`}
                    >
                      {newDraft.societyName.trim().length >= 3 ? 'Valid' : 'Min 3 chars'}
                    </span>
                  )}
                </label>
                <input
                  id="onb-name"
                  required
                  placeholder="e.g. Aurelia Crest Residences CHS"
                  value={newDraft.societyName}
                  onChange={(e) => setNewDraft((p) => ({ ...p, societyName: e.target.value }))}
                />
              </div>

              <div className="field">
                <label htmlFor="onb-type">Community Type</label>
                <select
                  id="onb-type"
                  value={newDraft.societyType}
                  onChange={(e) => setNewDraft((p) => ({ ...p, societyType: e.target.value }))}
                >
                  <option value="RESIDENTIAL_APARTMENT">Residential Apartment</option>
                  <option value="GATED_COMMUNITY">Gated Villa Enclave</option>
                  <option value="COOPERATIVE_CHS">Co-operative Housing Society</option>
                  <option value="MIXED_USE">Mixed-Use Township</option>
                </select>
              </div>

              <div className="field">
                <label htmlFor="onb-city">City *</label>
                <input
                  id="onb-city"
                  required
                  placeholder="e.g. Bengaluru or Mumbai"
                  value={newDraft.city}
                  onChange={(e) => setNewDraft((p) => ({ ...p, city: e.target.value }))}
                />
              </div>

              <div className="field">
                <label htmlFor="onb-state">State *</label>
                <input
                  id="onb-state"
                  required
                  placeholder="e.g. Maharashtra"
                  value={newDraft.state}
                  onChange={(e) => setNewDraft((p) => ({ ...p, state: e.target.value }))}
                />
              </div>

              <div className="field full">
                <label htmlFor="onb-addr">Registered Street Address</label>
                <input
                  id="onb-addr"
                  placeholder="Road, locality, landmark, PIN"
                  value={newDraft.address}
                  onChange={(e) => setNewDraft((p) => ({ ...p, address: e.target.value }))}
                />
              </div>

              <div className="field">
                <label htmlFor="onb-towers">Towers / Wings *</label>
                <input
                  id="onb-towers"
                  type="number"
                  min={1}
                  max={25}
                  value={newDraft.numberOfTowersWings}
                  onChange={(e) =>
                    setNewDraft((p) => ({
                      ...p,
                      numberOfTowersWings: Math.max(1, Number(e.target.value) || 1),
                    }))
                  }
                />
              </div>

              <div className="field">
                <label htmlFor="onb-units">Declared Units / Flats *</label>
                <input
                  id="onb-units"
                  type="number"
                  min={1}
                  value={newDraft.approximateUnitCount}
                  onChange={(e) =>
                    setNewDraft((p) => ({
                      ...p,
                      approximateUnitCount: Math.max(1, Number(e.target.value) || 1),
                    }))
                  }
                />
              </div>

              <div className="field full">
                <label htmlFor="onb-bnames">
                  <span>Custom Building / Wing Names (optional)</span>
                  {parseBuildingNamesList(newDraft.buildingNamesText).length > 0 && (
                    <span className="field-check valid">
                      {parseBuildingNamesList(newDraft.buildingNamesText).length} custom names
                    </span>
                  )}
                </label>
                <input
                  id="onb-bnames"
                  placeholder="e.g. Ashwa, Shastra, Kanha, Kanhaiya (blank = Tower A, B...)"
                  value={newDraft.buildingNamesText ?? ''}
                  onChange={(e) => {
                    const text = e.target.value;
                    const parsed = parseBuildingNamesList(text);
                    setNewDraft((p) => ({
                      ...p,
                      buildingNamesText: text,
                      buildingNames: parsed,
                      numberOfTowersWings:
                        parsed.length > 0 ? parsed.length : p.numberOfTowersWings,
                    }));
                  }}
                />
                {parseBuildingNamesList(newDraft.buildingNamesText).length > 0 && (
                  <div className="row-actions" style={{ marginTop: 6 }}>
                    {parseBuildingNamesList(newDraft.buildingNamesText).map((bname) => (
                      <span key={bname} className="badge badge-plan">
                        {bname}
                      </span>
                    ))}
                  </div>
                )}
              </div>

              <div className="field">
                <label htmlFor="onb-adm-name">Initial Admin Name *</label>
                <input
                  id="onb-adm-name"
                  required
                  placeholder="Full name"
                  value={newDraft.primaryContactName}
                  onChange={(e) =>
                    setNewDraft((p) => ({ ...p, primaryContactName: e.target.value }))
                  }
                />
              </div>

              <div className="field">
                <label htmlFor="onb-adm-mob">
                  <span>Initial Admin Mobile *</span>
                  {newDraft.primaryContactMobile && (
                    <span className={`field-check ${draftValidation.mobileOk ? 'valid' : 'invalid'}`}>
                      {draftValidation.mobileOk ? 'Valid' : '10 digits (6-9)'}
                    </span>
                  )}
                </label>
                <input
                  id="onb-adm-mob"
                  required
                  className={
                    newDraft.primaryContactMobile && !draftValidation.mobileOk
                      ? 'input-invalid'
                      : ''
                  }
                  placeholder="10-digit mobile"
                  value={newDraft.primaryContactMobile}
                  onChange={(e) =>
                    setNewDraft((p) => ({ ...p, primaryContactMobile: e.target.value }))
                  }
                />
              </div>

              <div className="field">
                <label htmlFor="onb-email">
                  <span>Initial Admin Email *</span>
                  {newDraft.primaryContactEmail && (
                    <span className={`field-check ${draftValidation.emailOk ? 'valid' : 'invalid'}`}>
                      {draftValidation.emailOk ? 'Valid' : 'Invalid email'}
                    </span>
                  )}
                </label>
                <input
                  id="onb-email"
                  type="email"
                  required
                  className={
                    newDraft.primaryContactEmail && !draftValidation.emailOk ? 'input-invalid' : ''
                  }
                  placeholder="secretary@aureliacrest.in"
                  value={newDraft.primaryContactEmail}
                  onChange={(e) =>
                    setNewDraft((p) => ({
                      ...p,
                      primaryContactEmail: e.target.value,
                      initialAdminEmail: e.target.value,
                    }))
                  }
                />
              </div>

              <div className="field">
                <label htmlFor="onb-plan">Entitlement Package</label>
                <select
                  id="onb-plan"
                  value={newDraft.enabledModuleTemplate}
                  onChange={(e) =>
                    setNewDraft((p) => ({
                      ...p,
                      enabledModuleTemplate: e.target.value as PackageTemplateCode,
                    }))
                  }
                >
                  <option value="FREE_LAUNCH">Free Launch (All Modules)</option>
                  <option value="STARTER">Starter</option>
                  <option value="GROWTH">Growth</option>
                  <option value="PRO">Professional</option>
                  <option value="FULL_ENTERPRISE">Enterprise</option>
                </select>
              </div>

              <div className="field full" style={{ marginTop: 6 }}>
                <div className="row-actions">
                  <button
                    className="btn btn-primary"
                    type="submit"
                    disabled={busy || !draftValidation.ready}
                  >
                    <Plus size={15} /> Provision &amp; Activate Society
                  </button>
                  <button
                    className="btn btn-ghost"
                    type="button"
                    disabled={busy || !draftValidation.ready}
                    onClick={(e) => void handleCreateAndActivate(e, false)}
                  >
                    Queue as Draft
                  </button>
                </div>
              </div>
            </form>
          </div>

          <div className="card">
            <div className="panel-header">
              <div>
                <h2>Onboarding Queue ({filteredDrafts.length})</h2>
                <p className="muted">Review public sign-up requests or activate staged drafts.</p>
              </div>
            </div>

            {drafts.length > 0 && (
              <div style={{ position: 'relative', marginBottom: 14 }}>
                <Search
                  size={15}
                  style={{
                    position: 'absolute',
                    left: 11,
                    top: '50%',
                    transform: 'translateY(-50%)',
                    color: '#64748b',
                  }}
                />
                <input
                  className="search-input"
                  style={{ paddingLeft: 34 }}
                  placeholder="Real-time search onboarding requests by society, city, or contact..."
                  value={draftSearch}
                  onChange={(e) => setDraftSearch(e.target.value)}
                />
              </div>
            )}

            {filteredDrafts.length === 0 ? (
              <div className="stack">
                <div className="empty-state">
                  <CheckCircle2 size={26} style={{ color: '#059669', marginBottom: 8 }} />
                  <div style={{ fontWeight: 700, color: '#0b1120' }}>
                    {drafts.length === 0
                      ? 'No pending self-registration requests'
                      : 'No onboarding requests match your search'}
                  </div>
                  <p className="muted" style={{ marginTop: 4 }}>
                    Societies applying through the public portal or staged as drafts appear here for review.
                  </p>
                </div>
                <div className="spotlight-row" style={{ cursor: 'default' }}>
                  <div>
                    <strong style={{ fontSize: 13.5 }}>Zero-Touch Automated Provisioning</strong>
                    <div className="muted" style={{ fontSize: 12.5, marginTop: 3 }}>
                      Activating a society automatically seeds towers, chart of accounts, billing charge heads, package feature entitlements, and Society Admin OTP login access.
                    </div>
                  </div>
                </div>
              </div>
            ) : (
              <div className="stack-list">
                {filteredDrafts.map((d, idx) => (
                  <div
                    key={d.id}
                    className="draft-card stagger-item"
                    style={{ animationDelay: `${idx * 35}ms` }}
                  >
                    <div className="draft-top">
                      <div>
                        <div style={{ fontWeight: 700, fontSize: 15 }}>{d.society_name}</div>
                        <div className="muted" style={{ fontSize: 12.5, marginTop: 3 }}>
                          {d.city}, {d.state} &middot; {d.number_of_towers_wings} towers &middot;{' '}
                          {d.approximate_unit_count} units
                        </div>
                        <div className="muted" style={{ fontSize: 12, marginTop: 3 }}>
                          Admin: {d.primary_contact_name} ({d.primary_contact_mobile}) &middot;{' '}
                          {d.primary_contact_email}
                        </div>
                      </div>

                      <div className="row-actions">
                        <span className="badge badge-plan">
                          {formatPlanLabel(d.enabled_module_template)}
                        </span>
                        <span
                          className={`badge ${
                            d.status === 'ACTIVATED'
                              ? 'badge-active'
                              : d.status === 'REJECTED'
                              ? 'badge-rejected'
                              : 'badge-review'
                          }`}
                        >
                          {formatStatusLabel(d.status)}
                        </span>
                      </div>
                    </div>

                    {d.status !== 'ACTIVATED' && d.status !== 'REJECTED' && (
                      <div className="row-actions" style={{ marginTop: 12 }}>
                        <button
                          type="button"
                          className="btn btn-success btn-sm"
                          disabled={busy}
                          onClick={() => void handleActivateDraft(d.id)}
                        >
                          <ShieldCheck size={14} /> Approve &amp; Provision
                        </button>
                        <button
                          type="button"
                          className="btn btn-danger btn-sm"
                          disabled={busy}
                          onClick={() => {
                            setRejectTarget(d);
                            setRejectReason('');
                            setRejectError(null);
                          }}
                        >
                          <XCircle size={14} /> Decline
                        </button>
                      </div>
                    )}
                  </div>
                ))}
              </div>
            )}
          </div>
        </div>
      )}

      {activeSection === 'governance' && (
        <GovernancePanel
          globalFlags={globalFlags}
          catalogFeatures={catalogFeatures}
          busyAction={busy}
          onToggleGlobalFlag={handleToggleGlobalFlag}
          onSaveCatalogFeature={handleSaveCatalogFeature}
        />
      )}

      {activeSection === 'operations' && (
        <OperationsPanel
          societies={societies}
          tickets={tickets}
          alerts={alerts}
          backups={backups}
          exportsList={exportsList}
          busyAction={busy}
          onCreateTicket={handleCreateTicket}
          onAddTicketComment={handleAddTicketComment}
          onEscalateTicket={handleEscalateTicket}
          onResolveTicket={handleResolveTicket}
          onVerifyBackup={handleVerifyBackup}
          onCreateExport={handleCreateExport}
        />
      )}

      {statusConfirmTarget && (
        <div className="modal-backdrop" role="dialog" aria-modal="true">
          <div className="modal-dialog">
            <div className="panel-header">
              <div>
                <h3>
                  {statusConfirmTarget.targetStatus === 'ARCHIVED'
                    ? `Archive ${statusConfirmTarget.society.name}?`
                    : statusConfirmTarget.targetStatus === 'SUSPENDED'
                    ? `Suspend ${statusConfirmTarget.society.name}?`
                    : `Activate ${statusConfirmTarget.society.name}?`}
                </h3>
                <p className="muted">
                  {statusConfirmTarget.targetStatus === 'ARCHIVED'
                    ? 'Moves this tenant out of active dashboards and hides it from the public directory. You can restore it anytime under Archived.'
                    : statusConfirmTarget.targetStatus === 'SUSPENDED'
                    ? 'Residents and Society Admins will lose access immediately until reactivated.'
                    : 'Restores full mobile app, gate, billing, and committee portal access.'}
                </p>
              </div>
              <button
                type="button"
                className="btn btn-ghost btn-sm"
                onClick={() => setStatusConfirmTarget(null)}
              >
                <X size={15} />
              </button>
            </div>

            <div className="row-actions" style={{ justifyContent: 'flex-end', marginTop: 18 }}>
              <button
                type="button"
                className="btn btn-ghost"
                onClick={() => setStatusConfirmTarget(null)}
              >
                Cancel
              </button>
              <button
                type="button"
                className={`btn ${
                  statusConfirmTarget.targetStatus === 'ACTIVE' ? 'btn-success' : 'btn-danger'
                }`}
                disabled={busy}
                onClick={() => void handleConfirmSocietyStatus()}
              >
                {busy
                  ? 'Updating...'
                  : statusConfirmTarget.targetStatus === 'ARCHIVED'
                  ? 'Confirm Archive'
                  : statusConfirmTarget.targetStatus === 'SUSPENDED'
                  ? 'Confirm Suspension'
                  : 'Confirm Activation'}
              </button>
            </div>
          </div>
        </div>
      )}

      {rejectTarget && (
        <div className="modal-backdrop" role="dialog" aria-modal="true">
          <div className="modal-dialog">
            <div className="panel-header">
              <div>
                <h3>Decline Onboarding Request</h3>
                <p className="muted">
                  {rejectTarget.society_name} ({rejectTarget.city})
                </p>
              </div>
              <button
                type="button"
                className="btn btn-ghost btn-sm"
                onClick={() => setRejectTarget(null)}
              >
                <X size={15} />
              </button>
            </div>

            <form onSubmit={handleConfirmRejectDraft} className="stack">
              <div className="field">
                <label htmlFor="reject-reason">Reason for Declining *</label>
                <textarea
                  id="reject-reason"
                  required
                  value={rejectReason}
                  onChange={(e) => setRejectReason(e.target.value)}
                  placeholder="Specify verification gap or missing registration documents"
                />
                {rejectError && <div className="field-check invalid">{rejectError}</div>}
              </div>
              <div className="row-actions" style={{ justifyContent: 'flex-end' }}>
                <button
                  type="button"
                  className="btn btn-ghost"
                  onClick={() => setRejectTarget(null)}
                >
                  Cancel
                </button>
                <button type="submit" className="btn btn-danger" disabled={busy}>
                  {busy ? 'Declining...' : 'Confirm Decline'}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}

      {toasts.length > 0 && (
        <div className="toast-stack" aria-live="polite">
          {toasts.map((toast) => (
            <div key={toast.id} className={`toast ${toast.kind}`}>
              {toast.kind === 'error' ? (
                <ShieldAlert size={17} style={{ color: '#fca5a5', flexShrink: 0 }} />
              ) : (
                <CheckCircle2 size={17} style={{ color: '#34d399', flexShrink: 0 }} />
              )}
              <span style={{ flex: 1 }}>{toast.message}</span>
              <button
                type="button"
                onClick={() => setToasts((prev) => prev.filter((x) => x.id !== toast.id))}
                style={{
                  background: 'transparent',
                  border: 0,
                  color: '#94a3b8',
                  cursor: 'pointer',
                  padding: 2,
                }}
              >
                <X size={14} />
              </button>
            </div>
          ))}
        </div>
      )}
    </>
  );
}
