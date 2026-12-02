import React, { useState } from 'react';
import { WorkflowWorkspaceScreen, type WorkflowRecord } from '../../../../../ui/patterns/WorkflowWorkspaceScreen';
import { FilePickerButton } from '../../../../../shared/files/FilePickerButton';
import { SelectedFileCard } from '../../../../../shared/files/SelectedFileCard';
import type { SelectedFile } from '../../../../../shared/files/filePicker.types';
import { apiClient } from '../../../../../core/api/apiClient';

export function EvidenceAttachmentPlaceholderScreen({ navigation }: NavigationOnlyScreenProps) {
  const [selectedFile, setSelectedFile] = useState<SelectedFile | null>(null);
  const [records, setRecords] = useState<WorkflowRecord[]>([]);

  return (
    <WorkflowWorkspaceScreen
      title="Dispute Evidence Vault"
      subtitle="Attach timestamped photos, acoustic logs, or security receipts directly to an inter-flat mediation case."
      badgeLabel="PROOF UPLOAD"
      workflowCode="EVIDENCE"
      icon="camera-outline"
      accentColors={['#0369A1', '#0284C7']}
      topSection={
        selectedFile ? (
          <SelectedFileCard file={selectedFile} onRemove={() => setSelectedFile(null)} />
        ) : (
          <FilePickerButton onFilePicked={setSelectedFile} />
        )
      }
      fields={[
        { key: 'evidenceType', label: 'Proof Type', options: ['PHOTO_DAMAGE', 'WATER_SEEPAGE_VIDEO', 'SECURITY_LOG', 'REPAIR_ESTIMATE'], required: true },
        { key: 'caseId', label: 'Inter-Flat Issue ID', defaultValue: 'issue-water-01', placeholder: 'e.g., issue-water-01', required: true },
        { key: 'caption', label: 'Timestamp & Context Note', placeholder: 'Describe what this evidence confirms...', multiline: true, required: true },
      ]}
      presets={[
        { label: 'Ceiling Leak Snapshot', values: { evidenceType: 'WATER_SEEPAGE_VIDEO', caseId: 'issue-water-01', caption: 'Captured active dampness patch above master bathroom shaft at 09:30 AM.' } },
      ]}
      submitLabel="Attach Evidence to Case"
      successTitle="Evidence Attached Securely"
      recordsTitle="Case Evidence Attachments"
      initialRecords={records}
      onSubmit={async (values) => {
        const issueId = encodeURIComponent(values.caseId || 'issue-water-01');
        const res = await apiClient.post<JsonValue>(`/inter-flat/issues/${issueId}/add-evidence`, {
          evidenceType: values.evidenceType,
          note: values.caption,
          fileName: selectedFile?.name ?? 'evidence-capture.jpg',
        });
        setRecords((prev) => [
          {
            id: `ev-${Date.now()}`,
            title: selectedFile?.name ?? values.evidenceType ?? 'Evidence File',
            subtitle: `${values.caseId} • ${values.caption}`,
            status: 'SEALED',
            timestamp: 'Just now',
          },
          ...prev,
        ]);
        return res;
      }}
      onBack={() => navigation.goBack()}
    />
  );
}
