import React from 'react';
import { createNativeStackNavigator } from '@react-navigation/native-stack';
import type { AutomationStackParamList, NavigationOnlyScreenProps } from './navigation.types';
import { AutomationDashboardScreen } from '../../modules/automation/screens/AutomationDashboardScreen';
import { AutomationAuditLogScreen } from '../../modules/automation/screens/AutomationAuditLogScreen';
import { AutomatedNoticeDraftingPlaceholderScreen } from '../../modules/automation/screens/AutomatedNoticeDraftingPlaceholderScreen';
import { BillExplanationAssistantPlaceholderScreen } from '../../modules/automation/screens/BillExplanationAssistantPlaceholderScreen';
import { MaintenanceRiskAlertsPlaceholderScreen } from '../../modules/automation/screens/MaintenanceRiskAlertsPlaceholderScreen';
import { MeetingSummaryGeneratorPlaceholderScreen } from '../../modules/automation/screens/MeetingSummaryGeneratorPlaceholderScreen';
import { SmartComplaintRoutingPlaceholderScreen } from '../../modules/automation/screens/SmartComplaintRoutingPlaceholderScreen';
import { SmartDocumentSearchPlaceholderScreen } from '../../modules/automation/screens/SmartDocumentSearchPlaceholderScreen';
import { AutomationPlaceholderScreen } from '../../modules/automation/screens/AutomationPlaceholderScreen';

function RuleBuilderScreen({ navigation }: NavigationOnlyScreenProps) {
  return (
    <AutomationPlaceholderScreen
      featureName="Automation Rule Builder"
      description="Create trigger-condition-action rules across billing, gate, complaints & AMC reminders."
      workflowCode="RULE_BUILDER"
      icon="construct-outline"
      endpointPath="/ai/draft-notice"
      fields={[
        { key: 'triggerEvent', label: 'Trigger Event', options: ['OVERDUE_BILL_15D', 'COMPLAINT_SLA_BREACH', 'AMC_EXPIRING_30D', 'VISITOR_OVERSTAY'], required: true },
        { key: 'actionType', label: 'Automated Action', options: ['SEND_PUSH_AND_WHATSAPP', 'ESCALATE_TO_ADMIN', 'GENERATE_WORK_ORDER'], required: true },
        { key: 'ruleName', label: 'Rule Title', placeholder: 'e.g., Auto-escalate overdue water complaints', required: true },
      ]}
      presets={[
        { label: 'Overdue Bill Nudge', values: { triggerEvent: 'OVERDUE_BILL_15D', actionType: 'SEND_PUSH_AND_WHATSAPP', ruleName: '15-Day Payment Reminder & Interest Check' } },
      ]}
      navigation={navigation}
    />
  );
}

function RuleDetailScreen({ navigation }: NavigationOnlyScreenProps) {
  return (
    <AutomationPlaceholderScreen
      featureName="Rule Configuration Inspector"
      description="Inspect active rule trigger predicates, rate limits, and execution cadence."
      workflowCode="RULE_DETAIL"
      icon="options-outline"
      endpointPath="/reports/health-score"
      method="GET"
      navigation={navigation}
    />
  );
}

function ExecutionDetailScreen({ navigation }: NavigationOnlyScreenProps) {
  return (
    <AutomationPlaceholderScreen
      featureName="Execution Trace Detail"
      description="View step-by-step payload snapshots and webhook delivery statuses for an automation run."
      workflowCode="EXEC_TRACE"
      icon="pulse-outline"
      endpointPath="/reports/health-score"
      method="GET"
      navigation={navigation}
    />
  );
}

function ApprovalQueueScreen({ navigation }: NavigationOnlyScreenProps) {
  return (
    <AutomationPlaceholderScreen
      featureName="AI Action Approval Queue"
      description="Human-in-the-loop review before automated notices, penalties, or escalations are broadcast."
      workflowCode="APPROVAL_QUEUE"
      icon="checkmark-done-outline"
      endpointPath="/admin/approvals"
      method="GET"
      navigation={navigation}
    />
  );
}

function DeadLetterScreen({ navigation }: NavigationOnlyScreenProps) {
  return (
    <AutomationPlaceholderScreen
      featureName="Dead-Letter & Retry Queue"
      description="Replay failed webhook dispatches, SMS gateways, or hardware sync events."
      workflowCode="DLQ_RETRY"
      icon="refresh-circle-outline"
      endpointPath="/reports/health-score"
      method="GET"
      navigation={navigation}
    />
  );
}

function DryRunScreen({ navigation }: NavigationOnlyScreenProps) {
  return (
    <AutomationPlaceholderScreen
      featureName="Automation Dry-Run Sandbox"
      description="Simulate any rule safely without sending live resident notifications or modifying ledgers."
      workflowCode="DRY_RUN"
      icon="flask-outline"
      endpointPath="/ai/triage-complaint"
      method="POST"
      fields={[
        { key: 'category', label: 'Simulated Event', options: ['PLUMBING', 'BILLING', 'GATE_SECURITY'], required: true },
        { key: 'title', label: 'Sample Payload Title', placeholder: 'e.g., Simulated SLA breach test', required: true },
        { key: 'description', label: 'Dry-Run Input Notes', placeholder: 'Provide sample payload details...', multiline: true, required: true },
      ]}
      navigation={navigation}
    />
  );
}

const Stack = createNativeStackNavigator<AutomationStackParamList>();
const options = { headerShown: false, animation: 'slide_from_right' as const, animationDuration: 220 };

export function AutomationStack() {
  return (
    <Stack.Navigator screenOptions={options}>
      <Stack.Screen name="AutomationDashboard" component={AutomationDashboardScreen} />
      <Stack.Screen name="RuleBuilder" component={RuleBuilderScreen} />
      <Stack.Screen name="RuleDetail" component={RuleDetailScreen} />
      <Stack.Screen name="ExecutionHistory" component={AutomationAuditLogScreen} />
      <Stack.Screen name="ExecutionDetail" component={ExecutionDetailScreen} />
      <Stack.Screen name="ApprovalQueue" component={ApprovalQueueScreen} />
      <Stack.Screen name="DeadLetter" component={DeadLetterScreen} />
      <Stack.Screen name="DryRun" component={DryRunScreen} />
      <Stack.Screen name="ComplaintRouting" component={SmartComplaintRoutingPlaceholderScreen} />
      <Stack.Screen name="NoticeDrafting" component={AutomatedNoticeDraftingPlaceholderScreen} />
      <Stack.Screen name="DocumentSearch" component={SmartDocumentSearchPlaceholderScreen} />
      <Stack.Screen name="BillExplanation" component={BillExplanationAssistantPlaceholderScreen} />
      <Stack.Screen name="MeetingSummary" component={MeetingSummaryGeneratorPlaceholderScreen} />
      <Stack.Screen name="MaintenanceRisk" component={MaintenanceRiskAlertsPlaceholderScreen} />
    </Stack.Navigator>
  );
}
