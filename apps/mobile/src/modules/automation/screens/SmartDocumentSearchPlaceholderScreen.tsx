import React from 'react';
import { NavigationOnlyScreenProps } from '../../../app/navigation/navigation.types';
import { AutomationPlaceholderScreen } from './AutomationPlaceholderScreen';
import { useMessages as useGeneratedUiMessages } from '../../../messages/useMessages';

export function SmartDocumentSearchPlaceholderScreen({ navigation }: NavigationOnlyScreenProps) {
  const localizedUiText = useGeneratedUiMessages().uiLiterals;
  return (
    <AutomationPlaceholderScreen
      featureName={localizedUiText.m_capability_document_search || 'Smart Document Search'}
      description={localizedUiText.m_placeholder_document_search || 'Permission-safe society bye-laws, circular, AGM & audit document search.'}
      workflowCode="DOC_SEARCH"
      icon="search-outline"
      endpointPath="/search"
      method="GET"
      fields={[
        { key: 'scope', label: 'Document Collection', options: ['ALL', 'BYE_LAWS', 'AGM_MINUTES', 'AMC_CONTRACTS', 'NOTICES'], required: true },
        { key: 'q', label: 'Search Query', placeholder: 'Search circulars, parking rules, AMC expiry...', required: true },
      ]}
      presets={[
        { label: 'Parking Rules Search', values: { scope: 'BYE_LAWS', q: 'EV charger parking policy' } },
        { label: 'AGM Resolution', values: { scope: 'AGM_MINUTES', q: 'Sinking fund budget 2026' } },
      ]}
      navigation={navigation}
    />
  );
}
