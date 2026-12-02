import { StyleSheet } from "react-native";
import { Colors } from "../../../../shared/constants/colors";
import { Layout } from "../../../../shared/constants/layout";
import { Spacing } from "../../../../shared/constants/spacing";
import { Typography } from "../../../../shared/constants/typography";

export const styles = StyleSheet.create({
    safeArea: {
        flex: 1,
        backgroundColor: Colors.background,
    },
    scrollContent: {
        paddingHorizontal: Layout.screenHorizontalPadding,
        paddingVertical: Spacing.md,
        paddingBottom: Spacing.xxl,
    },
    summaryCard: {
        padding: Spacing.lg,
        marginBottom: Spacing.lg,
    },
    summaryTopRow: {
        flexDirection: 'row',
        justifyContent: 'space-between',
        alignItems: 'center',
        marginBottom: Spacing.xs,
    },
    societyTitle: {
        ...Typography.sectionTitle,
        fontSize: 18,
        color: Colors.textPrimary,
        flex: 1,
        paddingRight: Spacing.sm,
    },
    planBadge: {
        paddingHorizontal: 10,
        paddingVertical: 4,
        borderRadius: 999,
        backgroundColor: Colors.primaryLight,
    },
    planBadgeText: {
        fontSize: 12,
        fontWeight: '700',
        color: Colors.primary,
    },
    summarySubtitle: {
        ...Typography.bodySmall,
        color: Colors.textSecondary,
        marginTop: Spacing.xs,
    },
    statsRow: {
        flexDirection: 'row',
        gap: Spacing.sm,
        marginTop: Spacing.md,
        marginBottom: Spacing.md,
    },
    statPillIncluded: {
        flex: 1,
        padding: Spacing.sm,
        borderRadius: 10,
        backgroundColor: '#E9FBF2',
    },
    statPillMissing: {
        flex: 1,
        padding: Spacing.sm,
        borderRadius: 10,
        backgroundColor: '#FFF3EB',
    },
    statCount: {
        fontSize: 18,
        fontWeight: '700',
        color: Colors.textPrimary,
    },
    statLabel: {
        ...Typography.bodySmall,
        color: Colors.textSecondary,
        marginTop: 2,
    },
    sectionHeader: {
        ...Typography.sectionTitle,
        color: Colors.textSecondary,
        marginBottom: Spacing.sm,
        marginTop: Spacing.md,
    },
    card: {
        padding: Spacing.md,
        marginBottom: Spacing.sm,
    },
    cardMissing: {
        padding: Spacing.md,
        marginBottom: Spacing.sm,
        opacity: 0.9,
    },
    row: {
        flexDirection: 'row',
        alignItems: 'flex-start',
        justifyContent: 'space-between',
    },
    textContainer: {
        flex: 1,
        paddingRight: Spacing.md,
    },
    flagLabel: {
        ...Typography.sectionTitle,
        fontSize: 15,
        color: Colors.textPrimary,
    },
    flagDesc: {
        ...Typography.bodySmall,
        color: Colors.textSecondary,
        marginTop: Spacing.xs,
    },
    tierHint: {
        ...Typography.bodySmall,
        color: Colors.primary,
        marginTop: 4,
        fontWeight: '600',
    },
    includedBadge: {
        paddingHorizontal: 8,
        paddingVertical: 4,
        borderRadius: 999,
        backgroundColor: '#DCFCE7',
    },
    includedBadgeText: {
        fontSize: 11,
        fontWeight: '700',
        color: '#166534',
    },
    missingBadge: {
        paddingHorizontal: 8,
        paddingVertical: 4,
        borderRadius: 999,
        backgroundColor: '#FEE2E2',
    },
    missingBadgeText: {
        fontSize: 11,
        fontWeight: '700',
        color: '#991B1B',
    },
    governanceNote: {
        ...Typography.bodySmall,
        color: Colors.textSecondary,
        marginTop: Spacing.md,
        textAlign: 'center',
    },
    saveBtn: {
        marginTop: Spacing.md,
    },
});
