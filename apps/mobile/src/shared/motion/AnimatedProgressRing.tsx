import React, { useEffect } from 'react';
import { Text, View, type ViewStyle } from 'react-native';
import Animated, { useAnimatedProps, useSharedValue, withTiming, Easing } from 'react-native-reanimated';
import Svg, { Circle } from 'react-native-svg';
import { useAppTheme } from '../theme/useAppTheme';
import {
  createContainerSizeStyle,
  createTextColorStyle,
  styles,
} from './styles/AnimatedProgressRing.styles';

const AnimatedSvgCircle = Animated.createAnimatedComponent(Circle);

type AnimatedProgressRingProps = {
  progress: number;
  label?: string;
  size?: number;
  strokeWidth?: number;
  color?: string;
  style?: ViewStyle;
};

export function AnimatedProgressRing({
  progress,
  label,
  size = 76,
  strokeWidth = 7,
  color,
  style,
}: AnimatedProgressRingProps) {
  const { colors } = useAppTheme();
  const clamped = Math.max(0, Math.min(100, progress));
  const ringColor = color ?? colors.primary;
  const radius = Math.max(8, (size - strokeWidth) / 2);
  const circumference = 2 * Math.PI * radius;
  const animatedRatio = useSharedValue(clamped / 100);

  useEffect(() => {
    animatedRatio.value = withTiming(clamped / 100, {
      duration: 650,
      easing: Easing.out(Easing.ease),
    });
  }, [animatedRatio, clamped]);

  const animatedProps = useAnimatedProps(() => ({
    strokeDashoffset: circumference * (1 - animatedRatio.value),
  }));

  return (
    <View style={[styles.wrapper, createContainerSizeStyle(size), style]}>
      <Svg width={size} height={size}>
        <Circle
          cx={size / 2}
          cy={size / 2}
          r={radius}
          stroke={colors.primarySoft}
          strokeWidth={strokeWidth}
          fill="none"
        />
        <AnimatedSvgCircle
          cx={size / 2}
          cy={size / 2}
          r={radius}
          stroke={ringColor}
          strokeWidth={strokeWidth}
          strokeDasharray={`${circumference} ${circumference}`}
          animatedProps={animatedProps}
          strokeLinecap="round"
          rotation={-90}
          origin={`${size / 2}, ${size / 2}`}
          fill="none"
        />
      </Svg>
      <View style={styles.centerContent}>
        <Text style={[styles.value, createTextColorStyle(colors.textPrimary)]}>
          {Math.round(clamped)}%
        </Text>
        {label ? (
          <Text style={[styles.label, createTextColorStyle(colors.textSecondary)]} numberOfLines={1}>
            {label}
          </Text>
        ) : null}
      </View>
    </View>
  );
}
