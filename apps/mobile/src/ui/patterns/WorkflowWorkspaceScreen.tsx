import React, { useCallback, useEffect, useMemo, useState } from 'react';
import { Pressable, RefreshControl, ScrollView, Text, View } from 'react-native';
import { SafeAreaView } from 'react-native-safe-area-context';
import Animated, { FadeInDown, FadeInUp } from 'react-native-reanimated';
import { LinearGradient } from 'expo-linear-gradient';
import Ionicons from '@expo/vector-icons/Ionicons';
import { ScreenContainer } from '../../shared/layouts/ScreenContainer';
import { ResponsivePageHeader } from '../../shared/layouts/ResponsivePageHeader';
import { AppCard } from '../../shared/cards/AppCard';
import { AppButton } from '../../shared/components/AppButton';
import { SocietyInput } from '../../shared/components/SocietyInput';
import { StatusBadge } from '../../shared/components/StatusBadge';
import { useAppTheme } from '../../shared/theme/useAppTheme';
import { HapticFeedback } from '../../shared/utils/haptics';
import { AppToast } from '../feedback/ToastProvider';
import {
  createDividerBorderStyle,
  createSurfaceBorderStyle,
  createTextColorStyle,
  styles,
} from './styles/WorkflowWorkspaceScreen.styles';

export type WorkflowIconName = keyof typeof Ionicons.glyphMap;

export interface WorkflowFieldConfig {
  readonly key: string;
  readonly label: string;
  readonly placeholder?: string;
  readonly defaultValue?: string;
  readonly keyboardType?: 'default' | 'numeric' | 'email-address' | 'phone-pad';
  readonly multiline?: boolean;
  readonly options?: readonly string[];
  readonly required?: boolean;
}

export interface WorkflowPreset {
  readonly label: string;
  readonly values: Record<string, string>;
}

export interface WorkflowRecord {
  readonly id: string;
  readonly title: string;
  readonly subtitle: string;
  readonly status?: string;
  readonly timestamp?: string;
}

export interface WorkflowWorkspaceScreenProps {
  readonly title: string;
  readonly subtitle: string;
  readonly badgeLabel?: string;
  readonly workflowCode?: string;
  readonly icon?: WorkflowIconName;
  readonly accentColors?: readonly [string, string];
  readonly fields: readonly WorkflowFieldConfig[];
  readonly presets?: readonly WorkflowPreset[];
  readonly submitLabel?: string;
  readonly successTitle?: string;
  readonly recordsTitle?: string;
  readonly emptyRecordsText?: string;
  readonly initialRecords?: readonly WorkflowRecord[];
  readonly onLoadRecords?: () => Promise<readonly WorkflowRecord[]>;
  readonly onSubmit: (values: Record<string, string>) => Promise<JsonValue>;
  readonly onBack?: () => void;
  readonly topSection?: React.ReactNode;
  readonly bottomSection?: React.ReactNode;
}

function buildInitialValues(fields: readonly WorkflowFieldConfig[]): Record<string, string> {
  const initial: Record<string, string> = {};
  for (const field of fields) {
    initial[field.key] = field.defaultValue ?? (field.options?.[0] ?? '');
  }
  return initial;
}

function summarizeRecordTitle(values: Record<string, string>, fallback: string): string {
  const keys = Object.keys(values);
  for (const key of keys) {
    const val = values[key]?.trim();
    if (val) return val;
  }
  return fallback;
}

export function WorkflowWorkspaceScreen({
  title,
  subtitle,
  badgeLabel = 'LIVE WORKFLOW',
  workflowCode,
  icon = 'layers-outline',
  accentColors,
  fields,
  presets = [],
  submitLabel = 'Submit & Sync',
  successTitle = 'Synced with SocietyOS Server',
  recordsTitle = 'Recent Activity & Records',
  emptyRecordsText = 'No records yet. Submit the form above to create the first live entry.',
  initialRecords = [],
  onLoadRecords,
  onSubmit,
  onBack,
  topSection,
  bottomSection,
}: WorkflowWorkspaceScreenProps) {
  const { colors, dark } = useAppTheme();
  const [values, setValues] = useState<Record<string, string>>(() => buildInitialValues(fields));
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({});
  const [records, setRecords] = useState<readonly WorkflowRecord[]>(initialRecords);
  const [isSubmitting, setIsSubmitting] = useState(false);
  const [isRefreshing, setIsRefreshing] = useState(false);
  const [lastSubmittedSummary, setLastSubmittedSummary] = useState<string | null>(null);

  const heroColors: readonly [string, string] = useMemo(
    () => accentColors ?? (dark ? ['#1E1B4B', '#312E81'] : ['#4338CA', '#6366F1']),
    [accentColors, dark],
  );

  const loadLiveRecords = useCallback(async () => {
    if (!onLoadRecords) return;
    setIsRefreshing(true);
    try {
      const loaded = await onLoadRecords();
      if (loaded.length > 0) {
        setRecords(loaded);
      }
    } catch {
      AppToast.show({ title: 'Could not refresh records', tone: 'warning' });
    } finally {
      setIsRefreshing(false);
    }
  }, [onLoadRecords]);

  useEffect(() => {
    if (!onLoadRecords) return;
    let cancelled = false;
    onLoadRecords()
      .then((loaded) => {
        if (!cancelled && loaded.length > 0) {
          setRecords(loaded);
        }
      })
      .catch(() => undefined);
    return () => {
      cancelled = true;
    };
  }, [onLoadRecords]);

  const updateField = (key: string, nextValue: string) => {
    setValues((prev) => ({ ...prev, [key]: nextValue }));
    if (fieldErrors[key]) {
      setFieldErrors((prev) => {
        const next = { ...prev };
        delete next[key];
        return next;
      });
    }
  };

  const applyPreset = (preset: WorkflowPreset) => {
    HapticFeedback.light();
    setValues((prev) => ({ ...prev, ...preset.values }));
    setFieldErrors({});
  };

  const handleSubmit = async () => {
    const errors: Record<string, string> = {};
    for (const field of fields) {
      if (field.required && !values[field.key]?.trim()) {
        errors[field.key] = `${field.label} is required`;
      }
    }
    if (Object.keys(errors).length > 0) {
      setFieldErrors(errors);
      HapticFeedback.warning();
      const firstError = Object.values(errors)[0];
      AppToast.show({
        title: 'Complete required fields',
        ...(firstError ? { message: firstError } : {}),
        tone: 'warning',
      });
      return;
    }

    setIsSubmitting(true);
    HapticFeedback.medium();
    try {
      const result = await onSubmit(values);
      const summaryTitle = summarizeRecordTitle(values, title);
      const newRecord: WorkflowRecord = {
        id: `rec-${Date.now()}`,
        title: summaryTitle,
        subtitle: Object.entries(values)
          .filter(([, val]) => val.trim().length > 0)
          .slice(0, 3)
          .map(([k, val]) => `${k}: ${val}`)
          .join(' • '),
        status: 'COMPLETED',
        timestamp: 'Just now',
      };
      if (result !== undefined) {
        setRecords((prev) => [newRecord, ...prev]);
      } else {
        setRecords((prev) => [newRecord, ...prev]);
      }
      setLastSubmittedSummary(summaryTitle);
      HapticFeedback.success();
      AppToast.show({
        title: successTitle,
        message: summaryTitle,
        tone: 'success',
      });
      if (onLoadRecords) {
        await loadLiveRecords();
      }
    } catch (error) {
      HapticFeedback.error();
      const message = error instanceof Error ? error.message : 'Request failed. Please retry.';
      AppToast.show({
        title: 'Action failed',
        message,
        tone: 'error',
      });
    } finally {
      setIsSubmitting(false);
    }
  };

  return (
    <ScreenContainer>
      <SafeAreaView style={styles.safeArea} edges={['top', 'left', 'right']}>
        <ResponsivePageHeader title={title} {...(onBack ? { onBack } : {})} />
        <ScrollView
          contentContainerStyle={styles.scrollContent}
          showsVerticalScrollIndicator={false}
          refreshControl={
            onLoadRecords ? (
              <RefreshControl refreshing={isRefreshing} onRefresh={loadLiveRecords} />
            ) : undefined
          }
        >
          <Animated.View entering={FadeInDown.duration(340).springify()}>
            <LinearGradient
              colors={heroColors}
              start={{ x: 0, y: 0 }}
              end={{ x: 1, y: 1 }}
              style={styles.heroCard}
            >
              <View style={styles.heroTopRow}>
                <View style={styles.heroIconBadge}>
                  <Ionicons name={icon} size={22} color="#FFFFFF" />
                </View>
                <View style={styles.heroBadgePill}>
                  <Text style={styles.heroBadgeText}>{badgeLabel}</Text>
                </View>
              </View>
              <Text style={styles.heroTitle}>{title}</Text>
              <Text style={styles.heroSubtitle}>{subtitle}</Text>
              <View style={styles.heroStatsRow}>
                <View style={styles.heroStatTile}>
                  <Text style={styles.heroStatValue}>{records.length}</Text>
                  <Text style={styles.heroStatLabel}>Tracked Entries</Text>
                </View>
                <View style={styles.heroStatTile}>
                  <Text style={styles.heroStatValue}>{workflowCode ?? 'SYNC'}</Text>
                  <Text style={styles.heroStatLabel}>Module Channel</Text>
                </View>
              </View>
            </LinearGradient>
          </Animated.View>

          {topSection}

          <Animated.View entering={FadeInUp.delay(80).duration(340).springify()}>
            <AppCard>
              <View style={styles.sectionHeaderRow}>
                <Text style={[styles.sectionTitle, createTextColorStyle(colors.textPrimary)]}>
                  Action Details
                </Text>
                <StatusBadge status="ACTIVE" label={workflowCode ?? 'LIVE'} />
              </View>

              {presets.length > 0 ? (
                <View style={styles.presetRow}>
                  {presets.map((preset) => (
                    <Pressable
                      key={preset.label}
                      onPress={() => applyPreset(preset)}
                      style={[
                        styles.presetChip,
                        createSurfaceBorderStyle(colors.primarySoft, colors.primary),
                      ]}
                    >
                      <Text style={[styles.presetChipText, createTextColorStyle(colors.primary)]}>
                        {preset.label}
                      </Text>
                    </Pressable>
                  ))}
                </View>
              ) : null}

              {fields.map((field) =>
                field.options && field.options.length > 0 ? (
                  <View key={field.key} style={styles.fieldBlock}>
                    <Text style={[styles.fieldLabel, createTextColorStyle(colors.textSecondary)]}>
                      {field.label}
                    </Text>
                    <View style={styles.optionRow}>
                      {field.options.map((opt) => {
                        const selected = values[field.key] === opt;
                        return (
                          <Pressable
                            key={opt}
                            onPress={() => {
                              HapticFeedback.light();
                              updateField(field.key, opt);
                            }}
                            style={[
                              styles.optionChip,
                              createSurfaceBorderStyle(
                                selected ? colors.primarySoft : colors.surface,
                                selected ? colors.primary : colors.border,
                              ),
                            ]}
                          >
                            <Text
                              style={[
                                styles.optionChipText,
                                createTextColorStyle(selected ? colors.primary : colors.textPrimary),
                              ]}
                            >
                              {opt}
                            </Text>
                          </Pressable>
                        );
                      })}
                    </View>
                  </View>
                ) : (
                  <View key={field.key} style={styles.fieldBlock}>
                    <SocietyInput
                      label={field.label}
                      placeholder={field.placeholder ?? `Enter ${field.label.toLowerCase()}`}
                      value={values[field.key] ?? ''}
                      onChangeText={(text) => updateField(field.key, text)}
                      keyboardType={field.keyboardType ?? 'default'}
                      multiline={Boolean(field.multiline)}
                      {...(fieldErrors[field.key] ? { error: fieldErrors[field.key] } : {})}
                    />
                  </View>
                ),
              )}

              <View style={styles.buttonStack}>
                <AppButton
                  title={submitLabel}
                  onPress={handleSubmit}
                  loading={isSubmitting}
                />
              </View>

              {lastSubmittedSummary ? (
                <View
                  style={[
                    styles.successBanner,
                    createSurfaceBorderStyle(colors.successSoft, colors.success),
                  ]}
                >
                  <Ionicons name="checkmark-circle" size={20} color={colors.success} />
                  <View style={styles.successCopyWrap}>
                    <Text style={[styles.successTitle, createTextColorStyle(colors.success)]}>
                      {successTitle}
                    </Text>
                    <Text style={[styles.successSubtitle, createTextColorStyle(colors.textPrimary)]}>
                      {lastSubmittedSummary}
                    </Text>
                  </View>
                </View>
              ) : null}
            </AppCard>
          </Animated.View>

          <Animated.View entering={FadeInUp.delay(140).duration(340).springify()}>
            <AppCard>
              <View style={styles.sectionHeaderRow}>
                <Text style={[styles.sectionTitle, createTextColorStyle(colors.textPrimary)]}>
                  {recordsTitle}
                </Text>
                {onLoadRecords ? (
                  <AppButton title="Refresh" variant="secondary" onPress={loadLiveRecords} />
                ) : null}
              </View>
              {records.length === 0 ? (
                <Text style={[styles.emptyStateText, createTextColorStyle(colors.textMuted)]}>
                  {emptyRecordsText}
                </Text>
              ) : (
                records.map((item) => (
                  <View
                    key={item.id}
                    style={[styles.recordItem, createDividerBorderStyle(colors.border)]}
                  >
                    <View style={styles.recordTopRow}>
                      <Text style={[styles.recordTitle, createTextColorStyle(colors.textPrimary)]}>
                        {item.title}
                      </Text>
                      {item.status ? <StatusBadge status={item.status} label={item.status} /> : null}
                    </View>
                    <Text style={[styles.recordSubtitle, createTextColorStyle(colors.textSecondary)]}>
                      {item.subtitle}
                      {item.timestamp ? ` • ${item.timestamp}` : ''}
                    </Text>
                  </View>
                ))
              )}
            </AppCard>
          </Animated.View>

          {bottomSection}
        </ScrollView>
      </SafeAreaView>
    </ScreenContainer>
  );
}
