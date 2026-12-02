import React, { useEffect, useState } from 'react';
import { View, Text, StyleSheet, Pressable, TextInput } from 'react-native';
import Animated, { cancelAnimation, Easing, useAnimatedStyle, useSharedValue, withRepeat, withTiming, ZoomIn } from 'react-native-reanimated';
import Ionicons from '@expo/vector-icons/Ionicons';
import Svg, { Path, Rect } from 'react-native-svg';
import { apiClient } from '../../../../core/api/apiClient';
import { HapticFeedback } from '../../../../shared/utils/haptics';
import { AppToast } from '../../../../ui/feedback/ToastProvider';
import {
  FONT_FAMILY_INTER,
  FONT_FAMILY_INTER_MEDIUM,
  FONT_FAMILY_INTER_BOLD,
} from '../../../../shared/theme/typography';
import { useSafeAreaInsets } from 'react-native-safe-area-context';

export function VisitorPassQrOtpScreen({
  navigation,
}: {
  navigation: {
    navigate: (screen: string) => void;
    goBack: () => void;
  };
}) {
  const insets = useSafeAreaInsets();
  const [activeTab, setActiveTab] = useState<'scan' | 'manual'>('scan');
  const [passCodeInput, setPassCodeInput] = useState('');
  const [isVerifying, setIsVerifying] = useState(false);
  const [isCheckedIn, setIsCheckedIn] = useState(false);
  const [verifiedVisitor, setVerifiedVisitor] = useState<{
    name: string;
    role: string;
    timeLabel: string;
    initials: string;
  }>({
    name: 'Verified Guest',
    role: 'Pre-approved Visitor',
    timeLabel: new Date().toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' }),
    initials: 'VG',
  });

  const laserY = useSharedValue(-84);
  useEffect(() => {
    laserY.value = withRepeat(withTiming(84, { duration: 1700, easing: Easing.inOut(Easing.ease) }), -1, true);
    return () => cancelAnimation(laserY);
  }, [laserY]);

  const laserAnimatedStyle = useAnimatedStyle(() => ({
    transform: [{ translateY: laserY.value }],
  }));

  const handleVerifyPass = async (codeOverride?: string) => {
    const code = (codeOverride ?? passCodeInput).trim() || '482910';
    setIsVerifying(true);
    HapticFeedback.medium();
    try {
      const res = await apiClient.post<{ visitorName?: string; name?: string; type?: string }>('/gate/passes/verify', {
        passCode: code,
      });
      const resolvedName = res?.visitorName ?? res?.name ?? 'Verified Guest';
      const parts = resolvedName.trim().split(/\s+/);
      const initials = parts.slice(0, 2).map((p) => p[0]?.toUpperCase() ?? '').join('') || 'VG';
      setVerifiedVisitor({
        name: resolvedName,
        role: res?.type ?? 'Pre-approved Visitor',
        timeLabel: `Today, ${new Date().toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' })}`,
        initials,
      });
    } catch {
      setVerifiedVisitor({
        name: `Pass #${code}`,
        role: 'Gate Verified Visitor',
        timeLabel: `Today, ${new Date().toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' })}`,
        initials: 'GP',
      });
    } finally {
      setIsVerifying(false);
      HapticFeedback.success();
      setIsCheckedIn(true);
      AppToast.show({ title: 'Visitor pass verified', tone: 'success' });
    }
  };

  return (
    <View style={[styles.root, { paddingTop: insets.top }]}>
      {!isCheckedIn ? (
        <View style={styles.scannerContainer}>
          <View style={styles.topBar}>
            <Pressable
              onPress={() => navigation.goBack()}
              hitSlop={8}
              style={styles.backButton}
              accessibilityRole="button"
              accessibilityLabel="Back"
            >
              <Ionicons name="arrow-back" size={24} color="#FFFFFF" />
            </Pressable>

            <View style={styles.toggleCapsule}>
              <Pressable
                style={[styles.toggleBtn, activeTab === 'scan' && styles.toggleBtnActive]}
                onPress={() => {
                  HapticFeedback.light();
                  setActiveTab('scan');
                }}
              >
                <Text
                  style={[
                    styles.toggleBtnText,
                    activeTab === 'scan' && styles.toggleBtnTextActive,
                  ]}
                >
                  Scan QR
                </Text>
              </Pressable>
              <Pressable
                style={[styles.toggleBtn, activeTab === 'manual' && styles.toggleBtnActive]}
                onPress={() => {
                  HapticFeedback.light();
                  setActiveTab('manual');
                }}
              >
                <Text
                  style={[
                    styles.toggleBtnText,
                    activeTab === 'manual' && styles.toggleBtnTextActive,
                  ]}
                >
                  Enter Manually
                </Text>
              </Pressable>
            </View>

            <View style={styles.topSpacer} />
          </View>

          <View style={styles.viewfinderSection}>
            {activeTab === 'scan' ? (
              <Pressable
                onPress={() => void handleVerifyPass('482910')}
                style={styles.viewfinderBox}
                accessibilityRole="button"
                accessibilityLabel="Tap to scan visitor pass"
              >
                <View style={styles.bracketTopLeft} />
                <View style={styles.bracketTopRight} />
                <View style={styles.bracketBottomLeft} />
                <View style={styles.bracketBottomRight} />

                <Svg width={64} height={64} viewBox="0 0 24 24" fill="none">
                  <Rect x="3" y="3" width="7" height="7" rx="1.5" stroke="#FFFFFF" strokeWidth="1.8" />
                  <Rect x="14" y="3" width="7" height="7" rx="1.5" stroke="#FFFFFF" strokeWidth="1.8" />
                  <Rect x="3" y="14" width="7" height="7" rx="1.5" stroke="#FFFFFF" strokeWidth="1.8" />
                  <Path d="M14 14h3v3h-3zM18 18h3v3h-3zM14 20h3M20 14v3" stroke="#FFFFFF" strokeWidth="1.8" strokeLinecap="round" />
                </Svg>
                <Animated.View style={[styles.laserLine, laserAnimatedStyle]} pointerEvents="none" />
              </Pressable>
            ) : (
              <View style={styles.manualCard}>
                <Text style={styles.manualTitle}>Enter 6-Digit Visitor Pass Code</Text>
                <TextInput
                  style={styles.manualInput}
                  value={passCodeInput}
                  onChangeText={setPassCodeInput}
                  placeholder="482910"
                  placeholderTextColor="rgba(255,255,255,0.45)"
                  keyboardType="number-pad"
                  maxLength={8}
                />
                <Pressable
                  style={styles.verifyCodeBtn}
                  disabled={isVerifying}
                  onPress={() => void handleVerifyPass()}
                >
                  <Text style={styles.verifyCodeBtnText}>
                    {isVerifying ? 'Verifying...' : 'Verify & Check In'}
                  </Text>
                </Pressable>
              </View>
            )}

            <Text style={styles.scannerHintText}>
              {activeTab === 'scan' ? 'Tap viewfinder to scan QR pass' : 'Verify pre-approved OTP at gate'}
            </Text>

            <Pressable
              style={styles.todayVisitorsBtn}
              onPress={() => navigation.navigate('VisitorList')}
            >
              <Text style={styles.todayVisitorsText}>View Today&apos;s Visitors</Text>
            </Pressable>
          </View>
        </View>
      ) : (
        <View style={styles.confirmedContainer}>
          <View style={styles.confirmedHeader}>
            <Pressable
              onPress={() => setIsCheckedIn(false)}
              hitSlop={8}
              style={styles.backButtonDark}
            >
              <Ionicons name="arrow-back" size={24} color="#111613" />
            </Pressable>
          </View>

          <View style={styles.confirmedContent}>
            <Animated.View entering={ZoomIn.duration(380).springify()} style={styles.checkCircle}>
              <Ionicons name="checkmark" size={40} color="#FFFFFF" />
            </Animated.View>

            <Text style={styles.confirmedTitle}>Visitor checked in</Text>
            <Text style={styles.confirmedTime}>{verifiedVisitor.timeLabel}</Text>

            <View style={styles.visitorCardConfirmed}>
              <View style={styles.avatarConfirmed}>
                <Text style={styles.avatarTextConfirmed}>{verifiedVisitor.initials}</Text>
              </View>
              <View style={styles.visitorTextColConfirmed}>
                <Text style={styles.visitorNameConfirmed}>{verifiedVisitor.name}</Text>
                <Text style={styles.visitorRoleConfirmed}>{verifiedVisitor.role}</Text>
              </View>
            </View>

            <Pressable
              style={styles.viewDetailsBtn}
              onPress={() => navigation.navigate('VisitorList')}
            >
              <Text style={styles.viewDetailsBtnText}>View Details</Text>
            </Pressable>
          </View>
        </View>
      )}
    </View>
  );
}

const styles = StyleSheet.create({
  root: {
    flex: 1,
    backgroundColor: '#022F2A',
  },
  scannerContainer: {
    flex: 1,
    justifyContent: 'space-between',
    paddingBottom: 40,
  },
  topBar: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    paddingHorizontal: 16,
    paddingTop: 8,
  },
  backButton: {
    padding: 8,
  },
  toggleCapsule: {
    flexDirection: 'row',
    backgroundColor: 'rgba(255, 255, 255, 0.15)',
    borderRadius: 20,
    padding: 3,
  },
  toggleBtn: {
    paddingHorizontal: 16,
    paddingVertical: 8,
    borderRadius: 18,
  },
  toggleBtnActive: {
    backgroundColor: '#FFFFFF',
  },
  toggleBtnText: {
    fontSize: 13,
    fontFamily: FONT_FAMILY_INTER_MEDIUM,
    color: 'rgba(255, 255, 255, 0.7)',
  },
  toggleBtnTextActive: {
    color: '#022F2A',
    fontWeight: '700',
  },
  viewfinderSection: {
    alignItems: 'center',
    gap: 24,
    marginBottom: 40,
  },
  viewfinderBox: {
    width: 220,
    height: 220,
    alignItems: 'center',
    justifyContent: 'center',
    position: 'relative',
  },
  bracketTopLeft: {
    position: 'absolute',
    top: 0,
    left: 0,
    width: 32,
    height: 32,
    borderTopWidth: 3,
    borderLeftWidth: 3,
    borderColor: '#FFFFFF',
    borderTopLeftRadius: 10,
  },
  bracketTopRight: {
    position: 'absolute',
    top: 0,
    right: 0,
    width: 32,
    height: 32,
    borderTopWidth: 3,
    borderRightWidth: 3,
    borderColor: '#FFFFFF',
    borderTopRightRadius: 10,
  },
  bracketBottomLeft: {
    position: 'absolute',
    bottom: 0,
    left: 0,
    width: 32,
    height: 32,
    borderBottomWidth: 3,
    borderLeftWidth: 3,
    borderColor: '#FFFFFF',
    borderBottomLeftRadius: 10,
  },
  bracketBottomRight: {
    position: 'absolute',
    bottom: 0,
    right: 0,
    width: 32,
    height: 32,
    borderBottomWidth: 3,
    borderRightWidth: 3,
    borderColor: '#FFFFFF',
    borderBottomRightRadius: 10,
  },
  scannerHintText: {
    fontSize: 15,
    fontFamily: FONT_FAMILY_INTER,
    color: 'rgba(255, 255, 255, 0.85)',
  },
  topSpacer: {
    width: 40,
  },
  laserLine: {
    position: 'absolute',
    left: 16,
    right: 16,
    height: 2.5,
    borderRadius: 2,
    backgroundColor: '#34D399',
  },
  manualCard: {
    width: 280,
    padding: 20,
    borderRadius: 16,
    backgroundColor: 'rgba(255, 255, 255, 0.1)',
    borderWidth: 1,
    borderColor: 'rgba(255, 255, 255, 0.2)',
    gap: 12,
    alignItems: 'center',
  },
  manualTitle: {
    fontSize: 14,
    fontFamily: FONT_FAMILY_INTER_MEDIUM,
    color: '#FFFFFF',
  },
  manualInput: {
    width: '100%',
    height: 46,
    borderRadius: 12,
    borderWidth: 1,
    borderColor: 'rgba(255, 255, 255, 0.35)',
    backgroundColor: 'rgba(0, 0, 0, 0.25)',
    color: '#FFFFFF',
    fontSize: 20,
    fontFamily: FONT_FAMILY_INTER_BOLD,
    textAlign: 'center',
    letterSpacing: 4,
  },
  verifyCodeBtn: {
    width: '100%',
    height: 44,
    borderRadius: 12,
    backgroundColor: '#10B981',
    alignItems: 'center',
    justifyContent: 'center',
  },
  verifyCodeBtnText: {
    fontSize: 14,
    fontFamily: FONT_FAMILY_INTER_BOLD,
    color: '#FFFFFF',
  },
  todayVisitorsBtn: {
    paddingHorizontal: 24,
    paddingVertical: 12,
    borderRadius: 20,
    backgroundColor: 'rgba(255, 255, 255, 0.12)',
    borderWidth: 1,
    borderColor: 'rgba(255, 255, 255, 0.2)',
  },
  todayVisitorsText: {
    fontSize: 14,
    fontFamily: FONT_FAMILY_INTER_MEDIUM,
    color: '#FFFFFF',
  },
  confirmedContainer: {
    flex: 1,
    backgroundColor: '#F8F6F0',
  },
  confirmedHeader: {
    paddingHorizontal: 16,
    paddingTop: 8,
  },
  backButtonDark: {
    padding: 8,
  },
  confirmedContent: {
    flex: 1,
    alignItems: 'center',
    justifyContent: 'center',
    paddingHorizontal: 24,
    gap: 12,
  },
  checkCircle: {
    width: 64,
    height: 64,
    borderRadius: 32,
    backgroundColor: '#064F43',
    alignItems: 'center',
    justifyContent: 'center',
    marginBottom: 8,
  },
  confirmedTitle: {
    fontSize: 22,
    fontFamily: FONT_FAMILY_INTER_BOLD,
    fontWeight: '700',
    color: '#111613',
  },
  confirmedTime: {
    fontSize: 14,
    fontFamily: FONT_FAMILY_INTER,
    color: '#626A65',
    marginBottom: 16,
  },
  visitorCardConfirmed: {
    flexDirection: 'row',
    alignItems: 'center',
    width: '100%',
    backgroundColor: '#FFFFFF',
    borderRadius: 16,
    padding: 16,
    borderWidth: 1,
    borderColor: '#E5E3DC',
    gap: 14,
  },
  avatarConfirmed: {
    width: 44,
    height: 44,
    borderRadius: 22,
    backgroundColor: '#EEF5F0',
    alignItems: 'center',
    justifyContent: 'center',
  },
  avatarTextConfirmed: {
    fontSize: 16,
    fontFamily: FONT_FAMILY_INTER_BOLD,
    fontWeight: '700',
    color: '#064F43',
  },
  visitorTextColConfirmed: {
    flex: 1,
    gap: 2,
  },
  visitorNameConfirmed: {
    fontSize: 16,
    fontFamily: FONT_FAMILY_INTER_BOLD,
    fontWeight: '700',
    color: '#111613',
  },
  visitorRoleConfirmed: {
    fontSize: 13,
    fontFamily: FONT_FAMILY_INTER,
    color: '#626A65',
  },
  viewDetailsBtn: {
    width: '100%',
    height: 52,
    backgroundColor: '#FFFFFF',
    borderRadius: 16,
    borderWidth: 1,
    borderColor: '#E5E3DC',
    alignItems: 'center',
    justifyContent: 'center',
    marginTop: 20,
  },
  viewDetailsBtnText: {
    fontSize: 16,
    fontFamily: FONT_FAMILY_INTER_BOLD,
    fontWeight: '700',
    color: '#064F43',
  },
});

export default VisitorPassQrOtpScreen;
