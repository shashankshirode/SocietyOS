import React, { useCallback } from 'react';
import { WorkflowWorkspaceScreen, type WorkflowRecord } from '../../../../ui/patterns/WorkflowWorkspaceScreen';
import { useRfidReadiness } from '../hooks/useRfidReadiness';
import { apiClient } from '../../../../core/api/apiClient';
import { getCurrentSession } from '../../../../core/auth/sessionMemory';

export function RfidReadinessPlaceholderScreen({ navigation }: NavigationOnlyScreenProps) {
  const { submit } = useRfidReadiness();

  const loadRfidTags = useCallback(async (): Promise<readonly WorkflowRecord[]> => {
    try {
      const tags = await apiClient.get<ReadonlyArray<{ id?: string; tagCode?: string; vehicleNumber?: string; unitLabel?: string; status?: string }>>(
        '/hardware/rfid/tags',
      );
      if (!Array.isArray(tags)) return [];
      return tags.map((tag, idx) => ({
        id: tag.id ?? `rfid-${idx}`,
        title: `${tag.vehicleNumber ?? 'Vehicle'} • Tag ${tag.tagCode ?? 'FASTAG'}`,
        subtitle: `Unit ${tag.unitLabel ?? 'A-101'} • Gate UHF Reader`,
        status: tag.status ?? 'ACTIVE',
      }));
    } catch {
      return [];
    }
  }, []);

  return (
    <WorkflowWorkspaceScreen
      title="RFID & Boom Barrier Tags"
      subtitle="Enroll windshield UHF/FASTag identifiers and test boom-barrier transponder readiness."
      badgeLabel="UHF GATE ACCESS"
      workflowCode="RFID_GATE"
      icon="radio-outline"
      accentColors={['#0F766E', '#059669']}
      fields={[
        { key: 'gateLane', label: 'Barrier Reader Lane', options: ['MAIN_IN_LANE_1', 'MAIN_OUT_LANE_2', 'BASEMENT_ENTRY'], required: true },
        { key: 'vehicleNumber', label: 'Vehicle Registration Number', placeholder: 'e.g., MH-02-AB-1234', required: true },
        { key: 'tagCode', label: 'RFID / FASTag EPC Code', placeholder: 'e.g., EPC-90210-PALM', required: true },
        { key: 'unitLabel', label: 'Assigned Flat / Unit', defaultValue: getCurrentSession()?.unitLabel ?? 'A-101', required: true },
      ]}
      presets={[
        { label: 'Register Resident SUV', values: { gateLane: 'MAIN_IN_LANE_1', vehicleNumber: 'MH-02-EQ-7788', tagCode: 'EPC-UHF-7788', unitLabel: getCurrentSession()?.unitLabel ?? 'A-101' } },
        { label: 'Test Basement Reader', values: { gateLane: 'BASEMENT_ENTRY', vehicleNumber: 'MH-02-AB-4410', tagCode: 'EPC-UHF-4410', unitLabel: getCurrentSession()?.unitLabel ?? 'A-101' } },
      ]}
      submitLabel="Register Tag & Ping Barrier"
      successTitle="RFID Tag Enrolled & Tested"
      recordsTitle="Active Society RFID Tags"
      onLoadRecords={loadRfidTags}
      onSubmit={async (values) => {
        await apiClient.post<JsonValue>('/hardware/rfid/tags', {
          tagCode: values.tagCode,
          vehicleNumber: values.vehicleNumber,
          unitLabel: values.unitLabel,
          gateLane: values.gateLane,
        });
        return submit({
          id: values.tagCode ?? 'rfid-check',
          tagCode: values.tagCode ?? '',
          vehicleNumber: values.vehicleNumber ?? '',
        });
      }}
      onBack={() => navigation.goBack()}
    />
  );
}
