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
        paddingTop: Spacing.sm,
        paddingBottom: Spacing.xxl,
        gap: Spacing.md,
    },
    card: {
        padding: Spacing.md,
        gap: Spacing.sm,
    },
    sectionHeaderRow: {
        flexDirection: "row",
        justifyContent: "space-between",
        alignItems: "center",
    },
    sectionTitle: {
        ...Typography.sectionTitle,
        fontSize: 16,
        color: Colors.textPrimary,
    },
    sectionSubtitle: {
        ...Typography.caption,
        color: Colors.textSecondary,
        lineHeight: 18,
    },
    fieldLabel: {
        ...Typography.caption,
        fontWeight: "600",
        color: Colors.textPrimary,
        marginTop: Spacing.xs,
    },
    attachRow: {
        flexDirection: "row",
        gap: Spacing.sm,
        marginTop: Spacing.xs,
    },
    attachBtnWrap: {
        flex: 1,
    },
    evidenceList: {
        gap: Spacing.xs,
        marginTop: Spacing.xs,
    },
    evidenceItem: {
        flexDirection: "row",
        alignItems: "center",
        justifyContent: "space-between",
        backgroundColor: Colors.surfaceSoft,
        borderRadius: Layout.borderRadius.sm,
        padding: Spacing.xs,
        gap: Spacing.sm,
    },
    evidenceThumb: {
        width: 44,
        height: 44,
        borderRadius: Layout.borderRadius.sm,
        backgroundColor: Colors.background,
    },
    evidenceMeta: {
        flex: 1,
        gap: 2,
    },
    evidenceName: {
        ...Typography.bodySmall,
        fontWeight: "600",
        color: Colors.textPrimary,
    },
    evidenceSub: {
        ...Typography.caption,
        color: Colors.textSecondary,
    },
    removeBtn: {
        paddingHorizontal: Spacing.sm,
        paddingVertical: Spacing.xs,
    },
    removeBtnText: {
        ...Typography.caption,
        fontWeight: "700",
        color: Colors.danger,
    },
    submitWrap: {
        marginTop: Spacing.sm,
    },
    centered: {
        paddingVertical: Spacing.lg,
        alignItems: "center",
        justifyContent: "center",
    },
    ticketCard: {
        padding: Spacing.md,
        gap: Spacing.xs,
    },
    ticketHeaderRow: {
        flexDirection: "row",
        justifyContent: "space-between",
        alignItems: "flex-start",
        gap: Spacing.sm,
    },
    ticketKeyRow: {
        flexDirection: "row",
        flexWrap: "wrap",
        alignItems: "center",
        gap: Spacing.xs,
    },
    ticketNumberText: {
        ...Typography.caption,
        fontWeight: "700",
        color: Colors.primary,
    },
    ticketSubject: {
        ...Typography.sectionTitle,
        fontSize: 15,
        color: Colors.textPrimary,
    },
    ticketDesc: {
        ...Typography.bodySmall,
        color: Colors.textSecondary,
        lineHeight: 19,
    },
    ticketMetaRow: {
        flexDirection: "row",
        justifyContent: "space-between",
        alignItems: "center",
        marginTop: Spacing.xs,
    },
    ticketMetaText: {
        ...Typography.caption,
        color: Colors.textSecondary,
    },
    modalOverlay: {
        flex: 1,
        backgroundColor: "rgba(15, 23, 42, 0.58)",
        justifyContent: "center",
        padding: Layout.screenHorizontalPadding,
    },
    modalCard: {
        backgroundColor: Colors.surface,
        borderRadius: Layout.borderRadius.md,
        padding: Spacing.md,
        maxHeight: "88%",
        gap: Spacing.sm,
    },
    modalScroll: {
        gap: Spacing.sm,
    },
    detailBox: {
        backgroundColor: Colors.background,
        borderRadius: Layout.borderRadius.sm,
        padding: Spacing.sm,
        gap: Spacing.xs,
    },
    detailLabel: {
        ...Typography.caption,
        fontWeight: "700",
        color: Colors.textSecondary,
    },
    detailBody: {
        ...Typography.bodySmall,
        color: Colors.textPrimary,
        lineHeight: 19,
    },
    evidencePreviewImg: {
        width: "100%",
        height: 140,
        borderRadius: Layout.borderRadius.sm,
        backgroundColor: Colors.background,
        marginTop: Spacing.xs,
    },
    commentBubble: {
        backgroundColor: Colors.surfaceSoft,
        borderRadius: Layout.borderRadius.sm,
        padding: Spacing.sm,
        gap: 2,
    },
    commentAuthor: {
        ...Typography.caption,
        fontWeight: "700",
        color: Colors.primary,
    },
    commentMessage: {
        ...Typography.bodySmall,
        color: Colors.textPrimary,
    },
    commentTime: {
        ...Typography.caption,
        color: Colors.textSecondary,
        fontSize: 11,
    },
    modalActions: {
        flexDirection: "row",
        justifyContent: "flex-end",
        gap: Spacing.sm,
        marginTop: Spacing.xs,
    },
});
