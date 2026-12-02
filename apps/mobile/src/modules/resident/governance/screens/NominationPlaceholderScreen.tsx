import React, { useCallback } from 'react';
import { WorkflowWorkspaceScreen, type WorkflowRecord } from '../../../../ui/patterns/WorkflowWorkspaceScreen';
import { useElectionReadiness } from '../hooks/useElectionReadiness';
import { apiClient } from '../../../../core/api/apiClient';
import { getCurrentSession } from '../../../../core/auth/sessionMemory';

export function NominationPlaceholderScreen({ navigation }: NavigationOnlyScreenProps) {
  const { submit } = useElectionReadiness();
  const session = getCurrentSession();

  const loadNominations = useCallback(async (): Promise<readonly WorkflowRecord[]> => {
    try {
      const items = await apiClient.get<ReadonlyArray<{ id?: string; candidateName?: string; position?: string; seconderName?: string; status?: string }>>(
        '/governance/elections/election-1/nominations',
      );
      if (!Array.isArray(items)) return [];
      return items.map((item, idx) => ({
        id: item.id ?? `nom-${idx}`,
        title: `${item.candidateName ?? 'Candidate'} • ${item.position ?? 'Member'}`,
        subtitle: `Seconded by ${item.seconderName ?? 'Verified Owner'}`,
        status: item.status ?? 'SUBMITTED',
      }));
    } catch {
      return [];
    }
  }, []);

  return (
    <WorkflowWorkspaceScreen
      title="Committee Nomination Filing"
      subtitle="Submit a verified candidate nomination with proposer/seconder details and manifesto pledge."
      badgeLabel="CANDIDATURE"
      workflowCode="NOMINATION"
      icon="person-add-outline"
      accentColors={['#5B21B6', '#8B5CF6']}
      fields={[
        { key: 'position', label: 'Contesting Position', options: ['SECRETARY', 'TREASURER', 'PRESIDENT', 'COMMITTEE_MEMBER'], required: true },
        { key: 'candidateName', label: 'Candidate Full Name', defaultValue: session?.name ?? '', placeholder: 'Enter full legal name', required: true },
        { key: 'seconderName', label: 'Seconder / Proposer Name & Flat', placeholder: 'e.g., Meera Nair (B-804)', required: true },
        { key: 'manifesto', label: 'Key Agenda & Manifesto', placeholder: 'Solar rooftop, zero-paper billing, EV bays...', multiline: true, required: true },
      ]}
      presets={[
        { label: 'Committee Member Filing', values: { position: 'COMMITTEE_MEMBER', candidateName: session?.name ?? 'Ananya Sharma', seconderName: 'Vikram Patel (C-302)', manifesto: 'Transparent vendor tenders and 24-hour complaint SLA compliance.' } },
      ]}
      submitLabel="File Digital Nomination"
      successTitle="Nomination Submitted to Returning Officer"
      recordsTitle="Filed Nominations"
      onLoadRecords={loadNominations}
      onSubmit={async (values) => {
        const res = await apiClient.post<JsonValue>('/governance/elections/election-1/nominations', {
          candidateName: values.candidateName,
          position: values.position,
          seconderName: values.seconderName,
          manifesto: values.manifesto,
        });
        await submit({ id: values.candidateName ?? 'nomination' });
        return res;
      }}
      onBack={() => navigation.goBack()}
    />
  );
}
