import React from 'react';
import { View } from 'react-native';
import { useSafeAreaInsets } from 'react-native-safe-area-context';
import { LinearGradient } from 'expo-linear-gradient';
import Svg, { Circle } from 'react-native-svg';
import { SafeText } from '../../shared/components/SafeText';
import { useAppTheme } from '../../shared/theme/useAppTheme';
import { resolveRoleIdentity } from '../foundation/roleColorTokens';
import {
  styles,
  createViewBackgroundColorPaddingTopStyle,
  createViewBackgroundColorStyle5,
  createViewBackgroundColorStyle6,
} from './styles/RoleHero.styles';

interface RoleHeroProps {
  role: string;
  title: string;
  subtitle: string;
  contextItems?: string[];
  children?: React.ReactNode;
}

export function RoleHero({ role, title, subtitle, contextItems = [], children }: RoleHeroProps) {
  const identity = resolveRoleIdentity(role);
  const insets = useSafeAreaInsets();
  const { colors } = useAppTheme();
  const gradientColors: readonly [string, string, string] = [
    identity.gradient[0] ?? '#1E1B4B',
    identity.gradient[1] ?? '#312E81',
    identity.gradient[2] ?? '#4338CA',
  ];

  return (
    <View style={styles.container}>
      <LinearGradient
        colors={gradientColors}
        start={{ x: 0, y: 0 }}
        end={{ x: 1, y: 1 }}
        style={[styles.gradientBase, createViewBackgroundColorPaddingTopStyle(gradientColors[0], insets.top + 16)]}
      >
        <View style={[styles.decorCircle, styles.decorCircle1]}>
          <Svg width={200} height={200}>
            <Circle cx={100} cy={100} r={92} stroke="rgba(255,255,255,0.18)" strokeWidth={1.5} fill="none" />
            <Circle cx={100} cy={100} r={62} stroke="rgba(255,255,255,0.12)" strokeWidth={1} fill="none" />
          </Svg>
        </View>

        <View style={styles.badgeRow}>
          <View style={styles.badge}>
            <View style={[styles.badgeDot, createViewBackgroundColorStyle5(identity.accent)]} />
            <SafeText variant="tiny" style={styles.badgeText}>
              {identity.label}
            </SafeText>
          </View>
        </View>

        <SafeText variant="h1" style={styles.title} numberOfLines={2}>
          {title}
        </SafeText>
        <SafeText variant="body" style={styles.subtitle} numberOfLines={2}>
          {subtitle}
        </SafeText>

        {contextItems.filter(Boolean).length > 0 ? (
          <View style={styles.contextRow}>
            {contextItems.filter(Boolean).map((item, i) => (
              <React.Fragment key={i}>
                {i > 0 ? <View style={styles.contextDot} /> : null}
                <SafeText variant="caption" style={styles.contextText}>
                  {item}
                </SafeText>
              </React.Fragment>
            ))}
          </View>
        ) : null}

        {children ? <View style={styles.slotArea}>{children}</View> : null}
      </LinearGradient>

      <View style={[styles.curvedEdge, createViewBackgroundColorStyle6(colors.background)]} />
    </View>
  );
}
