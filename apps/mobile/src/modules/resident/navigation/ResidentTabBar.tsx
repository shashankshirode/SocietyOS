import React, { useEffect, useMemo, useState } from 'react';
import { View, Pressable, Platform, useWindowDimensions } from 'react-native';
import { useSafeAreaInsets } from 'react-native-safe-area-context';
import Ionicons from '@expo/vector-icons/Ionicons';
import { BlurView } from 'expo-blur';
import Animated, {
  useAnimatedStyle,
  useSharedValue,
  withSpring,
  withTiming,
} from 'react-native-reanimated';
import type { BottomTabBarProps } from '@react-navigation/bottom-tabs';
import { useResidentTabVisibility } from './useResidentTabVisibility';
import { useAppTheme } from '../../../shared/theme/useAppTheme';
import { HapticFeedback } from '../../../shared/utils/haptics';
import { SafeText } from '../../../shared/components/SafeText';
import { useReducedMotion } from '../../../shared/motion/useReducedMotion';
import { createBottomStyle, createColorStyle, createDockHorizontalStyle, createResidentTabBarStyles } from './styles/ResidentTabBar.styles';
import type { AppTheme } from '../../../shared/theme';
import { isResidentPrimaryTabRoute, residentTabIcons } from './residentPrimaryNavigation';
import { IdentityCenterHost } from '../experience/IdentityCenterHost';
import { useKeyboardExperience } from '../experience/KeyboardExperienceContext';
import { SocietyActionHub } from '../../../shared/components/SocietyActionHub';

function TabBarItem({
  route,
  label,
  isFocused,
  onPress,
  onLongPress,
  inactiveColor,
  badge,
  theme,
}: {
  route: string;
  label: string;
  isFocused: boolean;
  onPress: () => void;
  onLongPress: () => void;
  inactiveColor: string;
  badge?: number;
  theme: AppTheme;
}) {
  const reducedMotion = useReducedMotion();
  const scale = useSharedValue(1);
  const iconConfig = isResidentPrimaryTabRoute(route) ? residentTabIcons[route] : residentTabIcons.HomeTab;
  const iconName = isFocused ? iconConfig.filled : iconConfig.outline;
  const styles = useMemo(() => createResidentTabBarStyles(theme), [theme]);
  const activeColor = '#10201D';
  const color = isFocused ? activeColor : inactiveColor;
  const displayLabel = route === 'HomeTab' ? 'Home' : route === 'ActivityTab' ? 'Updates' : route === 'CommunityTab' ? 'Community' : 'You';

  const animatedIconStyle = useAnimatedStyle(() => ({
    transform: [{ scale: scale.value }],
  }));

  useEffect(() => {
    if (!reducedMotion) {
      scale.value = withSpring(isFocused ? 1.06 : 1, { damping: 14, stiffness: 180 });
    }
  }, [isFocused, reducedMotion, scale]);

  const handlePressIn = () => {
    HapticFeedback.light();
    if (!reducedMotion) {
      scale.value = withTiming(theme.motion.scale.active, { duration: theme.navigation.motionDuration });
    }
  };

  const handlePressOut = () => {
    if (!reducedMotion) {
      scale.value = withSpring(isFocused ? 1.06 : 1, { damping: 14, stiffness: 180 });
    }
  };

  return (
    <Pressable
      onPress={onPress}
      onLongPress={onLongPress}
      onPressIn={handlePressIn}
      onPressOut={handlePressOut}
      accessibilityRole="tab"
      accessibilityState={{ selected: isFocused }}
      accessibilityLabel={label}
      style={[styles.tabItem, isFocused && styles.tabItemActive]}
    >
      <Animated.View style={animatedIconStyle}>
        <View style={styles.iconWrap}>
          <Ionicons
            name={iconName as keyof typeof Ionicons.glyphMap}
            size={22}
            color={color}
          />
          {badge !== undefined && badge > 0 && (
            <View style={styles.badge}>
              <SafeText variant="tiny" style={styles.badgeText}>
                {badge > 99 ? '99+' : badge}
              </SafeText>
            </View>
          )}
          {isFocused && route === 'HomeTab' && (
            <View style={styles.activeDot} />
          )}
        </View>
      </Animated.View>
      <SafeText
        variant="tiny"
        style={[styles.label, createColorStyle(color)]}
        numberOfLines={1}
      >
        {displayLabel}
      </SafeText>
    </Pressable>
  );
}

export function SocietyNavigationDock(props: BottomTabBarProps) {
  const hideTabBar = useResidentTabVisibility(props.state);
  const activeRoute = props.state.routes[props.state.index];
  const insets = useSafeAreaInsets();
  const { width: screenWidth } = useWindowDimensions();
  const theme = useAppTheme();
  const { colors } = theme;
  const styles = useMemo(() => createResidentTabBarStyles(theme), [theme]);
  const reducedMotion = useReducedMotion();
  const keyboard = useKeyboardExperience();
  const [actionHubVisible, setActionHubVisible] = useState(false);

  const handleActionHubSelect = (actionId: string) => {
    switch (actionId) {
      case 'add-visitor':
        props.navigation.navigate('VisitorTab', { screen: 'CreateVisitor' });
        break;
      case 'raise-complaint':
        props.navigation.navigate('ComplaintTab', { screen: 'CreateComplaint' });
        break;
      case 'book-facility':
        props.navigation.navigate('FacilityStack', { screen: 'FacilityList' });
        break;
      case 'pay-maintenance':
        props.navigation.navigate('BillTab', { screen: 'BillList' });
        break;
      case 'emergency-sos':
        props.navigation.navigate('EmergencySos');
        break;
      default:
        break;
    }
  };

  if (hideTabBar || keyboard.isOpen || !activeRoute) {
    return <IdentityCenterHost navigation={props.navigation} />;
  }

  const { state, descriptors, navigation } = props;
  const bottomOffset = Platform.OS === 'android' ? Math.max(insets.bottom, 8) : insets.bottom;

  return (<>
    <IdentityCenterHost navigation={navigation} />
    <BlurView
      intensity={theme.dark ? 32 : 46}
      tint={theme.dark ? 'dark' : 'light'}
      style={[
        styles.container,
        createDockHorizontalStyle(screenWidth, theme.navigation.capsuleInset, theme.navigation.tabletMaxWidth),
        createBottomStyle(bottomOffset + theme.navigation.dockBottomGap),
      ]}
    >
      {state.routes.map((route, index) => {
        if (!isResidentPrimaryTabRoute(route.name)) return null;
        const descriptor = descriptors[route.key];
        if (!descriptor) return null;
        const { options } = descriptor;
        const label = typeof options.tabBarLabel === 'string'
          ? options.tabBarLabel
          : typeof options.title === 'string'
            ? options.title
            : route.name;
        const isFocused = state.index === index;
        const rawBadge = options.tabBarBadge;
        const badge = typeof rawBadge === 'number' ? rawBadge : undefined;

        const onPress = () => {
          const event = navigation.emit({
            type: 'tabPress',
            target: route.key,
            canPreventDefault: true,
          });

          if (!isFocused && !event.defaultPrevented) {
            navigation.navigate(route.name);
          }
        };

        const onLongPress = () => {
          navigation.emit({
            type: 'tabLongPress',
            target: route.key,
          });
        };

        const tabItemElement = (
          <TabBarItem
            key={route.key}
            route={route.name}
            label={label}
            isFocused={isFocused}
            onPress={onPress}
            onLongPress={onLongPress}
            inactiveColor={colors.tabBarInactive}
            theme={theme}
            {...(badge !== undefined ? { badge } : {})}
          />
        );

        if (route.name === 'ActivityTab') {
          const centerIconColor = theme.dark ? '#FFFFFF' : '#171C18';
          return (
            <React.Fragment key={route.key}>
              {tabItemElement}
              <Pressable
                key="center-actions-btn"
                style={styles.centerActionItem}
                accessibilityRole="button"
                accessibilityLabel="Actions"
                onPress={() => {
                  HapticFeedback.medium();
                  setActionHubVisible(true);
                }}
              >
                <View style={styles.centerActionButton}>
                  <Ionicons name="sparkles" size={20} color={centerIconColor} />
                </View>
                <SafeText style={styles.centerActionLabel}>Actions</SafeText>
              </Pressable>
            </React.Fragment>
          );
        }

        return tabItemElement;
      })}
    </BlurView>
    <SocietyActionHub
      visible={actionHubVisible}
      onClose={() => setActionHubVisible(false)}
      onActionSelect={handleActionHubSelect}
    />
  </>);
}

export const ResidentTabBar = SocietyNavigationDock;

export default ResidentTabBar;
