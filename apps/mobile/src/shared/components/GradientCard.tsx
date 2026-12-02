import React from 'react';
import { View, type StyleProp, type ViewStyle } from 'react-native';
import { LinearGradient } from 'expo-linear-gradient';
import { useAppTheme } from '../theme/useAppTheme';
import { styles } from './styles/GradientCard.styles';

export interface GradientCardProps {
  children: React.ReactNode;
  variant?: 'primary' | 'secondary' | 'dark' | 'success' | 'warning' | 'danger' | 'admin' | 'treasurer' | 'guard' | 'facility';
  style?: StyleProp<ViewStyle>;
}

export function GradientCard({ children, variant = 'primary', style }: GradientCardProps) {
  const { colors, dark } = useAppTheme();

  const gradientMap: Record<string, readonly [string, string]> = {
    primary: [colors.primary, colors.primaryPressed],
    secondary: [colors.secondary, colors.primary],
    dark: dark ? ['#0F172A', '#1E293B'] : ['#1E293B', '#334155'],
    success: ['#047857', '#10B981'],
    warning: ['#B45309', '#F59E0B'],
    danger: ['#9F1239', '#E11D48'],
    admin: ['#4338CA', '#7C3AED'],
    treasurer: ['#92400E', '#D97706'],
    guard: ['#0F766E', '#14B8A6'],
    facility: ['#1D4ED8', '#3B82F6'],
  };

  const stops = gradientMap[variant] ?? [colors.primary, colors.primaryPressed];

  return (
    <LinearGradient
      colors={stops}
      start={{ x: 0, y: 0 }}
      end={{ x: 1, y: 1 }}
      style={[styles.card, style]}
    >
      <View style={styles.content}>{children}</View>
    </LinearGradient>
  );
}

export default GradientCard;
