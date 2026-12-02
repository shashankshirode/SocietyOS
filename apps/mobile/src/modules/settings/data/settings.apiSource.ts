import { apiClient } from '../../../core/api/apiClient';
import { readStoredLocale, writeStoredLocale } from '../../../shared/localization/language.storage';
import { SupportedLocale } from '../../../shared/localization/language.models';
import type {
  ResidentSettings,
  UpdateAccessibilityInput,
  UpdateAppearanceInput,
  UpdateLanguageInput,
  UpdateNotificationPreferencesInput,
} from '../domain/settings.types';
import type { ResidentSettingsRepository } from './settings.repository.contract';

const defaultSettings = (userId: string): ResidentSettings => ({
  userId,
  languageCode: SupportedLocale.EnglishIndia,
  appearance: 'system',
  accessibility: {
    textScale: 'default',
    reduceMotion: false,
    highContrast: false,
    simplifiedNavigation: false,
    screenReaderEnhancements: false,
  },
  notifications: {
    emergencyAlerts: true,
    visitorActivity: true,
    complaints: true,
    billing: true,
    notices: true,
    chat: true,
    communityUpdates: true,
  },
  temporal: {
    dateFormat: 'DD_MMM_YYYY',
    timeFormat: 'TWELVE_HOUR',
    displayTimezoneMode: 'DUAL_WHEN_DIFFERENT',
    customTimeZone: null,
    locale: 'en-IN',
  },
});

async function persistPatch(patch: JsonObject, fallbackUserId = 'me'): Promise<ResidentSettings> {
  const remote = await apiClient.put<Partial<ResidentSettings>>('/residents/me/settings', patch);
  return {
    ...defaultSettings(fallbackUserId),
    ...remote,
  };
}

export const settingsApiSource: ResidentSettingsRepository = {
  async getSettings(userId: string): Promise<ResidentSettings> {
    const storedLocale = await readStoredLocale();
    try {
      const remote = await apiClient.get<Partial<ResidentSettings>>('/residents/me/settings');
      return {
        ...defaultSettings(userId),
        ...remote,
        languageCode: remote.languageCode ?? storedLocale ?? SupportedLocale.EnglishIndia,
      };
    } catch {
      const base = defaultSettings(userId);
      return storedLocale ? { ...base, languageCode: storedLocale } : base;
    }
  },

  async updateLanguage(input: UpdateLanguageInput): Promise<ResidentSettings> {
    await writeStoredLocale(input.languageCode);
    return persistPatch({ languageCode: input.languageCode });
  },

  async updateAppearance(input: UpdateAppearanceInput): Promise<ResidentSettings> {
    return persistPatch({ appearance: input.appearance });
  },

  async updateAccessibility(input: UpdateAccessibilityInput): Promise<ResidentSettings> {
    return persistPatch({ accessibility: input.accessibility as JsonObject });
  },

  async updateNotifications(input: UpdateNotificationPreferencesInput): Promise<ResidentSettings> {
    return persistPatch({ notifications: input.notifications as JsonObject });
  },

  async logout(): Promise<void> {
    try {
      await apiClient.post('/auth/logout', {});
    } catch {
      return;
    }
  },
};
