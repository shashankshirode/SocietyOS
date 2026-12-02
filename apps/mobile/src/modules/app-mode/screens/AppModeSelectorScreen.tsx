import Animated, { FadeInDown, FadeInUp } from "react-native-reanimated";
import { useNavigation } from "@react-navigation/native";
import type { NativeStackNavigationProp } from "@react-navigation/native-stack";
import { LinearGradient } from "expo-linear-gradient";
import Ionicons from "@expo/vector-icons/Ionicons";
import { useAppTheme } from "../../../shared/theme/useAppTheme";
import { HapticFeedback } from "../../../shared/utils/haptics";
import { AppToast } from "../../../ui/feedback/ToastProvider";
import { useAuthSession } from "../../../core/auth/useAuthSession";
import { runtimePolicy } from "../../../core/config/runtimePolicy";
import { apiClient } from "../../../core/api/apiClient";
import { setCurrentSession } from "../../../core/auth/sessionStore";
import type { AuthSession } from "../../../core/auth/authSession.types";
import type {
  AppModeStackParamList,
  RootStackParamList,
} from "../../../app/navigation/navigation.types";
import { ScreenScaffold } from "../../../shared/layout/ScreenScaffold";
import { Stack } from "../../../shared/layout/Stack";
import { Box } from "../../../shared/layout/Box";
import { AppText } from "../../../shared/components/AppText";
import { AppCard } from "../../../shared/cards/AppCard";
import { AppIconBubble } from "../../../shared/icons/AppIconBubble";
import { ResponsiveGrid } from "../../../shared/layout/ResponsiveGrid";
import type { AppIconName } from "../../../shared/icons/icon.types";
import {
  styles,
  createAppTextColorStyle,
  createAppTextColorStyle2,
  createAppTextColorStyle3,
  createAppTextColorStyle4,
  createAppTextColorStyle5,
  createRolePillContainerStyle,
} from "../styles/screens/AppModeSelectorScreen.styles";
import { useMessages as useGeneratedUiMessages } from "../../../messages/useMessages";

const ROUTE_TO_ROLE: Record<string, string> = {
  ResidentApp: "RESIDENT_OWNER",
  GuardApp: "SECURITY_GUARD",
  FacilityManagerApp: "FACILITY_MANAGER",
  SocietyAdminApp: "SOCIETY_ADMIN",
  TreasurerApp: "TREASURER",
  SuperAdminApp: "SUPER_ADMIN",
  HardwareApp: "SOCIETY_ADMIN",
};

export function AppModeSelectorScreen() {
  const generatedMessages = useGeneratedUiMessages();
  const localizedUiText = generatedMessages.uiLiterals;
  const roleSelector = generatedMessages.roleSelector;
  const { colors } = useAppTheme();
  const { session, startMockSessionForRoute } = useAuthSession();
  const navigation =
    useNavigation<NativeStackNavigationProp<AppModeStackParamList>>();

  const handleSelectMode = async (mode: keyof RootStackParamList) => {
    HapticFeedback.medium();
    if (runtimePolicy.isApiMode() || runtimePolicy.isProduction()) {
      if (session && !session.isMockSession) {
        try {
          const res = await apiClient.post<{
            success: boolean;
            session?: AuthSession;
          }>("/auth/switch-context", {
            role: ROUTE_TO_ROLE[String(mode)] ?? "RESIDENT_OWNER",
          });
          if (res.session) {
            await setCurrentSession(res.session);
          }
        } catch {
          await startMockSessionForRoute(mode);
        }
      } else {
        await startMockSessionForRoute(mode);
      }
    } else if (mode !== "ResidentApp") {
      await startMockSessionForRoute(mode);
    }

    AppToast.show({
      title: `Opening ${String(mode).replace('App', ' Workspace')}`,
      tone: "info",
      durationMs: 1800,
    });
    navigation
      .getParent<NativeStackNavigationProp<RootStackParamList>>()
      ?.reset({
        index: 0,
        routes: [{ name: mode }],
      });
  };

  const modes: {
    name: keyof RootStackParamList;
    title: string;
    description: string;
    icon: AppIconName;
    color: string;
    bgColor: string;
  }[] = [
    {
      name: "ResidentApp",
      title: String(localizedUiText.m_1c027aeecfa8),
      description: String(localizedUiText.m_495e13ae2b3d),
      icon: "home",
      color: colors.primary,
      bgColor: colors.primarySoft,
    },
    {
      name: "GuardApp",
      title: String(localizedUiText.m_02ab0a462c44),
      description: String(localizedUiText.m_bc3b7a8cd0d8),
      icon: "guard",
      color: colors.guard || "#0F766E",
      bgColor: `${colors.guard || "#0F766E"}15`,
    },
    {
      name: "FacilityManagerApp",
      title: String(localizedUiText.m_4a8d62d44425),
      description: String(localizedUiText.m_09b2d5d95f7d),
      icon: "facility",
      color: colors.facility || "#2563EB",
      bgColor: `${colors.facility || "#2563EB"}15`,
    },
    {
      name: "SocietyAdminApp",
      title: String(localizedUiText.m_9afa86a9b9b7),
      description: String(localizedUiText.m_272a8fb26ed0),
      icon: "admin",
      color: colors.admin || "#7C3AED",
      bgColor: `${colors.admin || "#7C3AED"}15`,
    },
    {
      name: "TreasurerApp",
      title: String(localizedUiText.m_2b1738725852),
      description: String(localizedUiText.m_6314a1858307),
      icon: "treasurer",
      color: colors.treasurer || "#B45309",
      bgColor: `${colors.treasurer || "#B45309"}15`,
    },
    {
      name: "HardwareApp",
      title: roleSelector.hardwareTitle,
      description: roleSelector.hardwareDesc,
      icon: "settings",
      color: "#0284C7",
      bgColor: "#0284C715",
    },
    {
      name: "SuperAdminApp",
      title: roleSelector.superAdminTitle,
      description: roleSelector.superAdminDesc,
      icon: "audit",
      color: "#BE123C",
      bgColor: "#BE123C15",
    },
  ];

  return (
    <ScreenScaffold scroll edges={["top", "bottom"]} style={styles.container}>
      <Stack gap="xl">
        <Animated.View entering={FadeInUp.duration(500)} style={styles.header}>
          <AppText
            variant="displayMedium"
            style={[
              styles.brandTitle,
              createAppTextColorStyle2(colors.primary),
            ]}
          >
            {localizedUiText.m_3b9e6a63dc72}
          </AppText>
          <AppText
            variant="screenSubtitle"
            style={createAppTextColorStyle(colors.textSecondary)}
          >
            {localizedUiText.m_8cc873d5ca4c}
          </AppText>
        </Animated.View>

        <Animated.View entering={FadeInDown.delay(100).duration(500)}>
          <ResponsiveGrid columnsPhone={1} columnsTablet={2} gap={16}>
            {modes.map((mode, idx) => (
              <Animated.View
                key={mode.name}
                entering={FadeInDown.delay(80 + idx * 55).springify()}
              >
                <AppCard
                  pressable
                  onPress={() => handleSelectMode(mode.name)}
                  style={styles.modeCard}
                >
                  <LinearGradient
                    colors={[mode.color, `${mode.color}66`]}
                    start={{ x: 0, y: 0 }}
                    end={{ x: 1, y: 0 }}
                    style={styles.accentRibbon}
                  />
                  <Box alignItems="center" style={styles.boxWidth}>
                    <AppIconBubble
                      name={mode.icon}
                      size={60}
                      iconSize={28}
                      color={mode.color}
                      backgroundColor={mode.bgColor}
                    />
                    <AppText
                      variant="sectionTitle"
                      style={[
                        styles.modeTitle,
                        createAppTextColorStyle3(colors.textPrimary),
                      ]}
                    >
                      {mode.title}
                    </AppText>
                    <AppText
                      variant="bodySmall"
                      style={[
                        styles.modeDesc,
                        createAppTextColorStyle4(colors.textSecondary),
                      ]}
                    >
                      {mode.description}
                    </AppText>
                    <Box style={[styles.rolePillRow, createRolePillContainerStyle(mode.bgColor)]}>
                      <AppText style={[styles.rolePillText, createAppTextColorStyle4(mode.color)]}>
                        Launch Workspace
                      </AppText>
                      <Ionicons name="arrow-forward" size={13} color={mode.color} />
                    </Box>
                  </Box>
                </AppCard>
              </Animated.View>
            ))}
          </ResponsiveGrid>
        </Animated.View>

        <Animated.View
          entering={FadeInDown.delay(200).duration(500)}
          style={styles.footer}
        >
          <AppText
            variant="caption"
            style={[
              styles.footerText,
              createAppTextColorStyle5(colors.textMuted),
            ]}
          >
            {localizedUiText.m_fe6a819a8ef4}
          </AppText>
        </Animated.View>
      </Stack>
    </ScreenScaffold>
  );
}
