import React, { createContext, useCallback, useContext, useEffect, useRef, useState } from 'react';
import { Pressable, Text, View } from 'react-native';
import Animated, { FadeInUp, FadeOutUp } from 'react-native-reanimated';
import { useSafeAreaInsets } from 'react-native-safe-area-context';
import Ionicons from '@expo/vector-icons/Ionicons';
import { BlurView } from 'expo-blur';
import { HapticFeedback } from '../../shared/utils/haptics';
import { useAppTheme } from '../../shared/theme/useAppTheme';
import {
  createAccentStripStyle,
  createIconBadgeStyle,
  createOverlayTopStyle,
  createTextColorStyle,
  styles,
} from './styles/ToastProvider.styles';

export type ToastTone = 'success' | 'info' | 'warning' | 'error';

export interface ToastPayload {
  title: string;
  message?: string;
  tone?: ToastTone;
  durationMs?: number;
}

interface ToastContextValue {
  showToast: (payload: ToastPayload) => void;
  hideToast: () => void;
}

const ToastContext = createContext<ToastContextValue>({
  showToast: () => {},
  hideToast: () => {},
});

let globalToastListener: ((payload: ToastPayload) => void) | null = null;

export const AppToast = {
  show(payload: ToastPayload) {
    globalToastListener?.(payload);
  },
};

export function useToast(): ToastContextValue {
  return useContext(ToastContext);
}

export function ToastProvider({ children }: { children: React.ReactNode }) {
  const { colors, dark } = useAppTheme();
  const insets = useSafeAreaInsets();
  const [toast, setToast] = useState<(ToastPayload & { id: number }) | null>(null);
  const timerRef = useRef<ReturnType<typeof setTimeout> | null>(null);

  const hideToast = useCallback(() => {
    if (timerRef.current) {
      clearTimeout(timerRef.current);
      timerRef.current = null;
    }
    setToast(null);
  }, []);

  const showToast = useCallback((payload: ToastPayload) => {
    if (timerRef.current) {
      clearTimeout(timerRef.current);
    }
    const tone = payload.tone ?? 'info';
    if (tone === 'success') HapticFeedback.success();
    else if (tone === 'warning') HapticFeedback.warning();
    else if (tone === 'error') HapticFeedback.error();
    else HapticFeedback.light();

    const id = Date.now();
    setToast({ ...payload, id });
    timerRef.current = setTimeout(() => {
      setToast((prev) => (prev?.id === id ? null : prev));
    }, payload.durationMs ?? 3200);
  }, []);

  useEffect(() => {
    globalToastListener = showToast;
    return () => {
      if (globalToastListener === showToast) {
        globalToastListener = null;
      }
      if (timerRef.current) {
        clearTimeout(timerRef.current);
      }
    };
  }, [showToast]);

  const toneColor =
    toast?.tone === 'success'
      ? colors.success
      : toast?.tone === 'warning'
        ? colors.warning
        : toast?.tone === 'error'
          ? colors.danger
          : colors.primary;

  const toneIcon: keyof typeof Ionicons.glyphMap =
    toast?.tone === 'success'
      ? 'checkmark-circle'
      : toast?.tone === 'warning'
        ? 'alert-circle'
        : toast?.tone === 'error'
          ? 'close-circle'
          : 'sparkles';

  return (
    <ToastContext.Provider value={{ showToast, hideToast }}>
      {children}
      {toast ? (
        <Animated.View
          key={toast.id}
          entering={FadeInUp.springify().damping(18).stiffness(210)}
          exiting={FadeOutUp.duration(180)}
          style={[styles.overlay, createOverlayTopStyle(Math.max(insets.top + 8, 16))]}
          pointerEvents="box-none"
        >
          <Pressable onPress={hideToast} style={styles.pressable}>
            <BlurView intensity={dark ? 45 : 70} tint={dark ? 'dark' : 'light'} style={styles.blurCard}>
              <View style={[styles.accentStrip, createAccentStripStyle(toneColor)]} />
              <View style={[styles.iconBadge, createIconBadgeStyle(`${toneColor}1E`)]}>
                <Ionicons name={toneIcon} size={20} color={toneColor} />
              </View>
              <View style={styles.textCol}>
                <Text style={[styles.title, createTextColorStyle(colors.textPrimary)]} numberOfLines={1}>
                  {toast.title}
                </Text>
                {toast.message ? (
                  <Text style={[styles.message, createTextColorStyle(colors.textSecondary)]} numberOfLines={2}>
                    {toast.message}
                  </Text>
                ) : null}
              </View>
              <Ionicons name="close" size={16} color={colors.textMuted} />
            </BlurView>
          </Pressable>
        </Animated.View>
      ) : null}
    </ToastContext.Provider>
  );
}
