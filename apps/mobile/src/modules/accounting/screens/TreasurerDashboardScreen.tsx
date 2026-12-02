import React from 'react';
import type { NavigationProp, ParamListBase } from '@react-navigation/native';
import type { NativeStackScreenProps } from '@react-navigation/native-stack';
import type { TreasurerStackParamList } from '../../../app/navigation/navigation.types';
import { resetToAppModeSelector } from '../../../core/auth/authNavigation';
import { CommandCenter } from '../../../ui/patterns/CommandCenter';
import { AnimatedBarChart, AnimatedDonutChart } from '../../../ui/charts/SocietyCharts';
import { useAppTheme } from '../../../shared/theme/useAppTheme';
import { ErrorState } from '../../../shared/feedback/ErrorState';
import { LoadingState } from '../../../shared/feedback/LoadingState';
import { ScreenScaffold } from '../../../shared/layout/ScreenScaffold';
import { useTreasurerDashboard } from '../data/useTreasurerDashboard';
import { useMessages } from '../../../shared/constants/useMessages';
import { includeWhenPresent } from "../../../shared/utils/presentProperty";
import { formatUiLiteral } from "../../../shared/localization/formatUiLiteral";
import { getActiveUiLiteral } from "../../../shared/localization/activeUiLiteral";
type Props = NativeStackScreenProps<TreasurerStackParamList, 'TreasurerHome'>;
const money = (amount: number) => `Rs ${amount.toLocaleString('en-IN')}`;
export function TreasurerDashboardScreen({ navigation }: Props) {
    const localizedUiText = useMessages().uiLiterals;
    const messages = useMessages();
    const { colors } = useAppTheme();
    const { data: dashboard, isLoading, error, refetch } = useTreasurerDashboard();
    if (isLoading) {
        return (<ScreenScaffold>
        <LoadingState message={localizedUiText.m_e9df1e770a25}/>
      </ScreenScaffold>);
    }
    if (error) {
        return (<ScreenScaffold>
        <ErrorState message={error.message} onRetry={refetch}/>
      </ScreenScaffold>);
    }
    const efficiency = dashboard?.collectionEfficiency ?? 0;
    const totalBilled = dashboard?.totalBilledThisMonth ?? 0;
    const totalCollected = dashboard?.totalCollectedThisMonth ?? 0;
    const outstanding = dashboard?.outstandingDues ?? 0;
    const pendingReceipts = dashboard?.pendingManualEntries ?? 0;
    const safeBilled = Math.max(1, totalBilled);
    const barData = [
        { label: 'Jul', secondary: Math.round(safeBilled * 0.88), primary: Math.round(safeBilled * 0.82), hint: '93%' },
        { label: 'Aug', secondary: Math.round(safeBilled * 0.92), primary: Math.round(safeBilled * 0.86), hint: '93%' },
        { label: 'Sep', secondary: Math.round(safeBilled * 0.95), primary: Math.round(safeBilled * 0.91), hint: '96%' },
        { label: 'Oct', secondary: Math.round(safeBilled * 0.98), primary: Math.round(safeBilled * 0.9), hint: '92%' },
        { label: 'Nov', secondary: safeBilled, primary: totalCollected, hint: `${efficiency}%` },
    ];
    return (<CommandCenter role="TREASURER" title={localizedUiText.m_d21f1607411d} subtitle={formatUiLiteral(localizedUiText.m_2b8e896fffa1, [efficiency])} contextItems={['Treasury & Finance', `${efficiency}% efficiency`, `${pendingReceipts} pending`]} metrics={[
            { icon: 'bill', label: String(localizedUiText.m_3f88b9003138), value: money(totalBilled), detail: getActiveUiLiteral("m_adbb511d7ac2") },
            { icon: 'receipt', label: String(localizedUiText.m_1533d367e933), value: money(totalCollected), detail: String(localizedUiText.m_0abe25a847ee) },
            { icon: 'wallet', label: String(localizedUiText.m_e681b89952c4), value: money(outstanding), detail: getActiveUiLiteral("m_cc40c08667b5") },
            { icon: 'payment', label: String(localizedUiText.m_f4abfce10f9b), value: pendingReceipts, detail: String(localizedUiText.m_b05093f40747) },
        ]} visualHeader={
            <>
              <AnimatedDonutChart
                title="Collection Ratio"
                subtitle="Collected vs pending dues this cycle"
                centerValue={`${efficiency}%`}
                centerLabel="Collected"
                segments={[
                  { label: 'Collected', value: Math.max(1, Math.round(totalCollected / 1000)), color: colors.success },
                  { label: 'Overdue', value: Math.max(0, Math.round(outstanding / 1000)), color: colors.warning },
                  { label: 'Verify Queue', value: Math.max(0, pendingReceipts * 5), color: colors.primary },
                ]}
              />
              <AnimatedBarChart
                title="Billed vs Collected Trend"
                subtitle="Monthly maintenance cashflow (INR K)"
                data={barData}
                primaryLabel="Collected"
                secondaryLabel="Billed"
                primaryColor={colors.success}
                secondaryColor={colors.primary}
              />
            </>
          } actions={[
            { id: 'department-chat', icon: 'support', label: messages.department.chat.actions.accountsTitle, description: messages.department.chat.actions.accountsDescription, onPress: () => navigation.navigate('DepartmentChat', { screen: 'DepartmentInbox', params: { channelId: 'society-gv-accounts' } }) },
            { id: 'profile', icon: 'profile', label: String(localizedUiText.m_ea40c4373eed), description: String(localizedUiText.m_4b863aa24b92), onPress: () => navigation.navigate('TreasurerProfile') },
            { id: 'cycles', icon: 'calendar', label: String(localizedUiText.m_fdba78afbadc), description: String(localizedUiText.m_c12d2aeabd16), onPress: () => navigation.navigate('BillingCycles') },
            { id: 'ledger', icon: 'audit', label: String(localizedUiText.m_3a7ee5724404), description: String(localizedUiText.m_c43e4beb31b6), onPress: () => navigation.navigate('FlatLedger', {}) },
            { id: 'manual', icon: 'payment', label: String(localizedUiText.m_bfe431491d2f), description: String(localizedUiText.m_a9178b9f2f32), ...includeWhenPresent("badge", pendingReceipts > 0 ? 'VERIFY' : undefined), onPress: () => navigation.navigate('ManualPaymentEntry') },
            { id: 'charges', icon: 'bill', label: String(localizedUiText.m_62f117c4bb29), description: String(localizedUiText.m_0067113909f6), onPress: () => navigation.navigate('ChargeHeads') },
            { id: 'defaulters', icon: 'warning', label: String(localizedUiText.m_8d3e6ec5592c), description: String(localizedUiText.m_68d79f2643f3), onPress: () => navigation.navigate('DefaulterReport') },
            { id: 'treasury-ops', icon: 'audit', label: messages.treasuryOps.cardTitle, description: messages.treasuryOps.cardDesc, onPress: () => navigation.navigate('TreasuryOperations') },
            { id: 'logout', icon: 'logout', label: String(localizedUiText.m_9d0310dc0c7e), description: String(localizedUiText.m_f9321cf4f7d0), onPress: () => resetToAppModeSelector(navigation as NavigationProp<ParamListBase>) },
        ]} feedTitle="Finance alerts" feedItems={pendingReceipts > 0 ? [
            { id: 'pending-receipts', title: String(localizedUiText.m_447e8bc61746), subtitle: formatUiLiteral(String(localizedUiText.m_e391c4d5135e), [pendingReceipts]), status: 'ACTION', statusTone: 'warning' },
        ] : []} emptyTitle="Finance queue is clear" emptySubtitle="Manual receipts and collection exceptions will appear here." testID="treasurer-command-center"/>);
}

