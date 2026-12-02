import React from 'react';
import { View } from 'react-native';
import { LinearGradient } from 'expo-linear-gradient';
import { headerRoleTheme } from './headerTheme';
import type { HeaderRoleThemeKey } from './headerTheme';
import { styles, createViewBackgroundColorStyle } from './styles/RoleAwareHeaderBackground.styles';

interface RoleAwareHeaderBackgroundProps {
  role: HeaderRoleThemeKey;
}

export function RoleAwareHeaderBackground({ role }: RoleAwareHeaderBackgroundProps) {
  const roleConfig = headerRoleTheme[role] || { background: ['#172554', '#4F46E5'] };
  const stops: readonly [string, string] = [
    roleConfig.background[0] ?? '#172554',
    roleConfig.background[1] ?? '#4F46E5',
  ];
  return (
    <LinearGradient
      colors={stops}
      start={{ x: 0, y: 0 }}
      end={{ x: 1, y: 1 }}
      style={styles.background}
    >
      <View
        style={[
          styles.accentCircle,
          createViewBackgroundColorStyle(roleConfig.background[1] || 'rgba(255, 255, 255, 0.15)'),
        ]}
      />
    </LinearGradient>
  );
}
