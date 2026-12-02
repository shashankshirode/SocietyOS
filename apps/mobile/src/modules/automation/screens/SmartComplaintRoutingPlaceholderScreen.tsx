import React from 'react';
import { NavigationOnlyScreenProps } from '../../../app/navigation/navigation.types';
import { AutomationPlaceholderScreen } from './AutomationPlaceholderScreen';
import { useMessages as useGeneratedUiMessages } from '../../../messages/useMessages';

export function SmartComplaintRoutingPlaceholderScreen({ navigation }: NavigationOnlyScreenProps) {
  const localizedUiText = useGeneratedUiMessages().uiLiterals;
  return (
    <AutomationPlaceholderScreen
      featureName={localizedUiText.m_capability_complaint_routing || 'Smart Complaint Routing'}
      description={localizedUiText.m_placeholder_complaint_routing || 'Auto-classify resident grievances, assign SLA priority, and route to the right technician.'}
      workflowCode="AI_TRIAGE"
      icon="git-branch-outline"
      endpointPath="/ai/triage-complaint"
      method="POST"
      fields={[
        { key: 'category', label: 'Hint Category', options: ['PLUMBING', 'ELECTRICAL', 'LIFT_SAFETY', 'SECURITY', 'HOUSEKEEPING'], required: true },
        { key: 'title', label: 'Complaint Title', placeholder: 'e.g., Overhead water seepage in Wing B', required: true },
        { key: 'description', label: 'Complaint Description', placeholder: 'Describe symptoms and flat location...', multiline: true, required: true },
      ]}
      presets={[
        { label: 'Water Seepage Case', values: { category: 'PLUMBING', title: 'Bathroom ceiling leak in B-502', description: 'Continuous dripping from shaft pipeline affecting B-502 & B-402.' } },
        { label: 'Lift Stuck Alert', values: { category: 'LIFT_SAFETY', title: 'Tower A passenger lift jerk on 9th floor', description: 'Emergency intercom beep triggered during leveling.' } },
      ]}
      navigation={navigation}
    />
  );
}
