import { StyleSheet } from 'react-native';

export const styles = StyleSheet.create({
  container: {
    alignItems: 'center',
    justifyContent: 'center',
    marginVertical: 12,
  },
  ringBox: {
    alignItems: 'center',
    justifyContent: 'center',
    position: 'relative',
  },
  centerTextWrap: {
    position: 'absolute',
    alignItems: 'center',
    justifyContent: 'center',
  },
  valText: {
    fontWeight: '800',
  },
  label: {
    marginTop: 8,
    fontWeight: '600',
  },
});

export function createCircleBoxStyle(size: number) {
  return { width: size, height: size } as const;
}

export function createSafeTextColorStyle(colorValue: string) {
  return { color: colorValue } as const;
}
