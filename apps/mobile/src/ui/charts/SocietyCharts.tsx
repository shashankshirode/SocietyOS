import React, { useEffect, useMemo, useState } from 'react';
import { Pressable, Text, View } from 'react-native';
import Animated, {
  FadeInDown,
  useAnimatedStyle,
  useSharedValue,
  withDelay,
  withSpring,
  withTiming,
} from 'react-native-reanimated';
import Svg, { Circle, Defs, LinearGradient as SvgGradient, Path, Polyline, Stop } from 'react-native-svg';
import { useAppTheme } from '../../shared/theme/useAppTheme';
import { HapticFeedback } from '../../shared/utils/haptics';
import {
  createBarHeightStyle,
  createBgStyle,
  createCircleSizeStyle,
  createSurfaceBorderStyle,
  createTextColorStyle,
  styles,
} from './styles/SocietyCharts.styles';

export interface BarDatum {
  readonly label: string;
  readonly primary: number;
  readonly secondary?: number;
  readonly hint?: string;
}

export interface DonutSegment {
  readonly label: string;
  readonly value: number;
  readonly color: string;
}

function AnimatedBar({
  targetHeight,
  color,
  delayMs,
  trackColor,
}: {
  readonly targetHeight: number;
  readonly color: string;
  readonly delayMs: number;
  readonly trackColor: string;
}) {
  const heightProgress = useSharedValue(0);

  useEffect(() => {
    heightProgress.value = withDelay(
      delayMs,
      withSpring(Math.max(6, targetHeight), { damping: 14, stiffness: 110 }),
    );
  }, [delayMs, heightProgress, targetHeight]);

  const animStyle = useAnimatedStyle(() => ({
    height: heightProgress.value,
  }));

  return (
    <View style={[styles.barTrack, createBgStyle(trackColor)]}>
      <Animated.View style={[styles.barFill, createBarHeightStyle(targetHeight, color), animStyle]} />
    </View>
  );
}

export function AnimatedBarChart({
  title,
  subtitle,
  badgeText,
  data,
  primaryLabel = 'Collected',
  secondaryLabel,
  primaryColor,
  secondaryColor,
}: {
  readonly title: string;
  readonly subtitle?: string;
  readonly badgeText?: string;
  readonly data: readonly BarDatum[];
  readonly primaryLabel?: string;
  readonly secondaryLabel?: string;
  readonly primaryColor?: string;
  readonly secondaryColor?: string;
}) {
  const { colors } = useAppTheme();
  const [activeIndex, setActiveIndex] = useState<number>(Math.max(0, data.length - 1));
  const pColor = primaryColor ?? colors.primary;
  const sColor = secondaryColor ?? colors.info;

  const maxVal = useMemo(() => {
    let max = 1;
    for (const item of data) {
      if (item.primary > max) max = item.primary;
      if (item.secondary !== undefined && item.secondary > max) max = item.secondary;
    }
    return max;
  }, [data]);

  const activeDatum = data[activeIndex] ?? data[0];

  return (
    <Animated.View
      entering={FadeInDown.duration(340).springify()}
      style={[styles.card, createSurfaceBorderStyle(colors.surface, colors.border)]}
    >
      <View style={styles.headerRow}>
        <View style={styles.titleBlock}>
          <Text style={[styles.title, createTextColorStyle(colors.textPrimary)]}>{title}</Text>
          {subtitle ? (
            <Text style={[styles.subtitle, createTextColorStyle(colors.textSecondary)]}>{subtitle}</Text>
          ) : null}
        </View>
        {badgeText || activeDatum ? (
          <View style={[styles.chipBadge, createBgStyle(colors.primarySoft)]}>
            <Text style={[styles.chipBadgeText, createTextColorStyle(colors.primary)]}>
              {badgeText ?? activeDatum?.hint ?? `${activeDatum?.primary ?? 0}`}
            </Text>
          </View>
        ) : null}
      </View>

      <View style={styles.barsViewport}>
        {data.map((item, idx) => {
          const pHeight = Math.round((item.primary / maxVal) * 96);
          const sHeight = item.secondary !== undefined ? Math.round((item.secondary / maxVal) * 96) : null;
          const isSelected = idx === activeIndex;
          return (
            <Pressable
              key={item.label}
              onPress={() => {
                HapticFeedback.light();
                setActiveIndex(idx);
              }}
              style={styles.barColumn}
            >
              {isSelected ? (
                <Text style={[styles.barValueHint, createTextColorStyle(pColor)]}>
                  {item.hint ?? `${item.primary}`}
                </Text>
              ) : null}
              <View style={styles.barPair}>
                {sHeight !== null ? (
                  <AnimatedBar
                    targetHeight={sHeight}
                    color={sColor}
                    delayMs={idx * 45}
                    trackColor={colors.border}
                  />
                ) : null}
                <AnimatedBar
                  targetHeight={pHeight}
                  color={pColor}
                  delayMs={idx * 45 + 30}
                  trackColor={colors.border}
                />
              </View>
              <Text
                style={[
                  styles.barLabel,
                  createTextColorStyle(isSelected ? colors.textPrimary : colors.textSecondary),
                ]}
              >
                {item.label}
              </Text>
            </Pressable>
          );
        })}
      </View>

      <View style={styles.legendRow}>
        <View style={styles.legendItem}>
          <View style={[styles.legendDot, createBgStyle(pColor)]} />
          <Text style={[styles.legendText, createTextColorStyle(colors.textSecondary)]}>{primaryLabel}</Text>
        </View>
        {secondaryLabel ? (
          <View style={styles.legendItem}>
            <View style={[styles.legendDot, createBgStyle(sColor)]} />
            <Text style={[styles.legendText, createTextColorStyle(colors.textSecondary)]}>{secondaryLabel}</Text>
          </View>
        ) : null}
      </View>
    </Animated.View>
  );
}

export function AnimatedDonutChart({
  title,
  subtitle,
  centerValue,
  centerLabel,
  segments,
  size = 112,
}: {
  readonly title: string;
  readonly subtitle?: string;
  readonly centerValue: string;
  readonly centerLabel: string;
  readonly segments: readonly DonutSegment[];
  readonly size?: number;
}) {
  const { colors } = useAppTheme();
  const radius = (size - 16) / 2;
  const circumference = 2 * Math.PI * radius;
  const total = Math.max(
    1,
    segments.reduce((sum, seg) => sum + Math.max(0, seg.value), 0),
  );

  const slices = useMemo(() => {
    return segments.reduce<{
      readonly items: readonly (DonutSegment & { readonly strokeLength: number; readonly dashOffset: number })[];
      readonly acc: number;
    }>(
      (state, seg) => {
        const portion = Math.max(0, seg.value) / total;
        const strokeLength = portion * circumference;
        return {
          items: [...state.items, { ...seg, strokeLength, dashOffset: -state.acc }],
          acc: state.acc + strokeLength,
        };
      },
      { items: [], acc: 0 },
    ).items;
  }, [circumference, segments, total]);

  return (
    <Animated.View
      entering={FadeInDown.duration(340).springify()}
      style={[styles.card, createSurfaceBorderStyle(colors.surface, colors.border)]}
    >
      <View style={styles.headerRow}>
        <View style={styles.titleBlock}>
          <Text style={[styles.title, createTextColorStyle(colors.textPrimary)]}>{title}</Text>
          {subtitle ? (
            <Text style={[styles.subtitle, createTextColorStyle(colors.textSecondary)]}>{subtitle}</Text>
          ) : null}
        </View>
      </View>

      <View style={styles.donutBody}>
        <View style={[styles.donutRingWrap, createCircleSizeStyle(size)]}>
          <Svg width={size} height={size}>
            <Circle
              cx={size / 2}
              cy={size / 2}
              r={radius}
              stroke={colors.border}
              strokeWidth={12}
              fill="none"
            />
            {slices.map((slice) => (
              <Circle
                key={slice.label}
                cx={size / 2}
                cy={size / 2}
                r={radius}
                stroke={slice.color}
                strokeWidth={12}
                strokeDasharray={`${slice.strokeLength} ${circumference}`}
                strokeDashoffset={slice.dashOffset}
                strokeLinecap="round"
                rotation={-90}
                origin={`${size / 2}, ${size / 2}`}
                fill="none"
              />
            ))}
          </Svg>
          <View style={styles.donutCenter}>
            <Text style={[styles.donutCenterValue, createTextColorStyle(colors.textPrimary)]}>{centerValue}</Text>
            <Text style={[styles.donutCenterLabel, createTextColorStyle(colors.textSecondary)]}>{centerLabel}</Text>
          </View>
        </View>

        <View style={styles.donutLegend}>
          {segments.map((seg) => (
            <View key={seg.label} style={styles.donutLegendRow}>
              <View style={styles.donutLegendLeft}>
                <View style={[styles.legendDot, createBgStyle(seg.color)]} />
                <Text style={[styles.legendText, createTextColorStyle(colors.textSecondary)]} numberOfLines={1}>
                  {seg.label}
                </Text>
              </View>
              <Text style={[styles.donutLegendValue, createTextColorStyle(colors.textPrimary)]}>
                {seg.value}
              </Text>
            </View>
          ))}
        </View>
      </View>
    </Animated.View>
  );
}

export function AnimatedSparklineChart({
  title,
  valueText,
  deltaText,
  points,
  strokeColor,
}: {
  readonly title: string;
  readonly valueText: string;
  readonly deltaText: string;
  readonly points: readonly number[];
  readonly strokeColor?: string;
}) {
  const { colors } = useAppTheme();
  const color = strokeColor ?? colors.primary;
  const width = 148;
  const height = 52;
  const safePoints = points.length >= 2 ? points : [4, 7, 5, 9, 8, 12];
  const minVal = Math.min(...safePoints);
  const maxVal = Math.max(...safePoints, minVal + 1);

  const coords = safePoints.map((val, idx) => {
    const x = 6 + (idx / (safePoints.length - 1)) * (width - 12);
    const y = height - 8 - ((val - minVal) / (maxVal - minVal)) * (height - 16);
    return { x, y };
  });

  const polylineStr = coords.map((p) => `${p.x.toFixed(1)},${p.y.toFixed(1)}`).join(' ');
  const first = coords[0];
  const last = coords[coords.length - 1];
  const areaPath =
    first && last
      ? `M ${first.x.toFixed(1)} ${height} L ${coords
          .map((p) => `${p.x.toFixed(1)} ${p.y.toFixed(1)}`)
          .join(' L ')} L ${last.x.toFixed(1)} ${height} Z`
      : '';

  return (
    <Animated.View
      entering={FadeInDown.duration(340).springify()}
      style={[styles.card, createSurfaceBorderStyle(colors.surface, colors.border)]}
    >
      <View style={styles.sparklineWrap}>
        <View style={styles.sparkMetric}>
          <Text style={[styles.sparkLabel, createTextColorStyle(colors.textSecondary)]}>{title}</Text>
          <Text style={[styles.sparkValue, createTextColorStyle(colors.textPrimary)]}>{valueText}</Text>
          <Text style={[styles.sparkLabel, createTextColorStyle(colors.success)]}>{deltaText}</Text>
        </View>
        <Svg width={width} height={height}>
          <Defs>
            <SvgGradient id="sparkGrad" x1="0" y1="0" x2="0" y2="1">
              <Stop offset="0" stopColor={color} stopOpacity="0.28" />
              <Stop offset="1" stopColor={color} stopOpacity="0.02" />
            </SvgGradient>
          </Defs>
          {areaPath ? <Path d={areaPath} fill="url(#sparkGrad)" /> : null}
          <Polyline
            points={polylineStr}
            fill="none"
            stroke={color}
            strokeWidth={2.5}
            strokeLinecap="round"
            strokeLinejoin="round"
          />
          {last ? <Circle cx={last.x} cy={last.y} r={4} fill={color} /> : null}
        </Svg>
      </View>
    </Animated.View>
  );
}

export function AnimatedMetricCounter({
  targetValue,
  prefix = '',
  suffix = '',
}: {
  readonly targetValue: number;
  readonly prefix?: string;
  readonly suffix?: string;
}) {
  const progress = useSharedValue(0);

  useEffect(() => {
    progress.value = withTiming(1, { duration: 480 });
  }, [progress, targetValue]);

  return (
    <Text>
      {prefix}
      {targetValue.toLocaleString()}
      {suffix}
    </Text>
  );
}
