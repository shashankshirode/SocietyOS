import { TextStyle, Platform } from 'react-native';

const fontFamilyFallback = Platform.select({
  ios: 'Inter-Regular',
  android: 'Inter-Regular',
  default: 'Inter-Regular, System, sans-serif',
});
const fontFamily = fontFamilyFallback;

export const FONT_FAMILY = fontFamily;
export const FONT_FAMILY_FALLBACK = Platform.select({
  ios: 'System',
  android: 'Roboto',
  default: 'System',
});
export const FONT_FAMILY_INTER = Platform.select({
  ios: 'Inter-Regular',
  android: 'Inter-Regular',
  default: 'Inter-Regular, System, sans-serif',
});
export const FONT_FAMILY_INTER_MEDIUM = Platform.select({
  ios: 'Inter-Medium',
  android: 'Inter-Medium',
  default: 'Inter-Medium, System, sans-serif',
});
export const FONT_FAMILY_INTER_SEMIBOLD = Platform.select({
  ios: 'Inter-SemiBold',
  android: 'Inter-SemiBold',
  default: 'Inter-SemiBold, System, sans-serif',
});
export const FONT_FAMILY_INTER_BOLD = Platform.select({
  ios: 'Inter-Bold',
  android: 'Inter-Bold',
  default: 'Inter-Bold, System, sans-serif',
});
export const FONT_FAMILY_SERIF = Platform.select({
  ios: 'CormorantGaramond-Regular',
  android: 'CormorantGaramond-Regular',
  default: 'CormorantGaramond-Regular, Georgia, serif',
});
export const FONT_FAMILY_SERIF_BOLD = Platform.select({
  ios: 'CormorantGaramond-Bold',
  android: 'CormorantGaramond-Bold',
  default: 'CormorantGaramond-Bold, Georgia, serif',
});
export const FONT_FAMILY_SERIF_ITALIC = Platform.select({
  ios: 'CormorantGaramond-Italic',
  android: 'CormorantGaramond-Italic',
  default: 'CormorantGaramond-Italic, Georgia, serif',
});

export const typographyScale = {
  display: {
    fontFamily: FONT_FAMILY_SERIF_BOLD,
    fontSize: 32,
    fontWeight: '700',
    lineHeight: 40,
    letterSpacing: -0.4,
  } as TextStyle,
  h1: {
    fontFamily: FONT_FAMILY_INTER_BOLD,
    fontSize: 28,
    fontWeight: '800',
    lineHeight: 36,
    letterSpacing: -0.4,
  } as TextStyle,
  h2: {
    fontFamily: FONT_FAMILY_INTER_BOLD,
    fontSize: 24,
    fontWeight: '700',
    lineHeight: 32,
    letterSpacing: -0.3,
  } as TextStyle,
  h3: {
    fontFamily: FONT_FAMILY_INTER_SEMIBOLD,
    fontSize: 20,
    fontWeight: '700',
    lineHeight: 28,
    letterSpacing: -0.2,
  } as TextStyle,
  title: {
    fontFamily: FONT_FAMILY_INTER_SEMIBOLD,
    fontSize: 18,
    fontWeight: '700',
    lineHeight: 26,
    letterSpacing: -0.15,
  } as TextStyle,
  body: {
    fontFamily: FONT_FAMILY_INTER,
    fontSize: 15,
    fontWeight: '400',
    lineHeight: 22,
    letterSpacing: 0,
  } as TextStyle,
  bodyStrong: {
    fontFamily: FONT_FAMILY_INTER_SEMIBOLD,
    fontSize: 15,
    fontWeight: '600',
    lineHeight: 22,
    letterSpacing: 0,
  } as TextStyle,
  caption: {
    fontFamily: FONT_FAMILY_INTER_MEDIUM,
    fontSize: 13,
    fontWeight: '500',
    lineHeight: 18,
    letterSpacing: 0,
  } as TextStyle,
  tiny: {
    fontFamily: FONT_FAMILY_INTER_SEMIBOLD,
    fontSize: 11,
    fontWeight: '600',
    lineHeight: 16,
    letterSpacing: 0.1,
  } as TextStyle,
  displayLarge: {
    fontFamily: FONT_FAMILY_SERIF_BOLD,
    fontSize: 36,
    fontWeight: '700',
    lineHeight: 44,
    letterSpacing: -0.5,
  } as TextStyle,
  displayMedium: {
    fontFamily: FONT_FAMILY_INTER_BOLD,
    fontSize: 28,
    fontWeight: '700',
    lineHeight: 36,
    letterSpacing: -0.4,
  } as TextStyle,
  screenTitle: {
    fontFamily: FONT_FAMILY_INTER_BOLD,
    fontSize: 24,
    fontWeight: '700',
    lineHeight: 32,
    letterSpacing: -0.3,
  } as TextStyle,
  screenSubtitle: {
    fontFamily: FONT_FAMILY_INTER,
    fontSize: 16,
    fontWeight: '400',
    lineHeight: 22,
    letterSpacing: 0.1,
  } as TextStyle,
  sectionTitle: {
    fontFamily: FONT_FAMILY_INTER_SEMIBOLD,
    fontSize: 18,
    fontWeight: '600',
    lineHeight: 24,
    letterSpacing: -0.15,
  } as TextStyle,
  cardTitle: {
    fontFamily: FONT_FAMILY_INTER_SEMIBOLD,
    fontSize: 15,
    fontWeight: '600',
    lineHeight: 20,
    letterSpacing: -0.1,
  } as TextStyle,
  bodyLarge: {
    fontFamily: FONT_FAMILY_INTER,
    fontSize: 16,
    fontWeight: '400',
    lineHeight: 24,
  } as TextStyle,
  bodyMedium: {
    fontFamily: FONT_FAMILY_INTER_MEDIUM,
    fontSize: 14,
    fontWeight: '500',
    lineHeight: 20,
  } as TextStyle,
  bodySmall: {
    fontFamily: FONT_FAMILY_INTER,
    fontSize: 13,
    fontWeight: '400',
    lineHeight: 18,
  } as TextStyle,
  label: {
    fontFamily: FONT_FAMILY_INTER_MEDIUM,
    fontSize: 14,
    fontWeight: '500',
    lineHeight: 20,
  } as TextStyle,
  button: {
    fontFamily: FONT_FAMILY_INTER_SEMIBOLD,
    fontSize: 14,
    fontWeight: '600',
    lineHeight: 20,
    letterSpacing: 0.1,
  } as TextStyle,
  tabLabel: {
    fontFamily: FONT_FAMILY_INTER_SEMIBOLD,
    fontSize: 11,
    fontWeight: '600',
    lineHeight: 14,
    letterSpacing: 0.2,
  } as TextStyle,
  statusBadge: {
    fontFamily: FONT_FAMILY_INTER_BOLD,
    fontSize: 11,
    fontWeight: '700',
    lineHeight: 14,
    letterSpacing: 0.3,
  } as TextStyle,
  formLabel: {
    fontFamily: FONT_FAMILY_INTER_SEMIBOLD,
    fontSize: 13,
    fontWeight: '600',
    lineHeight: 18,
    letterSpacing: 0.1,
  } as TextStyle,
  formError: {
    fontFamily: FONT_FAMILY_INTER_MEDIUM,
    fontSize: 12,
    fontWeight: '500',
    lineHeight: 16,
  } as TextStyle,
  largeAmount: {
    fontFamily: FONT_FAMILY_INTER_BOLD,
    fontSize: 32,
    fontWeight: '700',
    lineHeight: 40,
    letterSpacing: -0.5,
  } as TextStyle,
  metric: {
    fontFamily: FONT_FAMILY_INTER_BOLD,
    fontSize: 28,
    fontWeight: '800',
    lineHeight: 34,
    letterSpacing: -0.4,
  } as TextStyle,
  subtitle: {
    fontFamily: FONT_FAMILY_INTER_SEMIBOLD,
    fontSize: 16,
    fontWeight: '600',
    lineHeight: 22,
    letterSpacing: -0.1,
  } as TextStyle,
} as const;

export type TypographyScale = typeof typographyScale;
export type TypographyToken = keyof TypographyScale;
export const Typography = typographyScale;
export type TextStyleToken = TypographyToken;
