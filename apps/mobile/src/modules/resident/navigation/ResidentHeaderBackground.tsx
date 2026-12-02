import React from 'react';
import { StyleSheet, View } from 'react-native';
import { LinearGradient } from 'expo-linear-gradient';
import type { ResidentHeaderResolvedTheme } from './residentHeader.types';
import { styles, createViewBackgroundColorStyle } from './styles/ResidentHeaderBackground.styles';

export type ResidentHeaderBackgroundProps = {
  theme: ResidentHeaderResolvedTheme;
};

export function ResidentHeaderBackground({ theme }: ResidentHeaderBackgroundProps) {
  const [startColor, endColor] = theme.backgroundColors;
  const stops: readonly [string, string] = [
    startColor ?? '#042F2E',
    endColor ?? startColor ?? '#0F766E',
  ];
  return (
    <LinearGradient
      colors={stops}
      start={{ x: 0, y: 0 }}
      end={{ x: 1, y: 1 }}
      style={[StyleSheet.absoluteFill, styles.background]}
    >
      <View style={[styles.accentLayer, createViewBackgroundColorStyle(theme.accentColor)]} />
    </LinearGradient>
  );
}
