import React from 'react';
import { NavigationOnlyScreenProps } from '../../../app/navigation/navigation.types';
import { AutomationPlaceholderScreen } from './AutomationPlaceholderScreen';
import { useMessages as useGeneratedUiMessages } from '../../../messages/useMessages';

export function BillExplanationAssistantPlaceholderScreen({ navigation }: NavigationOnlyScreenProps) {
  const localizedUiText = useGeneratedUiMessages().uiLiterals;
  return (
    <AutomationPlaceholderScreen
      featureName={localizedUiText.m_capability_bill_explanation || 'Bill Explanation Assistant'}
      description={localizedUiText.m_placeholder_bill_explanation || 'Break down maintenance charge heads, sinking fund ratios, water meters, and late-fee rules.'}
      workflowCode="BILL_AI"
      icon="receipt-outline"
      endpointPath="/ai/draft-notice"
      method="POST"
      fields={[
        { key: 'billMonth', label: 'Billing Cycle', options: ['2026-11', '2026-10', '2026-09'], required: true },
        { key: 'topic', label: 'Question / Charge Head', placeholder: 'e.g., Why did sinking fund increase by INR 450?', multiline: true, required: true },
      ]}
      presets={[
        { label: 'Explain Sinking Fund', values: { billMonth: '2026-11', topic: 'Explain 0.25% construction cost formula and non-occupancy charge breakdown.' } },
      ]}
      navigation={navigation}
    />
  );
}
