import React, { useMemo, useState } from 'react';
import {
  AlertTriangle,
  ArrowUpRight,
  CheckCircle2,
  DatabaseBackup,
  FileSpreadsheet,
  HardDriveDownload,
  Lock,
  MessageSquare,
  Paperclip,
  Plus,
  Search,
  Send,
  ShieldAlert,
  ShieldCheck,
  Ticket,
  X,
} from 'lucide-react';
import { formatCategoryLabel, formatRoleLabel, formatStatusLabel } from '../display';
import { TicketIssueIcon } from '../icons';
import type {
  PlatformDataExport,
  PlatformDrBackup,
  PlatformOperationalAlert,
  PlatformSociety,
  PlatformSupportTicket,
} from '../types';

interface OperationsPanelProps {
  societies: PlatformSociety[];
  tickets: PlatformSupportTicket[];
  alerts: PlatformOperationalAlert[];
  backups: PlatformDrBackup[];
  exportsList: PlatformDataExport[];
  busyAction: boolean;
  onCreateTicket: (payload: {
    societyId: string;
    societyName: string;
    subject: string;
    issueType: string;
    description: string;
    stepsToReproduce?: string;
    moduleArea: string;
    category: string;
    priority: string;
  }) => Promise<void>;
  onAddTicketComment: (ticketId: string, message: string) => Promise<void>;
  onEscalateTicket: (ticketId: string, reason: string) => Promise<void>;
  onResolveTicket: (ticketId: string, resolutionSummary: string) => Promise<void>;
  onVerifyBackup: () => Promise<void>;
  onCreateExport: (payload: {
    societyId?: string;
    type: string;
    reason: string;
  }) => Promise<void>;
}

type OpsSubTab = 'tickets' | 'alerts' | 'backups' | 'exports';

function formatBytes(bytes: number): string {
  if (!Number.isFinite(bytes) || bytes <= 0) return '0 B';
  if (bytes >= 1024 * 1024 * 1024) return `${(bytes / (1024 * 1024 * 1024)).toFixed(2)} GB`;
  if (bytes >= 1024 * 1024) return `${(bytes / (1024 * 1024)).toFixed(1)} MB`;
  if (bytes >= 1024) return `${(bytes / 1024).toFixed(1)} KB`;
  return `${bytes} B`;
}

export function OperationsPanel({
  societies,
  tickets,
  alerts,
  backups,
  exportsList,
  busyAction,
  onCreateTicket,
  onAddTicketComment,
  onEscalateTicket,
  onResolveTicket,
  onVerifyBackup,
  onCreateExport,
}: OperationsPanelProps) {
  const [subTab, setSubTab] = useState<OpsSubTab>('tickets');
  const [ticketFilter, setTicketFilter] = useState<'ALL' | 'OPEN' | 'RESOLVED'>('ALL');
  const [opsSearch, setOpsSearch] = useState('');
  const [modalAction, setModalAction] = useState<{
    kind: 'escalate' | 'resolve';
    ticket: PlatformSupportTicket;
  } | null>(null);
  const [modalNotes, setModalNotes] = useState('');
  const [modalError, setModalError] = useState<string | null>(null);

  const [selectedTicketId, setSelectedTicketId] = useState<string | null>(null);
  const [replyText, setReplyText] = useState('');

  const activeSocieties = useMemo(
    () => societies.filter((s) => s.status !== 'ARCHIVED'),
    [societies]
  );

  const [newTicketOpen, setNewTicketOpen] = useState(false);
  const [newTicketForm, setNewTicketForm] = useState({
    societyId: '',
    issueType: 'BUG',
    moduleArea: 'GENERAL',
    subject: '',
    description: '',
    stepsToReproduce: '',
    category: 'TECHNICAL',
    priority: 'HIGH',
  });

  const [exportForm, setExportForm] = useState({
    societyId: '',
    type: 'SOCIETY_AUDIT_BUNDLE',
    reason: '',
  });

  const selectedTicket = useMemo(
    () => tickets.find((t) => t.id === selectedTicketId) ?? null,
    [selectedTicketId, tickets]
  );

  const filteredTickets = useMemo(() => {
    const q = opsSearch.trim().toLowerCase();
    return tickets.filter((t) => {
      if (ticketFilter === 'OPEN' && (t.status === 'RESOLVED' || t.status === 'CLOSED')) return false;
      if (ticketFilter === 'RESOLVED' && t.status !== 'RESOLVED' && t.status !== 'CLOSED') return false;
      if (!q) return true;
      return (
        t.ticket_number.toLowerCase().includes(q) ||
        t.subject.toLowerCase().includes(q) ||
        t.society_name.toLowerCase().includes(q) ||
        (t.description ?? '').toLowerCase().includes(q) ||
        (t.issue_type ?? '').toLowerCase().includes(q)
      );
    });
  }, [tickets, ticketFilter, opsSearch]);

  const filteredAlerts = useMemo(() => {
    const q = opsSearch.trim().toLowerCase();
    if (!q) return alerts;
    return alerts.filter(
      (a) =>
        a.title.toLowerCase().includes(q) ||
        a.description.toLowerCase().includes(q) ||
        a.source.toLowerCase().includes(q) ||
        a.alert_type.toLowerCase().includes(q),
    );
  }, [alerts, opsSearch]);

  const openTicketCount = useMemo(
    () => tickets.filter((t) => t.status !== 'RESOLVED' && t.status !== 'CLOSED').length,
    [tickets]
  );

  const activeAlertCount = useMemo(
    () => alerts.filter((a) => a.status !== 'RESOLVED').length,
    [alerts]
  );

  const handleSubmitTicketModal = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!modalAction) return;
    const trimmed = modalNotes.trim();
    if (trimmed.length < 5) {
      setModalError('Please enter at least 5 characters explaining the action.');
      return;
    }
    setModalError(null);
    if (modalAction.kind === 'escalate') {
      await onEscalateTicket(modalAction.ticket.id, trimmed);
    } else {
      await onResolveTicket(modalAction.ticket.id, trimmed);
    }
    setModalAction(null);
    setModalNotes('');
  };

  const handleSubmitNewTicket = async (e: React.FormEvent) => {
    e.preventDefault();
    const chosenId = newTicketForm.societyId || activeSocieties[0]?.id || '';
    const chosenSoc = activeSocieties.find((s) => s.id === chosenId);
    if (!chosenSoc || newTicketForm.subject.trim().length < 5) return;
    await onCreateTicket({
      societyId: chosenSoc.id,
      societyName: chosenSoc.name,
      subject: newTicketForm.subject.trim(),
      issueType: newTicketForm.issueType,
      description: newTicketForm.description.trim() || newTicketForm.subject.trim(),
      stepsToReproduce: newTicketForm.stepsToReproduce.trim() || undefined,
      moduleArea: newTicketForm.moduleArea,
      category: newTicketForm.category,
      priority: newTicketForm.priority,
    });
    setNewTicketOpen(false);
    setNewTicketForm({
      societyId: '',
      issueType: 'BUG',
      moduleArea: 'GENERAL',
      subject: '',
      description: '',
      stepsToReproduce: '',
      category: 'TECHNICAL',
      priority: 'HIGH',
    });
  };

  const handleSubmitReply = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!selectedTicket || replyText.trim().length < 2) return;
    await onAddTicketComment(selectedTicket.id, replyText.trim());
    setReplyText('');
  };

  const handleSubmitExport = async (e: React.FormEvent) => {
    e.preventDefault();
    if (exportForm.reason.trim().length < 4) return;
    await onCreateExport({
      societyId: exportForm.societyId || undefined,
      type: exportForm.type,
      reason: exportForm.reason.trim(),
    });
    setExportForm({ societyId: '', type: 'SOCIETY_AUDIT_BUNDLE', reason: '' });
  };

  return (
    <div className="anim-enter">
      <div className="sub-tabs" style={{ marginBottom: 18 }}>
        <button
          type="button"
          className={`sub-tab-btn ${subTab === 'tickets' ? 'active' : ''}`}
          onClick={() => setSubTab('tickets')}
        >
          <Ticket size={14} /> Issue &amp; Escalation Desk ({openTicketCount} open)
        </button>
        <button
          type="button"
          className={`sub-tab-btn ${subTab === 'alerts' ? 'active' : ''}`}
          onClick={() => setSubTab('alerts')}
        >
          <ShieldAlert size={14} /> Security Alerts ({activeAlertCount})
        </button>
        <button
          type="button"
          className={`sub-tab-btn ${subTab === 'backups' ? 'active' : ''}`}
          onClick={() => setSubTab('backups')}
        >
          <DatabaseBackup size={14} /> DR Backups ({backups.length})
        </button>
        <button
          type="button"
          className={`sub-tab-btn ${subTab === 'exports' ? 'active' : ''}`}
          onClick={() => setSubTab('exports')}
        >
          <FileSpreadsheet size={14} /> Compliance Exports ({exportsList.length})
        </button>
      </div>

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
          placeholder="Real-time search tickets, descriptions, societies, or security alerts..."
          value={opsSearch}
          onChange={(e) => setOpsSearch(e.target.value)}
        />
      </div>

      {subTab === 'tickets' && (
        <div className="card card-elevated">
          <div className="panel-header">
            <div>
              <h2>Society Issues, Bugs &amp; Escalations</h2>
              <p className="muted">
                Inspect bugs and requests raised by Society Admins with reproduction details, attached evidence, and live replies.
              </p>
            </div>
            <div className="row-actions">
              {(['ALL', 'OPEN', 'RESOLVED'] as const).map((status) => (
                <button
                  key={status}
                  type="button"
                  className={`btn btn-sm ${ticketFilter === status ? 'btn-primary' : 'btn-ghost'}`}
                  onClick={() => setTicketFilter(status)}
                >
                  {status === 'ALL' ? 'All Cases' : status === 'OPEN' ? 'Open' : 'Resolved'}
                </button>
              ))}
              <button
                type="button"
                className="btn btn-primary btn-sm"
                disabled={activeSocieties.length === 0}
                onClick={() => setNewTicketOpen(true)}
              >
                <Plus size={14} /> Log Issue / Case
              </button>
            </div>
          </div>

          {filteredTickets.length === 0 ? (
            <div className="empty-state">
              <CheckCircle2 size={28} style={{ color: '#059669', marginBottom: 8 }} />
              <div style={{ fontWeight: 700, color: '#0b1120' }}>No matching support cases</div>
              <p className="muted">All live support tickets for this filter are resolved.</p>
            </div>
          ) : (
            <div className="stack-list">
              {filteredTickets.map((t, idx) => {
                const evCount = t.evidences?.length ?? 0;
                const cCount = t.comments?.length ?? 0;
                return (
                  <div
                    key={t.id}
                    className="draft-card stagger-item"
                    style={{ animationDelay: `${idx * 35}ms` }}
                  >
                    <div className="draft-top">
                      <div>
                        <div style={{ fontWeight: 700, fontSize: 15, display: 'flex', alignItems: 'center', flexWrap: 'wrap', gap: 6 }}>
                          <span className="badge badge-plan" style={{ display: 'inline-flex', alignItems: 'center', gap: 5 }}>
                            <TicketIssueIcon issueType={t.issue_type} size={12} />
                            {t.ticket_number}
                          </span>
                          {t.issue_type && (
                            <span className="badge badge-review">
                              {formatStatusLabel(t.issue_type)}
                            </span>
                          )}
                          <span>{t.subject}</span>
                        </div>
                        <div className="muted" style={{ fontSize: 12.5, marginTop: 5 }}>
                          {t.society_name} &middot; Reporter: {t.reporter_name} &middot;{' '}
                          {t.module_area ? formatCategoryLabel(t.module_area) : formatCategoryLabel(t.category)} &middot; Escalation Tier L
                          {t.escalation_level}
                        </div>
                        {t.description && t.description !== t.subject && (
                          <div style={{ fontSize: 13, marginTop: 8, color: '#334155' }}>
                            {t.description.slice(0, 180)}
                            {t.description.length > 180 ? '...' : ''}
                          </div>
                        )}
                      </div>
                      <div className="row-actions">
                        {evCount > 0 && (
                          <span className="badge badge-plan">
                            <Paperclip size={11} /> {evCount} Evidence{evCount > 1 ? 's' : ''}
                          </span>
                        )}
                        {cCount > 0 && (
                          <span className="badge badge-plan">
                            <MessageSquare size={11} /> {cCount}
                          </span>
                        )}
                        <span
                          className={`badge ${
                            t.priority === 'HIGH' || t.priority === 'CRITICAL'
                              ? 'badge-rejected'
                              : 'badge-plan'
                          }`}
                        >
                          {formatStatusLabel(t.priority)} Priority
                        </span>
                        <span
                          className={`badge ${
                            t.status === 'RESOLVED' || t.status === 'CLOSED'
                              ? 'badge-active'
                              : t.status === 'ESCALATED'
                              ? 'badge-suspended'
                              : 'badge-review'
                          }`}
                        >
                          {formatStatusLabel(t.status)}
                        </span>
                      </div>
                    </div>

                    {t.escalation_reason && (
                      <div className="muted" style={{ fontSize: 12.5, marginTop: 8 }}>
                        <strong>Escalation Note:</strong> {t.escalation_reason}
                      </div>
                    )}
                    {t.resolution_summary && (
                      <div className="muted" style={{ fontSize: 12.5, marginTop: 8, color: '#047857' }}>
                        <strong>Resolution Summary:</strong> {t.resolution_summary}
                      </div>
                    )}

                    <div className="row-actions" style={{ marginTop: 12 }}>
                      <button
                        type="button"
                        className="btn btn-primary btn-sm"
                        onClick={() => {
                          setSelectedTicketId(t.id);
                          setReplyText('');
                        }}
                      >
                        <MessageSquare size={14} /> Inspect Evidence &amp; Thread
                      </button>

                      {t.status !== 'RESOLVED' && t.status !== 'CLOSED' && (
                        <>
                          <button
                            type="button"
                            className="btn btn-ghost btn-sm"
                            disabled={busyAction}
                            onClick={() => {
                              setModalAction({ kind: 'escalate', ticket: t });
                              setModalNotes('');
                              setModalError(null);
                            }}
                          >
                            <ArrowUpRight size={14} /> Escalate to L{t.escalation_level + 1}
                          </button>
                          <button
                            type="button"
                            className="btn btn-success btn-sm"
                            disabled={busyAction}
                            onClick={() => {
                              setModalAction({ kind: 'resolve', ticket: t });
                              setModalNotes('');
                              setModalError(null);
                            }}
                          >
                            <CheckCircle2 size={14} /> Mark Resolved
                          </button>
                        </>
                      )}
                    </div>
                  </div>
                );
              })}
            </div>
          )}
        </div>
      )}

      {subTab === 'alerts' && (
        <div className="card card-elevated">
          <div className="panel-header">
            <div>
              <h2>Security &amp; Infrastructure Telemetry</h2>
              <p className="muted">
                Real-time document vault verification signals and platform operational health notices.
              </p>
            </div>
            <span className="badge badge-active">
              <ShieldCheck size={12} /> 4-Layer Encryption Active
            </span>
          </div>

          {filteredAlerts.length === 0 ? (
            <div className="empty-state">
              <ShieldCheck size={28} style={{ color: '#059669', marginBottom: 8 }} />
              <div style={{ fontWeight: 700, color: '#0b1120' }}>
                {alerts.length === 0 ? 'All platform telemetry nominal' : 'No security alerts match your search'}
              </div>
              <p className="muted">No active infrastructure or security anomalies detected.</p>
            </div>
          ) : (
            <div className="stack-list">
              {filteredAlerts.map((a, idx) => (
                <div
                  key={a.id}
                  className="draft-card stagger-item"
                  style={{ animationDelay: `${idx * 35}ms` }}
                >
                  <div className="draft-top">
                    <div>
                      <div style={{ fontWeight: 700, fontSize: 14.5 }}>
                        <AlertTriangle
                          size={15}
                          style={{
                            verticalAlign: 'middle',
                            marginRight: 6,
                            color: a.severity === 'CRITICAL' ? '#dc2626' : '#d97706',
                          }}
                        />
                        {a.title}
                      </div>
                      <p className="muted" style={{ margin: '6px 0 0', fontSize: 13 }}>
                        {a.description}
                      </p>
                      <div className="muted" style={{ fontSize: 12, marginTop: 6 }}>
                        Source: {a.source} &middot; {formatCategoryLabel(a.alert_type)} &middot;{' '}
                        {new Date(a.created_at).toLocaleString()}
                      </div>
                    </div>
                    <div className="row-actions">
                      <span
                        className={`badge ${
                          a.severity === 'CRITICAL'
                            ? 'badge-rejected'
                            : a.severity === 'WARNING'
                            ? 'badge-review'
                            : 'badge-plan'
                        }`}
                      >
                        {formatStatusLabel(a.severity)}
                      </span>
                      <span
                        className={`badge ${
                          a.status === 'RESOLVED' ? 'badge-active' : 'badge-suspended'
                        }`}
                      >
                        {formatStatusLabel(a.status)}
                      </span>
                    </div>
                  </div>
                </div>
              ))}
            </div>
          )}
        </div>
      )}

      {subTab === 'backups' && (
        <div className="split-layout">
          <div className="card card-elevated">
            <div className="panel-header">
              <div>
                <h2>Encrypted DR Verification</h2>
                <p className="muted">
                  Trigger an atomic SHA-256 checksum parity check and record a verified restore audit snapshot.
                </p>
              </div>
              <span className="badge badge-plan">
                <Lock size={12} /> SHA-256 + AES-256-GCM
              </span>
            </div>

            <div className="stack">
              <p className="muted" style={{ margin: 0 }}>
                Validates PostgreSQL cluster consistency alongside encrypted document storage checksums and appends a tamper-evident verification audit record.
              </p>

              <button
                type="button"
                className="btn btn-primary"
                disabled={busyAction}
                onClick={() => void onVerifyBackup()}
              >
                <HardDriveDownload size={15} />
                {busyAction ? 'Verifying Snapshot...' : 'Create & Verify DR Snapshot'}
              </button>
            </div>
          </div>

          <div className="card">
            <div className="panel-header">
              <div>
                <h2>DR Backup Audit Log</h2>
                <p className="muted">Verified platform disaster-recovery snapshots.</p>
              </div>
            </div>

            {backups.length === 0 ? (
              <div className="empty-state">
                No DR verification records found yet. Click Create &amp; Verify DR Snapshot to run the first check.
              </div>
            ) : (
              <div className="stack-list">
                {backups.map((b, idx) => (
                  <div
                    key={b.id}
                    className="draft-card stagger-item"
                    style={{ animationDelay: `${idx * 35}ms` }}
                  >
                    <div className="draft-top">
                      <div>
                        <div style={{ fontWeight: 700, fontSize: 14 }}>{b.backup_label}</div>
                        <div className="muted" style={{ fontSize: 12.5, marginTop: 4 }}>
                          {formatCategoryLabel(b.backup_type)} &middot; {formatBytes(b.size_bytes)} &middot; By{' '}
                          {b.created_by}
                        </div>
                        <div className="muted" style={{ fontSize: 12, marginTop: 4 }}>
                          Checksum: <code>{b.checksum_sha256.slice(0, 22)}...</code>
                        </div>
                      </div>
                      <span
                        className={`badge ${
                          b.verification_status === 'VERIFIED' ? 'badge-active' : 'badge-review'
                        }`}
                      >
                        {formatStatusLabel(b.verification_status)}
                      </span>
                    </div>
                  </div>
                ))}
              </div>
            )}
          </div>
        </div>
      )}

      {subTab === 'exports' && (
        <div className="split-layout">
          <div className="card card-elevated">
            <div className="panel-header">
              <div>
                <h2>Request Compliance Data Export</h2>
                <p className="muted">
                  Generate DPDP Act / society statutory audit bundles for a specific tenant or platform-wide.
                </p>
              </div>
              <span className="badge badge-plan">
                <FileSpreadsheet size={12} /> Statutory Archive
              </span>
            </div>

            <form onSubmit={handleSubmitExport} className="stack">
              <div className="field">
                <label htmlFor="exp-society">Target Society Scope</label>
                <select
                  id="exp-society"
                  value={exportForm.societyId}
                  onChange={(e) => setExportForm((p) => ({ ...p, societyId: e.target.value }))}
                >
                  <option value="">All Platform Societies</option>
                  {activeSocieties.map((soc) => (
                    <option key={soc.id} value={soc.id}>
                      {soc.name} ({soc.city})
                    </option>
                  ))}
                </select>
              </div>

              <div className="field">
                <label htmlFor="exp-type">Export Bundle Type</label>
                <select
                  id="exp-type"
                  value={exportForm.type}
                  onChange={(e) => setExportForm((p) => ({ ...p, type: e.target.value }))}
                >
                  <option value="SOCIETY_AUDIT_BUNDLE">Complete Society Audit Bundle</option>
                  <option value="FINANCIAL_LEDGER_EXPORT">General Ledger &amp; Billing Register</option>
                  <option value="DOCUMENT_VERIFICATION_LOG">Document Vault Verification Register</option>
                </select>
              </div>

              <div className="field">
                <label htmlFor="exp-reason">Compliance / Audit Purpose *</label>
                <input
                  id="exp-reason"
                  required
                  placeholder="e.g. Annual statutory CHS audit FY 2026-27"
                  value={exportForm.reason}
                  onChange={(e) => setExportForm((p) => ({ ...p, reason: e.target.value }))}
                />
              </div>

              <button
                type="submit"
                className="btn btn-primary"
                disabled={busyAction || exportForm.reason.trim().length < 4}
              >
                <FileSpreadsheet size={15} />
                {busyAction ? 'Preparing Export...' : 'Generate Audit Export'}
              </button>
            </form>
          </div>

          <div className="card">
            <div className="panel-header">
              <div>
                <h2>Compliance Export History</h2>
                <p className="muted">Audit bundles logged in platform compliance register.</p>
              </div>
            </div>

            {exportsList.length === 0 ? (
              <div className="empty-state">
                No compliance exports requested yet. Submit the form on the left to generate a register.
              </div>
            ) : (
              <div className="stack-list">
                {exportsList.map((exp, idx) => (
                  <div
                    key={exp.id}
                    className="draft-card stagger-item"
                    style={{ animationDelay: `${idx * 35}ms` }}
                  >
                    <div className="draft-top">
                      <div>
                        <div style={{ fontWeight: 700, fontSize: 14 }}>
                          {formatCategoryLabel(exp.export_type)}
                        </div>
                        <div className="muted" style={{ fontSize: 12.5, marginTop: 4 }}>
                          {exp.reason || 'Statutory audit'} &middot; Requested by {exp.requested_by}
                        </div>
                        <div className="muted" style={{ fontSize: 12, marginTop: 3 }}>
                          Range: {exp.date_range_start} to {exp.date_range_end}
                        </div>
                      </div>
                      <span className="badge badge-active">
                        {formatStatusLabel(exp.status || 'COMPLETED')}
                      </span>
                    </div>
                  </div>
                ))}
              </div>
            )}
          </div>
        </div>
      )}

      {/* Jira-Style Ticket Detail & Evidence Modal */}
      {selectedTicket && (
        <div className="modal-backdrop" role="dialog" aria-modal="true">
          <div className="modal-dialog" style={{ maxWidth: 680, maxHeight: '88vh', overflowY: 'auto' }}>
            <div className="panel-header">
              <div>
                <div className="row-actions" style={{ marginBottom: 6 }}>
                  <span className="badge badge-plan">{selectedTicket.ticket_number}</span>
                  {selectedTicket.issue_type && (
                    <span className="badge badge-review">
                      {formatStatusLabel(selectedTicket.issue_type)}
                    </span>
                  )}
                  <span className="badge badge-active">{formatStatusLabel(selectedTicket.status)}</span>
                </div>
                <h3 style={{ margin: 0 }}>{selectedTicket.subject}</h3>
                <p className="muted">
                  {selectedTicket.society_name} &middot; Reporter: {selectedTicket.reporter_name} &middot;{' '}
                  {new Date(selectedTicket.created_at).toLocaleString()}
                </p>
              </div>
              <button
                type="button"
                className="btn btn-ghost btn-sm"
                onClick={() => setSelectedTicketId(null)}
              >
                <X size={15} />
              </button>
            </div>

            <div className="stack">
              <div className="spotlight-row" style={{ cursor: 'default' }}>
                <div style={{ width: '100%' }}>
                  <strong style={{ fontSize: 13 }}>Issue Description</strong>
                  <div style={{ fontSize: 13.5, marginTop: 4, whiteSpace: 'pre-wrap' }}>
                    {selectedTicket.description || selectedTicket.subject}
                  </div>
                  {selectedTicket.steps_to_reproduce && (
                    <div style={{ marginTop: 10 }}>
                      <strong style={{ fontSize: 13 }}>Steps to Reproduce / Context</strong>
                      <div style={{ fontSize: 13, marginTop: 3, whiteSpace: 'pre-wrap' }}>
                        {selectedTicket.steps_to_reproduce}
                      </div>
                    </div>
                  )}
                </div>
              </div>

              <div>
                <strong style={{ fontSize: 13.5 }}>
                  <Paperclip size={14} style={{ verticalAlign: 'middle', marginRight: 5 }} />
                  Attached Evidences ({selectedTicket.evidences?.length ?? 0})
                </strong>
                {!selectedTicket.evidences || selectedTicket.evidences.length === 0 ? (
                  <p className="muted" style={{ marginTop: 6 }}>
                    No screenshots or evidence files attached to this ticket.
                  </p>
                ) : (
                  <div className="structure-grid" style={{ marginTop: 8 }}>
                    {selectedTicket.evidences.map((ev) => (
                      <div key={ev.id} className="structure-card">
                        {ev.dataUri && ev.mimeType?.startsWith('image/') && (
                          <img
                            src={ev.dataUri}
                            alt={ev.fileName}
                            style={{
                              width: '100%',
                              height: 110,
                              objectFit: 'cover',
                              borderRadius: 8,
                              marginBottom: 6,
                            }}
                          />
                        )}
                        <strong style={{ fontSize: 12.5 }}>{ev.fileName}</strong>
                        <span className="muted" style={{ fontSize: 11.5 }}>
                          {ev.mimeType} {ev.sizeBytes ? `(${formatBytes(ev.sizeBytes)})` : ''}
                        </span>
                        {ev.caption && (
                          <span className="muted" style={{ fontSize: 11.5 }}>
                            {ev.caption}
                          </span>
                        )}
                      </div>
                    ))}
                  </div>
                )}
              </div>

              <div>
                <strong style={{ fontSize: 13.5 }}>
                  <MessageSquare size={14} style={{ verticalAlign: 'middle', marginRight: 5 }} />
                  Discussion Thread ({selectedTicket.comments?.length ?? 0})
                </strong>
                <div className="stack-list" style={{ marginTop: 8 }}>
                  {(selectedTicket.comments ?? []).map((cm) => (
                    <div key={cm.id} className="spotlight-row" style={{ cursor: 'default' }}>
                      <div style={{ width: '100%' }}>
                        <div className="row-actions" style={{ justifyContent: 'space-between' }}>
                          <strong style={{ fontSize: 13 }}>
                            {cm.authorName}{' '}
                            <span className="badge badge-plan" style={{ marginLeft: 4 }}>
                              {formatRoleLabel(cm.authorRole)}
                            </span>
                          </strong>
                          <span className="muted" style={{ fontSize: 11.5 }}>
                            {new Date(cm.createdAt).toLocaleString()}
                          </span>
                        </div>
                        <div style={{ fontSize: 13, marginTop: 4 }}>{cm.message}</div>
                      </div>
                    </div>
                  ))}
                </div>

                <form onSubmit={handleSubmitReply} className="row-actions" style={{ marginTop: 10 }}>
                  <input
                    className="search-input"
                    style={{ flex: 1 }}
                    placeholder="Write an update or question back to Society Admin..."
                    value={replyText}
                    onChange={(e) => setReplyText(e.target.value)}
                  />
                  <button
                    type="submit"
                    className="btn btn-primary btn-sm"
                    disabled={busyAction || replyText.trim().length < 2}
                  >
                    <Send size={13} /> Post Comment
                  </button>
                </form>
              </div>
            </div>
          </div>
        </div>
      )}

      {modalAction && (
        <div className="modal-backdrop" role="dialog" aria-modal="true">
          <div className="modal-dialog">
            <div className="panel-header">
              <div>
                <h3>
                  {modalAction.kind === 'escalate'
                    ? `Escalate Ticket ${modalAction.ticket.ticket_number}`
                    : `Resolve Ticket ${modalAction.ticket.ticket_number}`}
                </h3>
                <p className="muted">{modalAction.ticket.subject}</p>
              </div>
              <button
                type="button"
                className="btn btn-ghost btn-sm"
                onClick={() => setModalAction(null)}
              >
                <X size={15} />
              </button>
            </div>

            <form onSubmit={handleSubmitTicketModal} className="stack">
              <div className="field">
                <label htmlFor="modal-notes">
                  {modalAction.kind === 'escalate'
                    ? 'Escalation Reason *'
                    : 'Resolution Summary *'}
                </label>
                <textarea
                  id="modal-notes"
                  required
                  value={modalNotes}
                  onChange={(e) => setModalNotes(e.target.value)}
                  placeholder={
                    modalAction.kind === 'escalate'
                      ? 'Describe engineering blocker or SLA escalation reason...'
                      : 'Summarize fix applied and verification outcome...'
                  }
                />
                {modalError && <div className="field-check invalid">{modalError}</div>}
              </div>

              <div className="row-actions" style={{ justifyContent: 'flex-end' }}>
                <button
                  type="button"
                  className="btn btn-ghost"
                  onClick={() => setModalAction(null)}
                >
                  Cancel
                </button>
                <button
                  type="submit"
                  className={`btn ${modalAction.kind === 'resolve' ? 'btn-success' : 'btn-primary'}`}
                  disabled={busyAction}
                >
                  {busyAction
                    ? 'Saving...'
                    : modalAction.kind === 'resolve'
                    ? 'Confirm Resolution'
                    : 'Confirm Escalation'}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}

      {newTicketOpen && (
        <div className="modal-backdrop" role="dialog" aria-modal="true">
          <div className="modal-dialog" style={{ maxWidth: 540 }}>
            <div className="panel-header">
              <div>
                <h3>Log Jira-Style Support Issue</h3>
                <p className="muted">Record a bug, escalation, or request for a managed society.</p>
              </div>
              <button
                type="button"
                className="btn btn-ghost btn-sm"
                onClick={() => setNewTicketOpen(false)}
              >
                <X size={15} />
              </button>
            </div>

            <form onSubmit={handleSubmitNewTicket} className="stack">
              <div className="field">
                <label htmlFor="nt-society">Society *</label>
                <select
                  id="nt-society"
                  value={newTicketForm.societyId || activeSocieties[0]?.id || ''}
                  onChange={(e) => setNewTicketForm((p) => ({ ...p, societyId: e.target.value }))}
                >
                  {activeSocieties.map((soc) => (
                    <option key={soc.id} value={soc.id}>
                      {soc.name} ({soc.city})
                    </option>
                  ))}
                </select>
              </div>

              <div className="form-grid">
                <div className="field">
                  <label htmlFor="nt-type">Issue Type</label>
                  <select
                    id="nt-type"
                    value={newTicketForm.issueType}
                    onChange={(e) => setNewTicketForm((p) => ({ ...p, issueType: e.target.value }))}
                  >
                    <option value="BUG">Bug Report</option>
                    <option value="ESCALATION">Escalation</option>
                    <option value="FEATURE_REQUEST">Feature Request</option>
                    <option value="HARDWARE_ISSUE">Hardware / Gate Issue</option>
                    <option value="BILLING_DISPUTE">Billing Query</option>
                    <option value="SUPPORT">General Support</option>
                  </select>
                </div>

                <div className="field">
                  <label htmlFor="nt-mod">Affected Module</label>
                  <select
                    id="nt-mod"
                    value={newTicketForm.moduleArea}
                    onChange={(e) => setNewTicketForm((p) => ({ ...p, moduleArea: e.target.value }))}
                  >
                    <option value="GENERAL">General / Portal</option>
                    <option value="GATE_SECURITY">Gate &amp; Visitors</option>
                    <option value="BILLING_LEDGER">Billing &amp; Ledger</option>
                    <option value="DOCUMENTS_VAULT">Documents &amp; KYC</option>
                    <option value="HARDWARE_ANPR">ANPR &amp; Boom Barriers</option>
                    <option value="APP_UI">Mobile App UI</option>
                  </select>
                </div>
              </div>

              <div className="field">
                <label htmlFor="nt-subject">Summary / Title *</label>
                <input
                  id="nt-subject"
                  required
                  placeholder="Concise issue summary"
                  value={newTicketForm.subject}
                  onChange={(e) => setNewTicketForm((p) => ({ ...p, subject: e.target.value }))}
                />
              </div>

              <div className="field">
                <label htmlFor="nt-desc">Detailed Description *</label>
                <textarea
                  id="nt-desc"
                  required
                  rows={3}
                  placeholder="Describe expected vs actual behaviour and business impact..."
                  value={newTicketForm.description}
                  onChange={(e) => setNewTicketForm((p) => ({ ...p, description: e.target.value }))}
                />
              </div>

              <div className="field">
                <label htmlFor="nt-steps">Steps to Reproduce (optional)</label>
                <textarea
                  id="nt-steps"
                  rows={2}
                  placeholder="1. Open... 2. Tap... 3. Observe..."
                  value={newTicketForm.stepsToReproduce}
                  onChange={(e) =>
                    setNewTicketForm((p) => ({ ...p, stepsToReproduce: e.target.value }))
                  }
                />
              </div>

              <div className="form-grid">
                <div className="field">
                  <label htmlFor="nt-cat">Category</label>
                  <select
                    id="nt-cat"
                    value={newTicketForm.category}
                    onChange={(e) => setNewTicketForm((p) => ({ ...p, category: e.target.value }))}
                  >
                    <option value="TECHNICAL">Technical Support</option>
                    <option value="HARDWARE_INTEGRATION">Hardware Integration</option>
                    <option value="BILLING">Billing &amp; Finance</option>
                    <option value="ONBOARDING">Onboarding Desk</option>
                  </select>
                </div>

                <div className="field">
                  <label htmlFor="nt-prio">Priority</label>
                  <select
                    id="nt-prio"
                    value={newTicketForm.priority}
                    onChange={(e) => setNewTicketForm((p) => ({ ...p, priority: e.target.value }))}
                  >
                    <option value="CRITICAL">Critical</option>
                    <option value="HIGH">High</option>
                    <option value="MEDIUM">Medium</option>
                    <option value="LOW">Low</option>
                  </select>
                </div>
              </div>

              <div className="row-actions" style={{ justifyContent: 'flex-end' }}>
                <button
                  type="button"
                  className="btn btn-ghost"
                  onClick={() => setNewTicketOpen(false)}
                >
                  Cancel
                </button>
                <button
                  type="submit"
                  className="btn btn-primary"
                  disabled={busyAction || newTicketForm.subject.trim().length < 5}
                >
                  Create Support Issue
                </button>
              </div>
            </form>
          </div>
        </div>
      )}
    </div>
  );
}
