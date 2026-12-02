import { StyleSheet } from 'react-native';
import { Radius } from '../../../shared/theme/radius';
import { Spacing } from '../../../shared/theme/spacing';
import { Typography } from '../../../shared/theme/typography';

export const styles = StyleSheet.create({
  safeArea: {
    flex: 1,
  },
  scrollContent: {
    padding: Spacing.md,
    paddingBottom: Spacing.xxl,
    gap: Spacing.md,
  },
  heroCard: {
    borderRadius: Radius.xl,
    padding: Spacing.lg,
    overflow: 'hidden',
  },
  heroTopRow: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    marginBottom: Spacing.sm,
  },
  heroIconBadge: {
    width: 44,
    height: 44,
    borderRadius: 14,
    backgroundColor: 'rgba(255, 255, 255, 0.2)',
    alignItems: 'center',
    justifyContent: 'center',
  },
  heroBadgePill: {
    paddingHorizontal: 10,
    paddingVertical: 5,
    borderRadius: Radius.pill,
    backgroundColor: 'rgba(255, 255, 255, 0.18)',
  },
  heroBadgeText: {
    ...Typography.tiny,
    color: '#FFFFFF',
  },
  heroTitle: {
    ...Typography.h2,
    color: '#FFFFFF',
    marginBottom: 4,
  },
  heroSubtitle: {
    ...Typography.body,
    color: 'rgba(255, 255, 255, 0.88)',
  },
  heroStatsRow: {
    flexDirection: 'row',
    gap: Spacing.sm,
    marginTop: Spacing.md,
  },
  heroStatTile: {
    flex: 1,
    padding: Spacing.sm,
    borderRadius: Radius.md,
    backgroundColor: 'rgba(255, 255, 255, 0.14)',
  },
  heroStatValue: {
    ...Typography.title,
    color: '#FFFFFF',
  },
  heroStatLabel: {
    ...Typography.caption,
    color: 'rgba(255, 255, 255, 0.82)',
  },
  sectionHeaderRow: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    marginBottom: Spacing.sm,
  },
  sectionTitle: {
    ...Typography.sectionTitle,
  },
  presetRow: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    gap: Spacing.xs,
    marginBottom: Spacing.md,
  },
  presetChip: {
    paddingHorizontal: 12,
    paddingVertical: 7,
    borderRadius: Radius.pill,
    borderWidth: 1,
  },
  presetChipText: {
    ...Typography.caption,
  },
  fieldBlock: {
    marginBottom: Spacing.sm,
  },
  fieldLabel: {
    ...Typography.caption,
    marginBottom: 6,
  },
  optionRow: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    gap: Spacing.xs,
  },
  optionChip: {
    paddingHorizontal: 12,
    paddingVertical: 8,
    borderRadius: Radius.md,
    borderWidth: 1,
  },
  optionChipText: {
    ...Typography.caption,
  },
  buttonStack: {
    gap: Spacing.sm,
    marginTop: Spacing.xs,
  },
  successBanner: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: Spacing.sm,
    padding: Spacing.md,
    borderRadius: Radius.md,
    borderWidth: 1,
    marginTop: Spacing.xs,
  },
  successCopyWrap: {
    flex: 1,
  },
  successTitle: {
    ...Typography.bodyStrong,
  },
  successSubtitle: {
    ...Typography.caption,
    marginTop: 2,
  },
  recordItem: {
    paddingVertical: Spacing.sm,
    borderBottomWidth: 1,
    gap: 4,
  },
  recordTopRow: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    gap: Spacing.xs,
  },
  recordTitle: {
    ...Typography.bodyStrong,
    flex: 1,
  },
  recordSubtitle: {
    ...Typography.caption,
  },
  emptyStateText: {
    ...Typography.body,
    textAlign: 'center',
    paddingVertical: Spacing.md,
  },
});

export function createTextColorStyle(colorValue: string) {
  return { color: colorValue } as const;
}

export function createSurfaceBorderStyle(backgroundColor: string, borderColor: string) {
  return { backgroundColor, borderColor } as const;
}

export function createDividerBorderStyle(borderBottomColor: string) {
  return { borderBottomColor } as const;
}
