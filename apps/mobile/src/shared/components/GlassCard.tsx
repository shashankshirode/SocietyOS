import React from 'react';
import { View, type StyleProp, type ViewStyle } from 'react-native';
import { BlurView } from 'expo-blur';
import { useAppTheme } from '../theme/useAppTheme';
import { styles, createViewBackgroundColorBorderColorStyle } from './styles/GlassCard.styles';

export interface GlassCardProps {
  children: React.ReactNode;
  style?: StyleProp<ViewStyle>;
}

export function GlassCard({ children, style }: GlassCardProps) {
  const { dark } = useAppTheme();
  return (
    <BlurView
      intensity={dark ? 28 : 42}
      tint={dark ? 'dark' : 'light'}
      style={[
        styles.card,
        createViewBackgroundColorBorderColorStyle(
          dark ? 'rgba(30, 41, 59, 0.7)' : 'rgba(255, 255, 255, 0.7)',
          dark ? 'rgba(255, 255, 255, 0.1)' : 'rgba(255, 255, 255, 0.5)',
        ),
        style,
      ]}
    >
      <View>{children}</View>
    </BlurView>
  );
}

export default GlassCard;
