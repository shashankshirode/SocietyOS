import { StyleSheet } from 'react-native';
import { Radius } from '../../../../shared/theme/radius';
import { Spacing } from '../../../../shared/theme/spacing';
import { Typography } from '../../../../shared/theme/typography';

export const styles = StyleSheet.create({
  safe: {
    flex: 1,
  },
  header: {
    flexDirection: 'row',
    alignItems: 'center',
    padding: Spacing.md,
    borderBottomWidth: 1,
  },
  headerTitle: {
    ...Typography.h3,
    marginLeft: Spacing.sm,
  },
  scrollContent: {
    padding: Spacing.md,
    paddingBottom: Spacing.xxl,
    gap: Spacing.md,
  },
  heroCard: {
    borderRadius: Radius.xl,
    padding: Spacing.lg,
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
  sectionTitle: {
    ...Typography.sectionTitle,
    marginBottom: Spacing.sm,
  },
  statsGrid: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    gap: Spacing.sm,
  },
  statCard: {
    width: '48%',
    padding: Spacing.md,
    borderRadius: Radius.lg,
    borderWidth: 1,
  },
  statValue: {
    ...Typography.h1,
  },
  statLabel: {
    ...Typography.caption,
    marginTop: 4,
  },
  capabilityRow: {
    flexDirection: 'row',
    alignItems: 'center',
    padding: Spacing.md,
    borderRadius: Radius.lg,
    borderWidth: 1,
    marginBottom: Spacing.xs,
  },
  capabilityIconBadge: {
    width: 40,
    height: 40,
    borderRadius: 12,
    alignItems: 'center',
    justifyContent: 'center',
    marginRight: Spacing.sm,
  },
  capabilityCopy: {
    flex: 1,
  },
  capabilityName: {
    ...Typography.bodyStrong,
  },
  capabilityStatus: {
    ...Typography.caption,
    marginTop: 2,
  },
});

export function createTextColorStyle(color: string) {
  return { color } as const;
}

export function createSurfaceBorderStyle(backgroundColor: string, borderColor: string) {
  return { backgroundColor, borderColor } as const;
}

export function createBorderBottomStyle(borderBottomColor: string) {
  return { borderBottomColor } as const;
}

export function createBackgroundStyle(backgroundColor: string) {
  return { backgroundColor } as const;
}
