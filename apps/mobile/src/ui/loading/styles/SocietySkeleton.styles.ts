import { StyleSheet, type DimensionValue } from 'react-native';

export const styles = StyleSheet.create({
  root: {
    overflow: 'hidden',
    position: 'relative',
  },
  sweepTrack: {
    position: 'absolute',
    top: 0,
    bottom: 0,
    width: 140,
  },
  sweepGradient: {
    flex: 1,
  },
});

export function createSkeletonBoxStyle(
  width: DimensionValue,
  height: DimensionValue,
  borderRadius: number,
  backgroundColor: string,
) {
  return {
    width,
    height,
    borderRadius,
    backgroundColor,
  } as const;
}
