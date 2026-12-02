import React, { useCallback } from 'react';
import { WorkflowWorkspaceScreen, type WorkflowRecord } from '../../../ui/patterns/WorkflowWorkspaceScreen';
import { apiClient } from '../../../core/api/apiClient';
import { getCurrentSession } from '../../../core/auth/sessionMemory';

export function EvChargingSessionPlaceholderScreen({ route, navigation }: LegacyScreenProps) {
  const sessionId = route?.params?.sessionId ?? 'EV-BAY-01';
  const session = getCurrentSession();

  const loadChargers = useCallback(async (): Promise<readonly WorkflowRecord[]> => {
    try {
      const chargers = await apiClient.get<ReadonlyArray<{ id?: string; name?: string; powerKw?: number; status?: string }>>(
        '/hardware/ev-chargers/sessions',
      );
      if (!Array.isArray(chargers)) return [];
      return chargers.map((charger, idx) => ({
        id: charger.id ?? `ev-${idx}`,
        title: charger.name ?? `EV Fast Charger #${idx + 1}`,
        subtitle: `${charger.powerKw ?? 22} kW OCPP 2.0 • Bay ${charger.id ?? idx + 1}`,
        status: charger.status ?? 'AVAILABLE',
      }));
    } catch {
      return [];
    }
  }, []);

  return (
    <WorkflowWorkspaceScreen
      title="EV Charging Session Telemetry"
      subtitle="Start, monitor, or stop OCPP 2.0 EV charging sessions with automatic unit-bill kWh metering."
      badgeLabel="OCPP 2.0 LIVE"
      workflowCode="EV_SESSION"
      icon="flash-outline"
      accentColors={['#065F46', '#10B981']}
      fields={[
        { key: 'action', label: 'Session Command', options: ['START_SESSION', 'STOP_SESSION', 'RESERVE_BAY'], required: true },
        { key: 'chargerId', label: 'Charger Bay ID', defaultValue: sessionId, placeholder: 'e.g., EV-BAY-01', required: true },
        { key: 'unitLabel', label: 'Billing Flat / Unit', defaultValue: session?.unitLabel ?? 'A-1204', required: true },
        { key: 'limitKwh', label: 'Target Energy Cut-Off (kWh)', defaultValue: '25', keyboardType: 'numeric' },
      ]}
      presets={[
        { label: 'Start 25 kWh Charge', values: { action: 'START_SESSION', chargerId: sessionId, unitLabel: session?.unitLabel ?? 'A-1204', limitKwh: '25' } },
        { label: 'Stop & Post to Bill', values: { action: 'STOP_SESSION', chargerId: sessionId, unitLabel: session?.unitLabel ?? 'A-1204', limitKwh: '18.5' } },
      ]}
      submitLabel="Dispatch OCPP Charger Command"
      successTitle="EV Charger Session Updated"
      recordsTitle="Installed Society EV Chargers"
      onLoadRecords={loadChargers}
      onSubmit={async (values) => {
        return apiClient.post<JsonValue>('/hardware/ev-chargers/sessions/start', {
          chargerId: values.chargerId,
          command: values.action,
          unitLabel: values.unitLabel,
          limitKwh: Number(values.limitKwh || '25'),
        });
      }}
      onBack={() => navigation.goBack()}
    />
  );
}
