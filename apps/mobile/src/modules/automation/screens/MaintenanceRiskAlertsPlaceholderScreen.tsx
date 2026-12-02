import React from 'react';
import { NavigationOnlyScreenProps } from '../../../app/navigation/navigation.types';
import { AutomationPlaceholderScreen } from './AutomationPlaceholderScreen';
import { useMessages as useGeneratedUiMessages } from '../../../messages/useMessages';

export function MaintenanceRiskAlertsPlaceholderScreen({ navigation }: NavigationOnlyScreenProps) {
  const localizedUiText = useGeneratedUiMessages().uiLiterals;
  return (
    <AutomationPlaceholderScreen
      featureName={localizedUiText.m_capability_maintenance_risk || 'Maintenance Risk Alerts'}
      description={localizedUiText.m_placeholder_maintenance_risk || 'Predict elevator, DG set, WTP pump & fire-hydrant failures before downtime strikes.'}
      workflowCode="RISK_AI"
      icon="pulse-outline"
      endpointPath="/reports/health-score"
      method="GET"
      fields={[
        { key: 'assetCategory', label: 'Critical Infrastructure System', options: ['ALL_SYSTEMS', 'ELEVATORS', 'DG_SETS', 'FIRE_HYDRANT', 'WATER_PUMPS'], required: true },
        { key: 'windowDays', label: 'Lookahead Horizon (Days)', defaultValue: '30', keyboardType: 'numeric', required: true },
      ]}
      presets={[
        { label: '30-Day Lift & DG Audit', values: { assetCategory: 'ELEVATORS', windowDays: '30' } },
      ]}
      navigation={navigation}
    />
  );
}
