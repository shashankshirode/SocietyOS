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
    controls: {
        paddingHorizontal: Layout.screenHorizontalPadding,
        paddingTop: Spacing.sm,
        gap: Spacing.md,
        marginBottom: Spacing.sm,
    },
    actionToolbar: {
        flexDirection: 'row',
        gap: Spacing.sm,
    },
    list: {
        paddingHorizontal: Layout.screenHorizontalPadding,
        paddingBottom: Spacing.xxl,
        gap: Spacing.md,
    },
    card: {
        padding: Spacing.md,
    },
    headerRow: {
        flexDirection: 'row',
        justifyContent: 'space-between',
        alignItems: 'center',
        marginBottom: Spacing.xs,
    },
    name: {
        ...Typography.sectionTitle,
        fontSize: 16,
        color: Colors.textPrimary,
    },
    unitLabel: {
        ...Typography.caption,
        color: Colors.textSecondary,
        marginBottom: Spacing.md,
    },
    detailsBox: {
        backgroundColor: Colors.background,
        borderRadius: Layout.borderRadius.sm,
        padding: Spacing.sm,
        gap: Spacing.xs,
    },
    detailRow: {
        flexDirection: 'row',
        justifyContent: 'space-between',
        alignItems: 'center',
    },
    detailLbl: {
        ...Typography.caption,
        color: Colors.textSecondary,
    },
    detailVal: {
        ...Typography.bodySmall,
        color: Colors.textPrimary,
    },
    smallBadge: {
        alignSelf: 'flex-end',
    },
    cardFooterBtn: {
        marginTop: Spacing.md,
    },
    verificationSection: {
        marginTop: Spacing.sm,
        marginBottom: Spacing.sm,
        gap: Spacing.xs,
    },
    sectionTitle: {
        ...Typography.sectionTitle,
        fontSize: 14,
        color: Colors.textSecondary,
        marginBottom: Spacing.xs,
    },
    centered: {
        flex: 1,
        justifyContent: 'center',
        alignItems: 'center',
    },
    modalOverlay: {
        flex: 1,
        backgroundColor: 'rgba(15, 23, 42, 0.55)',
        justifyContent: 'center',
        padding: Layout.screenHorizontalPadding,
    },
    modalCard: {
        backgroundColor: Colors.surface,
        borderRadius: Layout.borderRadius.lg,
        padding: Spacing.lg,
        maxHeight: '88%',
    },
    modalTitle: {
        ...Typography.sectionTitle,
        fontSize: 18,
        color: Colors.textPrimary,
        marginBottom: Spacing.xs,
    },
    modalSubtitle: {
        ...Typography.bodySmall,
        color: Colors.textSecondary,
        marginBottom: Spacing.md,
    },
    modalActions: {
        flexDirection: 'row',
        gap: Spacing.sm,
        marginTop: Spacing.md,
    },
});
