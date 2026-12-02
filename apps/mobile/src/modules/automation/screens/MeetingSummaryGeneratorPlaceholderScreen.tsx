import React from 'react';
import { NavigationOnlyScreenProps } from '../../../app/navigation/navigation.types';
import { AutomationPlaceholderScreen } from './AutomationPlaceholderScreen';
import { useMessages as useGeneratedUiMessages } from '../../../messages/useMessages';

export function MeetingSummaryGeneratorPlaceholderScreen({ navigation }: NavigationOnlyScreenProps) {
  const localizedUiText = useGeneratedUiMessages().uiLiterals;
  return (
    <AutomationPlaceholderScreen
      featureName={localizedUiText.m_capability_meeting_summary || 'Meeting Summary Generator'}
      description={localizedUiText.m_placeholder_meeting_summary || 'Convert AGM or Committee meeting notes into structured resolutions, owners, and due dates.'}
      workflowCode="MOM_AI"
      icon="people-outline"
      endpointPath="/ai/draft-notice"
      method="POST"
      fields={[
        { key: 'meetingType', label: 'Meeting Type', options: ['MANAGING_COMMITTEE', 'AGM', 'SGM', 'FACILITY_REVIEW'], required: true },
        { key: 'topic', label: 'Raw Transcript / Agenda Notes', placeholder: 'Paste committee discussion points & approved budgets...', multiline: true, required: true },
      ]}
      presets={[
        { label: 'Solar & CCTV AGM Summary', values: { meetingType: 'AGM', topic: 'Approved 40kW rooftop solar AMC vendor + ANPR boom barrier upgrade for East Gate.' } },
      ]}
      navigation={navigation}
    />
  );
}
