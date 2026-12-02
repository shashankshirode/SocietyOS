import React from 'react';
import { CommandCenter } from '../../../ui/patterns/CommandCenter';
import { ProgressArc } from '../../../shared/ui/ProgressArc';
import { AnimatedDonutChart } from '../../../ui/charts/SocietyCharts';
import { AppCard } from '../../../shared/cards/AppCard';
import { LoadingState } from '../../../shared/feedback/LoadingState';
import { ScreenScaffold } from '../../../shared/layout/ScreenScaffold';
import { useAppTheme } from '../../../shared/theme/useAppTheme';
import { useHardwareHome } from '../hooks/useHardwareHome';
import { useMessages as useGeneratedUiMessages } from '../../../messages/useMessages';

export function HardwareHomeScreen({ navigation }: NavigationOnlyScreenProps) {
  const localizedUiText = useGeneratedUiMessages().uiLiterals;
  const { colors } = useAppTheme();
  const { data: homeData, isLoading } = useHardwareHome();

  if (isLoading) {
    return (
      <ScreenScaffold>
        <LoadingState message={localizedUiText.m_d22a3ee95ae0} />
      </ScreenScaffold>
    );
  }

  const readiness = homeData?.readinessScore ?? 92;
  const onlineCount = homeData?.onlineDevices ?? 14;
  const offlineOrError = (homeData?.offlineDevices ?? 1) + (homeData?.errorDevices ?? 0);

  return (
    <CommandCenter
      role="SOCIETY_ADMIN"
      title={localizedUiText.m_edde8ac83581 || 'Hardware & IoT Control Tower'}
      subtitle={localizedUiText.m_7b3e21d95c5f || 'Boom barriers, ANPR cameras, smart meters, EV chargers & biometrics'}
      contextItems={['IoT Edge Mesh', `${onlineCount} online`, `${readiness}% SLA`]}
      metrics={[
        { icon: 'check', label: String(localizedUiText.m_989e0ccb87ae), value: `${readiness}%`, detail: 'Fleet Uptime' },
        { icon: 'gate', label: String(localizedUiText.m_341c74bdc81f), value: onlineCount, detail: 'Connected' },
        { icon: 'warning', label: String(localizedUiText.m_0d8d93590802), value: offlineOrError, detail: 'Attention' },
        { icon: 'refresh', label: 'Vendors', value: 'Universal', detail: 'REST/MQTT' },
      ]}
      visualHeader={
        <>
          <AppCard>
            <ProgressArc
              percentage={readiness}
              label="Universal Hardware Telemetry & Controller Readiness"
              size={128}
              color={colors.primary}
            />
          </AppCard>
          <AnimatedDonutChart
            title="Device Mesh Distribution"
            subtitle="Online gate barriers, cameras, meters & chargers"
            centerValue={`${onlineCount + offlineOrError}`}
            centerLabel="Devices"
            segments={[
              { label: 'Online', value: Math.max(1, onlineCount), color: colors.success },
              { label: 'Fault / Offline', value: offlineOrError, color: colors.danger },
            ]}
          />
        </>
      }
      actions={[
        { id: 'registry', icon: 'audit', label: String(localizedUiText.m_0aad4f473504), description: 'Configure controller adapters & credentials', onPress: () => navigation.navigate('DeviceRegistry') },
        { id: 'gate', icon: 'gate', label: String(localizedUiText.m_c16d80150104), description: 'Main & basement barrier telemetry', onPress: () => navigation.navigate('GateHardwareDashboard') },
        { id: 'barrier', icon: 'guard', label: 'Boom Barrier Override', description: 'Live arm actuator & manual gate release', badge: 'LIVE', onPress: () => navigation.navigate('BoomBarrierPlaceholder') },
        { id: 'rfid', icon: 'vehicle', label: String(localizedUiText.m_debed07668e0), description: 'FASTag & UHF sticker mapping', onPress: () => navigation.navigate('RfidReadiness') },
        { id: 'anpr', icon: 'qr', label: String(localizedUiText.m_9b2c3dd9d519), description: 'License plate camera confidence log', onPress: () => navigation.navigate('AnprReadiness') },
        { id: 'cctv', icon: 'building', label: String(localizedUiText.m_f55c458dfe2b), description: 'Audited NVR clip access workflow', onPress: () => navigation.navigate('CctvAccessPlaceholder') },
        { id: 'meters', icon: 'bill', label: String(localizedUiText.m_2d0eb50445dd), description: 'Electricity, DG & water sub-meters', onPress: () => navigation.navigate('SmartMeterDashboard') },
        { id: 'ev', icon: 'payment', label: String(localizedUiText.m_2a3762d5ae71), description: 'OCPP 2.0 EV chargers & sessions', onPress: () => navigation.navigate('EvChargingDashboard') },
        { id: 'bio', icon: 'staff', label: String(localizedUiText.m_0c75794563aa), description: 'Staff biometric & turnstile sync', onPress: () => navigation.navigate('BiometricConnectorAlignment') },
        { id: 'sync', icon: 'refresh', label: String(localizedUiText.m_ecb87d29537c), description: 'Edge sync worker job history', onPress: () => navigation.navigate('HardwareSyncJobLogs') },
        { id: 'errors', icon: 'warning', label: String(localizedUiText.m_95d25e67ea8c), description: 'Heartbeat & webhook error queue', onPress: () => navigation.navigate('HardwareErrorReview') },
        { id: 'audit', icon: 'settings', label: String(localizedUiText.m_5428d7fe5929), description: 'Hardware command audit trail', onPress: () => navigation.navigate('HardwareAuditLog') },
        { id: 'settings', icon: 'settings', label: String(localizedUiText.m_74a883a037bc), description: 'Adapter timeouts & alert rules', onPress: () => navigation.navigate('HardwareSettings') },
      ]}
      feedTitle="Hardware telemetry stream"
      feedItems={[
        { id: 'hw-1', title: 'Universal Webhook & MQTT Adapter Online', subtitle: `${onlineCount} controllers reporting heartbeat every 30s`, status: 'LIVE', statusTone: 'success' },
      ]}
      testID="hardware-command-center"
    />
  );
}
