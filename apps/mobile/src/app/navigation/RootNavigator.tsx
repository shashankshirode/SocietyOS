import React, { useEffect, useRef } from 'react';
import { NavigationContainer, DefaultTheme } from '@react-navigation/native';
import { createNativeStackNavigator } from '@react-navigation/native-stack';
import { StatusBar } from 'expo-status-bar';
import { useAppTheme } from '../../shared/theme';
import { useAuthSession } from '../../core/auth/useAuthSession';
import { AppModeNavigator } from './AppModeNavigator';
import { ResidentEntryNavigator } from '../../modules/resident/auth/ResidentEntryNavigator';
import { GuardNavigator } from './GuardNavigator';
import { FacilityNavigator } from './FacilityNavigator';
import { SuperAdminStack } from './SuperAdminStack';
import { HardwareIntegrationStack } from './HardwareIntegrationStack';
import { AdminNavigator } from './AdminNavigator';
import { TreasurerNavigator } from './TreasurerNavigator';
import { rootNavigationRef } from './rootNavigationRef';
import type { RootStackParamList } from './navigation.types';

export { rootNavigationRef };
const Stack = createNativeStackNavigator<RootStackParamList>();

function resolveTargetAppRoute(role?: string | null): keyof RootStackParamList {
  if (!role) return 'ResidentApp';
  switch (role) {
    case 'SECURITY_GUARD':
    case 'SECURITY_SUPERVISOR':
      return 'GuardApp';
    case 'FACILITY_MANAGER':
    case 'STAFF':
      return 'FacilityManagerApp';
    case 'SOCIETY_ADMIN':
    case 'SECRETARY':
    case 'CHAIRPERSON':
      return 'SocietyAdminApp';
    case 'TREASURER':
    case 'AUDITOR':
      return 'TreasurerApp';
    case 'SUPER_ADMIN':
      return 'SuperAdminApp';
    default:
      return 'ResidentApp';
  }
}

export function RootNavigator() {
  const { colors, dark } = useAppTheme();
  const { session } = useAuthSession();
  const lastRoleRef = useRef<string | null>(null);

  useEffect(() => {
    const role = session?.role ?? null;
    if (!role || lastRoleRef.current === role) {
      if (!role) lastRoleRef.current = null;
      return;
    }
    lastRoleRef.current = role;
    const targetRoute = resolveTargetAppRoute(role);
    if (targetRoute !== 'ResidentApp' && rootNavigationRef.isReady()) {
      rootNavigationRef.reset({
        index: 0,
        routes: [{ name: targetRoute }],
      });
    }
  }, [session?.role]);

  const navTheme = {
    ...DefaultTheme,
    dark,
    colors: {
      ...DefaultTheme.colors,
      primary: colors.primary,
      background: colors.background,
      card: colors.card,
      text: colors.textPrimary,
      border: colors.border,
      notification: colors.danger,
    },
  };

  return (
    <NavigationContainer ref={rootNavigationRef} theme={navTheme}>
      <StatusBar style={colors.statusBarStyle === 'light-content' ? 'light' : 'dark'} />
      <Stack.Navigator
        initialRouteName="ResidentApp"
        screenOptions={{
          headerShown: false,
          animation: 'fade_from_bottom',
          animationDuration: 260,
        }}
      >
        <Stack.Screen name="AppModeSelector" component={AppModeNavigator} />
        <Stack.Screen name="ResidentApp" component={ResidentEntryNavigator} />
        <Stack.Screen name="GuardApp" component={GuardNavigator} />
        <Stack.Screen name="FacilityManagerApp" component={FacilityNavigator} />
        <Stack.Screen name="SuperAdminApp" component={SuperAdminStack} />
        <Stack.Screen name="HardwareApp" component={HardwareIntegrationStack} />
        <Stack.Screen name="SocietyAdminApp" component={AdminNavigator} />
        <Stack.Screen name="TreasurerApp" component={TreasurerNavigator} />
      </Stack.Navigator>
    </NavigationContainer>
  );
}
