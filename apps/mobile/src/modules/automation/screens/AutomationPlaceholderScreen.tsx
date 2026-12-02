import React from 'react';
import {
  WorkflowWorkspaceScreen,
  type WorkflowFieldConfig,
  type WorkflowIconName,
  type WorkflowPreset,
} from '../../../ui/patterns/WorkflowWorkspaceScreen';
import { apiClient } from '../../../core/api/apiClient';

interface Props {
  featureName: string;
  description: string;
  workflowCode?: string;
  icon?: WorkflowIconName;
  endpointPath?: string;
  method?: 'GET' | 'POST';
  fields?: readonly WorkflowFieldConfig[];
  presets?: readonly WorkflowPreset[];
  navigation?: {
    goBack: () => void;
  };
}

export function AutomationPlaceholderScreen({
  featureName,
  description,
  workflowCode = 'AI_WORKFLOW',
  icon = 'sparkles-outline',
  endpointPath = '/ai/draft-notice',
  method = 'POST',
  fields,
  presets = [],
  navigation,
}: Props) {
  const effectiveFields: readonly WorkflowFieldConfig[] = fields ?? [
    { key: 'tone', label: 'Execution Mode', options: ['STANDARD', 'STRICT_POLICY', 'FAST_TRACK'], required: true },
    { key: 'prompt', label: 'Prompt / Rule Input', placeholder: `Enter instructions for ${featureName}...`, multiline: true, required: true },
    { key: 'targetScope', label: 'Society Scope', placeholder: 'All Towers / Active Wing' },
  ];

  return (
    <WorkflowWorkspaceScreen
      title={featureName}
      subtitle={description}
      badgeLabel="AI & AUTOMATION"
      workflowCode={workflowCode}
      icon={icon}
      accentColors={['#312E81', '#7C3AED']}
      fields={effectiveFields}
      presets={presets}
      submitLabel={`Run ${featureName}`}
      successTitle={`${featureName} Completed`}
      recordsTitle="Execution Output & Audit Log"
      onSubmit={async (values) => {
        if (method === 'GET') {
          return apiClient.get<JsonValue>(endpointPath, { query: values });
        }
        return apiClient.post<JsonValue>(endpointPath, values);
      }}
      onBack={() => navigation?.goBack()}
    />
  );
}
