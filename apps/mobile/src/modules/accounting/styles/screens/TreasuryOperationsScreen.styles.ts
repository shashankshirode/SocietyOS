import { StyleSheet } from "react-native";
import { Colors } from "../../../../shared/constants/colors";
import { Layout } from "../../../../shared/constants/layout";
import { Spacing } from "../../../../shared/constants/spacing";
import { Typography } from "../../../../shared/constants/typography";

export const styles = StyleSheet.create({
  safeArea: { flex: 1, backgroundColor: Colors.background },
  scroll: { padding: Layout.screenHorizontalPadding, paddingBottom: Spacing.xxl },
  tabRow: { flexDirection: "row", gap: Spacing.xs, marginBottom: Spacing.md },
  tabButton: { flex: 1, paddingVertical: Spacing.sm, borderRadius: 8, borderWidth: 1, borderColor: Colors.border, backgroundColor: Colors.surface, alignItems: "center" },
  tabButtonActive: { borderColor: Colors.primary, backgroundColor: Colors.primarySoft },
  tabText: { ...Typography.bodySmall, color: Colors.textSecondary, fontWeight: "600" },
  tabTextActive: { color: Colors.primary },
  card: { backgroundColor: Colors.surface, borderRadius: 10, padding: Spacing.md, borderWidth: 1, borderColor: Colors.border, marginBottom: Spacing.md },
  cardTitle: { ...Typography.body, fontWeight: "700", color: Colors.textPrimary, marginBottom: 4 },
  cardMeta: { ...Typography.bodySmall, color: Colors.textSecondary, marginBottom: Spacing.xs },
  input: { borderWidth: 1, borderColor: Colors.border, borderRadius: 8, paddingHorizontal: Spacing.md, paddingVertical: Spacing.sm, backgroundColor: Colors.background, color: Colors.textPrimary, marginBottom: Spacing.sm },
  rowBetween: { flexDirection: "row", justifyContent: "space-between", alignItems: "center", gap: Spacing.sm },
  actionButton: { marginTop: Spacing.xs },
});
