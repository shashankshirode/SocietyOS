import { StyleSheet } from 'react-native';
import { Radius } from '../../../shared/theme/radius';
import { Spacing } from '../../../shared/theme/spacing';
import { Typography } from '../../../shared/theme/typography';

export const styles = StyleSheet.create({
  card: {
    borderRadius: Radius.xl,
    borderWidth: 1,
    padding: Spacing.md,
    gap: Spacing.sm,
  },
  headerRow: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    gap: Spacing.xs,
  },
  titleBlock: {
    flex: 1,
  },
  title: {
    ...Typography.sectionTitle,
  },
  subtitle: {
    ...Typography.caption,
    marginTop: 2,
  },
  chipBadge: {
    paddingHorizontal: 10,
    paddingVertical: 4,
    borderRadius: Radius.pill,
  },
  chipBadgeText: {
    ...Typography.tiny,
  },
  barsViewport: {
    height: 156,
    flexDirection: 'row',
    alignItems: 'flex-end',
    justifyContent: 'space-between',
    paddingTop: 18,
    gap: 8,
  },
  barColumn: {
    flex: 1,
    alignItems: 'center',
    justifyContent: 'flex-end',
    height: '100%',
  },
  barPair: {
    flexDirection: 'row',
    alignItems: 'flex-end',
    gap: 4,
    height: 112,
  },
  barTrack: {
    width: 14,
    height: 108,
    borderRadius: 7,
    justifyContent: 'flex-end',
    overflow: 'hidden',
  },
  barFill: {
    width: '100%',
    borderRadius: 7,
  },
  barLabel: {
    ...Typography.tiny,
    marginTop: 6,
    textAlign: 'center',
  },
  barValueHint: {
    ...Typography.tiny,
    marginBottom: 4,
  },
  legendRow: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    gap: Spacing.md,
    paddingTop: Spacing.xs,
  },
  legendItem: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 6,
  },
  legendDot: {
    width: 10,
    height: 10,
    borderRadius: 5,
  },
  legendText: {
    ...Typography.caption,
  },
  donutBody: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: Spacing.md,
  },
  donutRingWrap: {
    alignItems: 'center',
    justifyContent: 'center',
    position: 'relative',
  },
  donutCenter: {
    position: 'absolute',
    alignItems: 'center',
    justifyContent: 'center',
  },
  donutCenterValue: {
    ...Typography.h2,
  },
  donutCenterLabel: {
    ...Typography.tiny,
  },
  donutLegend: {
    flex: 1,
    gap: 8,
  },
  donutLegendRow: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    gap: 6,
  },
  donutLegendLeft: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 6,
    flex: 1,
  },
  donutLegendValue: {
    ...Typography.bodyStrong,
  },
  sparklineWrap: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    gap: Spacing.md,
  },
  sparkMetric: {
    flex: 1,
  },
  sparkValue: {
    ...Typography.h2,
  },
  sparkLabel: {
    ...Typography.caption,
    marginTop: 2,
  },
});

export function createSurfaceBorderStyle(backgroundColor: string, borderColor: string) {
  return { backgroundColor, borderColor } as const;
}

export function createTextColorStyle(color: string) {
  return { color } as const;
}

export function createBgStyle(backgroundColor: string) {
  return { backgroundColor } as const;
}

export function createBarHeightStyle(height: number, backgroundColor: string) {
  return { height, backgroundColor } as const;
}

export function createCircleSizeStyle(size: number) {
  return { width: size, height: size } as const;
}
