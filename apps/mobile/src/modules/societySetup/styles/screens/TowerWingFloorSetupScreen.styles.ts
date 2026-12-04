import { StyleSheet } from "react-native";
import { Colors } from "../../../../shared/constants/colors";
import { Layout } from "../../../../shared/constants/layout";
import { Spacing } from "../../../../shared/constants/spacing";
import { Typography } from "../../../../shared/constants/typography";

export const styles = StyleSheet.create({
  safe: {
    flex: 1,
    backgroundColor: Colors.background,
  },
  content: {
    padding: Layout.screenHorizontalPadding,
    paddingBottom: Spacing.xxl,
    gap: Spacing.md,
  },
  card: {
    padding: Spacing.md,
    gap: Spacing.sm,
  },
  title: {
    ...Typography.sectionTitle,
    fontSize: 17,
    color: Colors.textPrimary,
  },
  desc: {
    ...Typography.caption,
    color: Colors.textSecondary,
    lineHeight: 19,
  },
  sectionTitle: {
    ...Typography.sectionTitle,
    fontSize: 15,
    color: Colors.textPrimary,
    marginTop: Spacing.xs,
  },
  nodeCard: {
    padding: Spacing.md,
    gap: Spacing.xs,
  },
  nodeHeader: {
    flexDirection: 'row',
    justifyContent: 'space-between',
    alignItems: 'center',
    gap: Spacing.sm,
  },
  nodeName: {
    ...Typography.sectionTitle,
    fontSize: 16,
    color: Colors.textPrimary,
    flex: 1,
  },
  nodeMeta: {
    ...Typography.caption,
    color: Colors.textSecondary,
  },
  nodeActions: {
    flexDirection: 'row',
    gap: Spacing.sm,
    marginTop: Spacing.xs,
  },
  actionBtnFlex: {
    flex: 1,
  },
  modalOverlay: {
    flex: 1,
    backgroundColor: 'rgba(15, 23, 42, 0.55)',
    justifyContent: 'center',
    padding: Layout.screenHorizontalPadding,
  },
  modalCard: {
    padding: Spacing.md,
    gap: Spacing.sm,
  },
  modalTitle: {
    ...Typography.sectionTitle,
    fontSize: 17,
    color: Colors.textPrimary,
  },
  centered: {
    padding: Spacing.xl,
    alignItems: 'center',
  },
});
