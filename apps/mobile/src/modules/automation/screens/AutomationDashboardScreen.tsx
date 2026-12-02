import React from 'react';
import { Pressable, ScrollView, Text, View } from 'react-native';
import { SafeAreaView } from 'react-native-safe-area-context';
import Animated, { FadeInDown, FadeInUp } from 'react-native-reanimated';
import { LinearGradient } from 'expo-linear-gradient';
import Ionicons from '@expo/vector-icons/Ionicons';
import { ScreenContainer } from '../../../shared/layouts/ScreenContainer';
import { useAppTheme } from '../../../shared/theme/useAppTheme';
import { HapticFeedback } from '../../../shared/utils/haptics';
import { useMessages as useGeneratedUiMessages } from '../../../messages/useMessages';
import {
  createBackgroundStyle,
  createBorderBottomStyle,
  createSurfaceBorderStyle,
  createTextColorStyle,
  styles,
} from '../styles/screens/AutomationDashboardScreen.styles';

type IconName = keyof typeof Ionicons.glyphMap;

interface AutomationCapabilityItem {
  readonly name: string;
  readonly icon: IconName;
  readonly route: string;
  readonly status: string;
}

export function AutomationDashboardScreen({
  navigation,
}: {
  navigation: {
    navigate: (route: string, params?: JsonObject) => void;
    goBack: () => void;
  };
}) {
  const localizedUiText = useGeneratedUiMessages().uiLiterals;
  const { colors, dark } = useAppTheme();

  const stats = [
    { label: localizedUiText.m_automation_active_rules || 'Active Rules', value: '12', color: colors.primary },
    { label: localizedUiText.m_automation_executions_today || 'Executions Today', value: '47', color: colors.success },
    { label: localizedUiText.m_automation_pending_approvals || 'Pending Approvals', value: '3', color: colors.warning },
    { label: localizedUiText.m_automation_ai_requests || 'AI Requests', value: '89', color: colors.info },
  ];

  const capabilities: readonly AutomationCapabilityItem[] = [
    { name: localizedUiText.m_capability_complaint_routing || 'Smart Complaint Routing', icon: 'git-branch-outline', route: 'ComplaintRouting', status: 'ACTIVE' },
    { name: localizedUiText.m_capability_notice_drafting || 'Automated Notice Drafting', icon: 'document-text-outline', route: 'NoticeDrafting', status: 'ACTIVE' },
    { name: localizedUiText.m_capability_document_search || 'Smart Document Search', icon: 'search-outline', route: 'DocumentSearch', status: 'ACTIVE' },
    { name: localizedUiText.m_capability_bill_explanation || 'Bill Explanation Assistant', icon: 'receipt-outline', route: 'BillExplanation', status: 'ACTIVE' },
    { name: localizedUiText.m_capability_meeting_summary || 'Meeting Summary Generator', icon: 'people-outline', route: 'MeetingSummary', status: 'ACTIVE' },
    { name: localizedUiText.m_capability_maintenance_risk || 'Maintenance Risk Alerts', icon: 'pulse-outline', route: 'MaintenanceRisk', status: 'ACTIVE' },
    { name: 'Automation Rule Builder', icon: 'construct-outline', route: 'RuleBuilder', status: 'READY' },
    { name: 'Workflow Approval Queue', icon: 'checkmark-done-outline', route: 'ApprovalQueue', status: '3 PENDING' },
    { name: 'Execution Audit Trail', icon: 'list-outline', route: 'ExecutionHistory', status: 'LIVE' },
    { name: 'Dead-Letter & Dry Run Lab', icon: 'flask-outline', route: 'DryRun', status: 'SANDBOX' },
  ];

  return (
    <ScreenContainer>
      <SafeAreaView style={styles.safe} edges={['top', 'left', 'right']}>
        <View style={[styles.header, createBorderBottomStyle(colors.border)]}>
          <Pressable
            onPress={() => {
              HapticFeedback.light();
              navigation.goBack();
            }}
          >
            <Ionicons name="arrow-back" size={24} color={colors.textPrimary} />
          </Pressable>
          <Text style={[styles.headerTitle, createTextColorStyle(colors.textPrimary)]}>
            {localizedUiText.m_automation_dashboard_title || 'AI & Automation Command'}
          </Text>
        </View>

        <ScrollView contentContainerStyle={styles.scrollContent} showsVerticalScrollIndicator={false}>
          <Animated.View entering={FadeInDown.duration(320).springify()}>
            <LinearGradient
              colors={dark ? ['#1E1B4B', '#4C1D95'] : ['#4338CA', '#7C3AED']}
              start={{ x: 0, y: 0 }}
              end={{ x: 1, y: 1 }}
              style={styles.heroCard}
            >
              <Text style={styles.heroTitle}>SocietyOS AI Copilot</Text>
              <Text style={styles.heroSubtitle}>
                Automated grievance triage, circular drafting, predictive asset risk & rule orchestration.
              </Text>
            </LinearGradient>
          </Animated.View>

          <Animated.View entering={FadeInUp.delay(60).duration(320)}>
            <Text style={[styles.sectionTitle, createTextColorStyle(colors.textPrimary)]}>
              {localizedUiText.m_automation_overview || 'Overview'}
            </Text>
            <View style={styles.statsGrid}>
              {stats.map((item) => (
                <View
                  key={item.label}
                  style={[styles.statCard, createSurfaceBorderStyle(colors.surface, colors.border)]}
                >
                  <Text style={[styles.statValue, createTextColorStyle(item.color)]}>{item.value}</Text>
                  <Text style={[styles.statLabel, createTextColorStyle(colors.textSecondary)]}>{item.label}</Text>
                </View>
              ))}
            </View>
          </Animated.View>

          <Animated.View entering={FadeInUp.delay(120).duration(320)}>
            <Text style={[styles.sectionTitle, createTextColorStyle(colors.textPrimary)]}>
              {localizedUiText.m_automation_capabilities || 'AI Assistants & Rule Workflows'}
            </Text>
            {capabilities.map((item) => (
              <Pressable
                key={item.route}
                onPress={() => {
                  HapticFeedback.light();
                  navigation.navigate(item.route);
                }}
                style={[styles.capabilityRow, createSurfaceBorderStyle(colors.surface, colors.border)]}
              >
                <View style={[styles.capabilityIconBadge, createBackgroundStyle(colors.primarySoft)]}>
                  <Ionicons name={item.icon} size={20} color={colors.primary} />
                </View>
                <View style={styles.capabilityCopy}>
                  <Text style={[styles.capabilityName, createTextColorStyle(colors.textPrimary)]}>{item.name}</Text>
                  <Text style={[styles.capabilityStatus, createTextColorStyle(colors.success)]}>{item.status}</Text>
                </View>
                <Ionicons name="chevron-forward" size={20} color={colors.textMuted} />
              </Pressable>
            ))}
          </Animated.View>
        </ScrollView>
      </SafeAreaView>
    </ScreenContainer>
  );
}
