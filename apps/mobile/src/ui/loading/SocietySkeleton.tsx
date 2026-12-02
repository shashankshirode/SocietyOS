import React, { createContext, useContext, useEffect } from 'react';
import { AccessibilityInfo, type DimensionValue, type StyleProp, type ViewStyle } from 'react-native';
import Animated, {
  cancelAnimation,
  Easing,
  useAnimatedStyle,
  useSharedValue,
  withRepeat,
  withTiming,
  type SharedValue,
} from 'react-native-reanimated';
import { LinearGradient } from 'expo-linear-gradient';
import { useAppTheme } from '../../shared/theme/useAppTheme';
import { Radius } from '../../shared/theme/radius';
import { motionTokens } from '../../shared/theme/motion';
import { societySkeletonTokens } from '../../shared/theme/societyTheme';
import type { Absent } from '../../shared/types/absence.types';
import { createSkeletonBoxStyle, styles } from './styles/SocietySkeleton.styles';

const ShimmerContext = createContext<SharedValue<number> | null>(null);

export function SocietyShimmerProvider({
  children,
  animate = true,
}: {
  readonly children: React.ReactNode;
  readonly animate?: boolean;
}) {
  const shimmerValue = useSharedValue(-120);
  useEffect(() => {
    let cancelled = false;
    AccessibilityInfo.isReduceMotionEnabled().then((reduceMotion) => {
      if (cancelled) return;
      if (reduceMotion || !animate) {
        shimmerValue.value = 0;
      } else {
        shimmerValue.value = withRepeat(
          withTiming(260, {
            duration: motionTokens.duration.shimmer,
            easing: Easing.inOut(Easing.ease),
          }),
          -1,
          false,
        );
      }
    });
    return () => {
      cancelled = true;
      cancelAnimation(shimmerValue);
    };
  }, [animate, shimmerValue]);
  return <ShimmerContext.Provider value={shimmerValue}>{children}</ShimmerContext.Provider>;
}

export function useSocietyShimmerValue(): SharedValue<number> | null {
  return useContext(ShimmerContext);
}

export interface SocietySkeletonProps {
  readonly width?: DimensionValue | Absent;
  readonly height?: DimensionValue | Absent;
  readonly borderRadius?: number | Absent;
  readonly style?: StyleProp<ViewStyle> | Absent;
  readonly testID?: string | Absent;
  readonly animate?: boolean | Absent;
}

export function SocietySkeleton({
  width = '100%',
  height = 16,
  borderRadius = Radius.sm,
  style,
  testID,
  animate = true,
}: SocietySkeletonProps) {
  const { isDark } = useAppTheme();
  const contextValue = useSocietyShimmerValue();
  const localValue = useSharedValue(-120);

  useEffect(() => {
    if (contextValue || !animate) return;
    let cancelled = false;
    AccessibilityInfo.isReduceMotionEnabled().then((reduceMotion) => {
      if (cancelled) return;
      if (reduceMotion) {
        localValue.value = 0;
      } else {
        localValue.value = withRepeat(
          withTiming(260, {
            duration: motionTokens.duration.shimmer,
            easing: Easing.inOut(Easing.ease),
          }),
          -1,
          false,
        );
      }
    });
    return () => {
      cancelled = true;
      cancelAnimation(localValue);
    };
  }, [animate, contextValue, localValue]);

  const sweepValue = contextValue ?? localValue;
  const sweepStyle = useAnimatedStyle(() => ({
    transform: [{ translateX: sweepValue.value }],
  }));

  const tokenScheme = isDark ? societySkeletonTokens.dark : societySkeletonTokens.light;
  const baseBackgroundColor = tokenScheme.surface;
  const sweepHighlight = isDark ? 'rgba(255,255,255,0.08)' : 'rgba(255,255,255,0.55)';

  return (
    <Animated.View
      testID={testID}
      style={[
        styles.root,
        createSkeletonBoxStyle(width ?? '100%', height ?? 16, borderRadius ?? Radius.sm, baseBackgroundColor),
        style,
      ]}
      accessibilityElementsHidden
      importantForAccessibility="no-hide-descendants"
    >
      {animate ? (
        <Animated.View style={[styles.sweepTrack, sweepStyle]}>
          <LinearGradient
            colors={['transparent', sweepHighlight, 'transparent']}
            start={{ x: 0, y: 0.5 }}
            end={{ x: 1, y: 0.5 }}
            style={styles.sweepGradient}
          />
        </Animated.View>
      ) : null}
    </Animated.View>
  );
}

export default SocietySkeleton;
