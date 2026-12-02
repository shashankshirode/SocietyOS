import { StyleSheet } from 'react-native';

export const styles = StyleSheet.create({
  wrapper: {
    alignItems: 'center',
    justifyContent: 'center',
    position: 'relative',
  },
  centerContent: {
    position: 'absolute',
    alignItems: 'center',
    justifyContent: 'center',
    paddingHorizontal: 6,
  },
  value: {
    fontSize: 15,
    fontWeight: '800',
  },
  label: {
    fontSize: 9,
    fontWeight: '700',
    maxWidth: 54,
    textAlign: 'center',
  },
});

export function createContainerSizeStyle(size: number) {
  return { width: size, height: size } as const;
}

export function createTextColorStyle(colorValue: string) {
  return { color: colorValue } as const;
}
