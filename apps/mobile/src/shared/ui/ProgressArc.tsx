import React, { useEffect } from 'react';
import { View } from 'react-native';
import Animated, { useAnimatedProps, useSharedValue, withTiming, Easing } from 'react-native-reanimated';
import Svg, { Circle } from 'react-native-svg';
import { SafeText } from '../typography/SafeText';
import { useAppTheme } from '../theme/useAppTheme';
import {
  createCircleBoxStyle,
  createSafeTextColorStyle,
  styles,
} from './styles/ProgressArc.styles';

const AnimatedSvgCircle = Animated.createAnimatedComponent(Circle);

interface ProgressArcProps {
  percentage: number;
  label?: string;
  size?: number;
  color?: string;
}

export function ProgressArc({ percentage, label, size = 120, color }: ProgressArcProps) {
  const { colors } = useAppTheme();
  const clamped = Math.max(0, Math.min(100, percentage));
  const strokeWidth = 10;
  const radius = Math.max(12, (size - strokeWidth) / 2);
  const circumference = 2 * Math.PI * radius;
  const progress = useSharedValue(clamped / 100);

  useEffect(() => {
    progress.value = withTiming(clamped / 100, {
      duration: 720,
      easing: Easing.out(Easing.ease),
    });
  }, [clamped, progress]);

  const animatedProps = useAnimatedProps(() => ({
    strokeDashoffset: circumference * (1 - progress.value),
  }));

  return (
    <View style={styles.container}>
      <View style={[styles.ringBox, createCircleBoxStyle(size)]}>
        <Svg width={size} height={size}>
          <Circle
            cx={size / 2}
            cy={size / 2}
            r={radius}
            stroke={colors.border}
            strokeWidth={strokeWidth}
            fill="none"
          />
          <AnimatedSvgCircle
            cx={size / 2}
            cy={size / 2}
            r={radius}
            stroke={color ?? colors.primary}
            strokeWidth={strokeWidth}
            strokeDasharray={`${circumference} ${circumference}`}
            animatedProps={animatedProps}
            strokeLinecap="round"
            rotation={-90}
            origin={`${size / 2}, ${size / 2}`}
            fill="none"
          />
        </Svg>
        <View style={styles.centerTextWrap}>
          <SafeText variant="h1" style={[styles.valText, createSafeTextColorStyle(colors.textPrimary)]}>
            {Math.round(clamped)}%
          </SafeText>
        </View>
      </View>
      {label ? (
        <SafeText variant="caption" color="secondary" style={styles.label}>
          {label}
        </SafeText>
      ) : null}
    </View>
  );
}
