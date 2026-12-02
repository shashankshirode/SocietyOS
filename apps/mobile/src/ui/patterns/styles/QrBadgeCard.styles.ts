import { StyleSheet } from 'react-native';
import { Radius } from '../../../shared/theme/radius';
import { Spacing } from '../../../shared/theme/spacing';
import { Typography } from '../../../shared/theme/typography';

export const styles = StyleSheet.create({
  card: {
    alignItems: 'center',
    gap: Spacing.sm,
  },
  qrFrame: {
    padding: Spacing.md,
    borderRadius: Radius.lg,
    backgroundColor: '#FFFFFF',
    borderWidth: 1,
  },
  title: {
    ...Typography.bodyStrong,
    textAlign: 'center',
  },
  subtitle: {
    ...Typography.caption,
    textAlign: 'center',
  },
  codePill: {
    paddingHorizontal: 14,
    paddingVertical: 6,
    borderRadius: Radius.pill,
  },
  codeText: {
    ...Typography.tiny,
    letterSpacing: 1.5,
  },
});

export function createBorderColorStyle(borderColor: string) {
  return { borderColor } as const;
}

export function createPillStyle(backgroundColor: string) {
  return { backgroundColor } as const;
}

export function createTextColorStyle(color: string) {
  return { color } as const;
}
