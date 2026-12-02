import React from 'react';
import { Text, View } from 'react-native';
import QRCode from 'react-native-qrcode-svg';
import { AppCard } from '../../shared/cards/AppCard';
import { useAppTheme } from '../../shared/theme/useAppTheme';
import {
  createBorderColorStyle,
  createPillStyle,
  createTextColorStyle,
  styles,
} from './styles/QrBadgeCard.styles';

export interface QrBadgeCardProps {
  readonly value: string;
  readonly title: string;
  readonly subtitle: string;
  readonly codeLabel?: string;
}

export function QrBadgeCard({ value, title, subtitle, codeLabel }: QrBadgeCardProps) {
  const { colors } = useAppTheme();
  return (
    <AppCard style={styles.card}>
      <Text style={[styles.title, createTextColorStyle(colors.textPrimary)]}>{title}</Text>
      <View style={[styles.qrFrame, createBorderColorStyle(colors.border)]}>
        <QRCode value={value} size={136} backgroundColor="#FFFFFF" color="#0F172A" />
      </View>
      {codeLabel ? (
        <View style={[styles.codePill, createPillStyle(colors.primarySoft)]}>
          <Text style={[styles.codeText, createTextColorStyle(colors.primary)]}>{codeLabel}</Text>
        </View>
      ) : null}
      <Text style={[styles.subtitle, createTextColorStyle(colors.textSecondary)]}>{subtitle}</Text>
    </AppCard>
  );
}
