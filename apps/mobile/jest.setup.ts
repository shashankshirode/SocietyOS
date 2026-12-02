import '@testing-library/react-native/dist/matchers/extend-expect';
import type { ReactNode } from 'react';

import { NativeModules } from 'react-native';

(globalThis as { IS_REACT_ACT_ENVIRONMENT?: boolean }).IS_REACT_ACT_ENVIRONMENT = true;

NativeModules.StatusBarManager = {
  setColor: jest.fn(),
  setStyle: jest.fn(),
  setHidden: jest.fn(),
  setNetworkActivityIndicatorVisible: jest.fn(),
  getHeight: jest.fn((cb: any) => cb && cb({ height: 44 })),
  addListener: jest.fn(),
  removeListeners: jest.fn(),
};

jest.mock(
  '@react-native-async-storage/async-storage',
  () => jest.requireActual('@react-native-async-storage/async-storage/jest/async-storage-mock')
);

jest.mock('expo-localization', () => ({
  getLocales: () => [{ languageTag: 'en-IN' }],
}));

jest.mock('react-native-worklets', () => ({
  createWorklet: (fn: any) => fn,
  scheduleOnJS: (fn: any) => fn,
  scheduleOnUI: (fn: any) => fn,
}));

jest.mock('react-native-reanimated', () => {
  const React = require('react');
  const { View, Text, ScrollView, FlatList } = require('react-native');

  const createChainableAnimation = () => {
    const builder: any = {
      duration: () => builder,
      delay: () => builder,
      springify: () => builder,
      damping: () => builder,
      mass: () => builder,
      stiffness: () => builder,
      easing: () => builder,
      withCallback: () => builder,
    };
    return builder;
  };

  return {
    __esModule: true,
    default: {
      View,
      Text,
      ScrollView,
      FlatList,
      call: () => undefined,
      createAnimatedComponent: (c: any) => c,
    },
    View,
    Text,
    ScrollView,
    FlatList,
    useSharedValue: (initial: any) => ({ value: initial }),
    useAnimatedStyle: (fn: any) => fn() || {},
    useAnimatedProps: (fn: any) => fn() || {},
    createAnimatedComponent: (c: any) => c,
    interpolate: (value: number, _input: number[], output: number[]) => output[0] ?? value,
    Extrapolation: { CLAMP: 'clamp', EXTEND: 'extend', IDENTITY: 'identity' },
    useReducedMotion: () => false,
    withTiming: (toValue: any) => toValue,
    withRepeat: (val: any) => val,
    withSequence: (...vals: any[]) => vals[0],
    withDelay: (_d: any, val: any) => val,
    withSpring: (toValue: any) => toValue,
    cancelAnimation: () => {},
    Easing: {
      inOut: () => () => 0,
      in: () => () => 0,
      out: () => () => 0,
      bezier: () => () => 0,
      ease: () => 0,
      linear: () => 0,
    },
    FadeIn: createChainableAnimation(),
    FadeOut: createChainableAnimation(),
    FadeInUp: createChainableAnimation(),
    FadeInDown: createChainableAnimation(),
    FadeInRight: createChainableAnimation(),
    FadeInLeft: createChainableAnimation(),
    FadeOutUp: createChainableAnimation(),
    FadeOutDown: createChainableAnimation(),
    ZoomIn: createChainableAnimation(),
    ZoomOut: createChainableAnimation(),
    SlideInRight: createChainableAnimation(),
    SlideInLeft: createChainableAnimation(),
    SlideOutRight: createChainableAnimation(),
    SlideOutLeft: createChainableAnimation(),
    Layout: createChainableAnimation(),
  };
});

jest.mock('react-native-safe-area-context', () => {
  return {
    SafeAreaProvider: ({ children }: { children: ReactNode }) => children,
    SafeAreaView: ({ children }: { children: ReactNode }) => children,
    useSafeAreaInsets: () => ({ top: 0, right: 0, bottom: 0, left: 0 }),
  };
});

jest.mock('@expo/vector-icons/Ionicons', () => {
  const ReactRuntime = jest.requireActual<typeof import('react')>('react');
  const { Text } = jest.requireActual<typeof import('react-native')>('react-native');

  function MockIonicon({ name, accessibilityLabel }: { name: string; accessibilityLabel?: string }) {
    return ReactRuntime.createElement(Text, { accessibilityLabel: accessibilityLabel ?? name }, '');
  }

  MockIonicon.glyphMap = {};
  return {
    __esModule: true,
    default: MockIonicon,
  };
});

jest.mock('@react-navigation/native', () => {
  const actualNav = jest.requireActual('@react-navigation/native');
  return {
    ...actualNav,
    useNavigation: () => ({
      navigate: jest.fn(),
      goBack: jest.fn(),
      setOptions: jest.fn(),
    }),
    useRoute: () => ({
      params: {},
    }),
  };
});

jest.mock('expo-secure-store', () => {
  const store = new Map<string, string>();
  return {
    setItemAsync: jest.fn(async (key: string, value: string) => {
      store.set(key, value);
    }),
    getItemAsync: jest.fn(async (key: string) => {
      return store.get(key) ?? null;
    }),
    deleteItemAsync: jest.fn(async (key: string) => {
      store.delete(key);
    }),
    isAvailableAsync: jest.fn(async () => true),
  };
});

jest.mock('expo-linear-gradient', () => {
  const ReactRuntime = jest.requireActual<typeof import('react')>('react');
  const { View } = jest.requireActual<typeof import('react-native')>('react-native');
  return {
    LinearGradient: ({ children, style, ...rest }: any) =>
      ReactRuntime.createElement(View, { style, ...rest }, children),
  };
});

jest.mock('expo-blur', () => {
  const ReactRuntime = jest.requireActual<typeof import('react')>('react');
  const { View } = jest.requireActual<typeof import('react-native')>('react-native');
  return {
    BlurView: ({ children, style, ...rest }: any) =>
      ReactRuntime.createElement(View, { style, ...rest }, children),
  };
});

jest.mock('expo-haptics', () => ({
  ImpactFeedbackStyle: { Light: 'light', Medium: 'medium', Heavy: 'heavy' },
  NotificationFeedbackType: { Success: 'success', Warning: 'warning', Error: 'error' },
  impactAsync: jest.fn(async () => undefined),
  notificationAsync: jest.fn(async () => undefined),
  selectionAsync: jest.fn(async () => undefined),
}));

jest.mock('expo-font', () => ({
  useFonts: () => [true, null],
  loadAsync: jest.fn(async () => undefined),
  isLoaded: () => true,
}));

jest.mock('expo-splash-screen', () => ({
  preventAutoHideAsync: jest.fn(async () => true),
  hideAsync: jest.fn(async () => true),
}));

jest.mock('react-native-gesture-handler', () => {
  const ReactRuntime = jest.requireActual<typeof import('react')>('react');
  const { View } = jest.requireActual<typeof import('react-native')>('react-native');
  const createGesture = () => {
    const chain: any = {
      onBegin: () => chain,
      onStart: () => chain,
      onUpdate: () => chain,
      onEnd: () => chain,
      onFinalize: () => chain,
      minDistance: () => chain,
      enabled: () => chain,
      activeOffsetY: () => chain,
      failOffsetX: () => chain,
    };
    return chain;
  };
  return {
    GestureHandlerRootView: ({ children, style }: any) =>
      ReactRuntime.createElement(View, { style }, children),
    GestureDetector: ({ children }: any) => children,
    Gesture: {
      Pan: createGesture,
      Tap: createGesture,
      LongPress: createGesture,
      Simultaneous: (..._g: any[]) => createGesture(),
    },
  };
});

jest.mock('react-native-svg', () => {
  const ReactRuntime = jest.requireActual<typeof import('react')>('react');
  const { View } = jest.requireActual<typeof import('react-native')>('react-native');
  const mockSvg = (name: string) => {
    const Comp = ({ children, ...rest }: any) =>
      ReactRuntime.createElement(View, { accessibilityLabel: name, ...rest }, children);
    Comp.displayName = name;
    return Comp;
  };
  const Svg = mockSvg('Svg');
  return {
    __esModule: true,
    default: Svg,
    Svg,
    Circle: mockSvg('Circle'),
    Rect: mockSvg('Rect'),
    Path: mockSvg('Path'),
    Line: mockSvg('Line'),
    Polyline: mockSvg('Polyline'),
    Polygon: mockSvg('Polygon'),
    G: mockSvg('G'),
    Defs: mockSvg('Defs'),
    LinearGradient: mockSvg('SvgLinearGradient'),
    Stop: mockSvg('Stop'),
    Text: mockSvg('SvgText'),
  };
});

jest.mock('react-native-qrcode-svg', () => {
  const ReactRuntime = jest.requireActual<typeof import('react')>('react');
  const { View, Text } = jest.requireActual<typeof import('react-native')>('react-native');
  return {
    __esModule: true,
    default: ({ value }: any) =>
      ReactRuntime.createElement(
        View,
        { testID: 'qr-code-svg' },
        ReactRuntime.createElement(Text, null, String(value ?? '')),
      ),
  };
});
