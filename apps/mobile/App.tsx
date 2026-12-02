import { useEffect } from 'react';
import { StyleSheet } from 'react-native';
import { GestureHandlerRootView } from 'react-native-gesture-handler';
import { SafeAreaProvider } from 'react-native-safe-area-context';
import { useFonts } from 'expo-font';
import * as SplashScreen from 'expo-splash-screen';
import { RootNavigator } from './src/app/navigation/RootNavigator';
import { ThemeProvider } from './src/shared/theme';
import { KeyboardExperienceProvider } from './src/modules/resident/experience/KeyboardExperienceContext';
import { MockStoreProvider } from './src/core/mockStore/mockStoreProvider';
import { ResidentHomeContextProvider } from './src/modules/resident/homeContext';
import { ModalProvider } from './src/ui/modal';
import { ToastProvider } from './src/ui/feedback/ToastProvider';
import { LanguageProvider } from './src/shared/localization';
import { ExperienceRuntimeProvider } from './src/core/experience';
import { SocietyShimmerProvider } from './src/ui/loading';
import { AuthProvider } from './src/core/auth/AuthProvider';
import { AppErrorBoundary } from './src/shared/components/ErrorBoundary';

void SplashScreen.preventAutoHideAsync().catch(() => {});

export default function App() {
  const [fontsLoaded, fontError] = useFonts({
    'Inter-Regular': require('./assets/fonts/Inter-Regular.otf'),
    'Inter-Medium': require('./assets/fonts/Inter-Medium.otf'),
    'Inter-SemiBold': require('./assets/fonts/Inter-SemiBold.otf'),
    'Inter-Bold': require('./assets/fonts/Inter-Bold.otf'),
    'Inter-ExtraBold': require('./assets/fonts/Inter-ExtraBold.otf'),
    'CormorantGaramond-Regular': require('./assets/fonts/CormorantGaramond-Regular.ttf'),
    'CormorantGaramond-SemiBold': require('./assets/fonts/CormorantGaramond-SemiBold.ttf'),
    'CormorantGaramond-Bold': require('./assets/fonts/CormorantGaramond-Bold.ttf'),
    'CormorantGaramond-Italic': require('./assets/fonts/CormorantGaramond-Italic.ttf'),
  });

  useEffect(() => {
    if (fontsLoaded || fontError) {
      void SplashScreen.hideAsync().catch(() => {});
    }
  }, [fontsLoaded, fontError]);

  return (
    <GestureHandlerRootView style={styles.root}>
      <AppErrorBoundary>
        <SafeAreaProvider>
          <LanguageProvider>
            <ExperienceRuntimeProvider>
              <MockStoreProvider>
                <ResidentHomeContextProvider>
                  <AuthProvider>
                    <ThemeProvider>
                      <KeyboardExperienceProvider>
                        <ModalProvider>
                          <ToastProvider>
                            <SocietyShimmerProvider>
                              <RootNavigator />
                            </SocietyShimmerProvider>
                          </ToastProvider>
                        </ModalProvider>
                      </KeyboardExperienceProvider>
                    </ThemeProvider>
                  </AuthProvider>
                </ResidentHomeContextProvider>
              </MockStoreProvider>
            </ExperienceRuntimeProvider>
          </LanguageProvider>
        </SafeAreaProvider>
      </AppErrorBoundary>
    </GestureHandlerRootView>
  );
}

const styles = StyleSheet.create({
  root: {
    flex: 1,
  },
});
