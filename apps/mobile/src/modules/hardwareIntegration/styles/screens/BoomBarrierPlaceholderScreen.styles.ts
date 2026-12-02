import { StyleSheet } from "react-native";
import { Colors } from "../../../../shared/constants/colors";
import { Layout } from "../../../../shared/constants/layout";
import { Spacing } from "../../../../shared/constants/spacing";
import { Typography } from "../../../../shared/constants/typography";
export const styles = StyleSheet.create({
    safe: { flex: 1, backgroundColor: Colors.background },
    header: { flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between', paddingHorizontal: Layout.screenHorizontalPadding, paddingVertical: Spacing.md },
    backButton: { padding: Spacing.xs },
    title: { ...Typography.screenTitle, fontSize: 20, color: Colors.textPrimary },
    scroll: { padding: Layout.screenHorizontalPadding },
    loading: { ...Typography.body, color: Colors.textMuted, textAlign: 'center', marginTop: Spacing.xl },
    card: { backgroundColor: Colors.surface, padding: Spacing.lg, borderRadius: 8, borderWidth: 1, borderColor: Colors.border, marginBottom: Spacing.md },
    row: { flexDirection: 'row', justifyContent: 'space-between', alignItems: 'center', marginBottom: Spacing.sm },
    name: { ...Typography.body, fontWeight: '600', color: Colors.textPrimary },
    text: { ...Typography.bodySmall, color: Colors.textSecondary, marginBottom: 2 },
    time: { ...Typography.caption, color: Colors.textMuted, marginTop: Spacing.xs, marginBottom: Spacing.md },
    overrideButton: { height: 42, backgroundColor: '#FEF3C7', borderRadius: 10, alignItems: 'center', justifyContent: 'center', borderWidth: 1, borderColor: '#F59E0B', marginTop: 8 },
    overrideButtonText: { ...Typography.button, color: '#D97706', fontSize: 13 },
    gateStage: { height: 56, borderRadius: 12, backgroundColor: '#F1F5F9', paddingHorizontal: 14, flexDirection: 'row', alignItems: 'center', justifyContent: 'flex-start', gap: 10, marginVertical: 10, overflow: 'hidden' },
    gatePost: { width: 14, height: 36, borderRadius: 4, backgroundColor: '#334155' },
    gateArm: { width: 130, height: 8, borderRadius: 4, backgroundColor: '#DC2626', transformOrigin: 'left center' },
    gateArmOpen: { backgroundColor: '#10B981' },
    viewWidth: { width: 24 }
});

