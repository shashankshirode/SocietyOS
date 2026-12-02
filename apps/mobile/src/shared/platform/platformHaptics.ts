import { Platform } from 'react-native';
import * as Haptics from 'expo-haptics';

export type HapticFeedbackKind = 'selection' | 'success' | 'warning' | 'error';

export function getHapticFallbackMessageKey(): string {
  return 'resident.platform.hapticsUnavailable';
}

export function triggerOptionalHaptic(kind: HapticFeedbackKind): boolean {
  if (Platform.OS === 'web') {
    return false;
  }
  try {
    if (kind === 'selection') {
      void Haptics.selectionAsync().catch(() => {});
    } else if (kind === 'success') {
      void Haptics.notificationAsync(Haptics.NotificationFeedbackType.Success).catch(() => {});
    } else if (kind === 'warning') {
      void Haptics.notificationAsync(Haptics.NotificationFeedbackType.Warning).catch(() => {});
    } else {
      void Haptics.notificationAsync(Haptics.NotificationFeedbackType.Error).catch(() => {});
    }
    return true;
  } catch {
    return false;
  }
}
