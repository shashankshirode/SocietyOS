import { useState } from "react";
import { ScrollView, Text, View, Pressable } from "react-native";
import Animated, { useAnimatedStyle, useSharedValue, withSpring } from "react-native-reanimated";
import { AppAlert } from "../../../ui/modal/AppAlert";
import { SafeAreaView } from "react-native-safe-area-context";
import Ionicons from "@expo/vector-icons/Ionicons";
import { Colors } from "../../../shared/constants/colors";
import { HapticFeedback } from "../../../shared/utils/haptics";
import { AppToast } from "../../../ui/feedback/ToastProvider";
import { ScreenContainer } from "../../../shared/layouts/ScreenContainer";
import { StatusBadge } from "../../../shared/components/StatusBadge";
import { HardwareWarningBanner } from "../components/HardwareWarningBanner";
import { useBoomBarrierPlaceholder } from "../hooks/useBoomBarrierPlaceholder";
import { hardwareIntegrationRepository } from "../data/hardwareIntegration.repository";
import { styles } from "../styles/screens/BoomBarrierPlaceholderScreen.styles";
import { useMessages as useGeneratedUiMessages } from "../../../messages/useMessages";
import { formatUiLiteral } from "../../../shared/localization/formatUiLiteral";

export function BoomBarrierPlaceholderScreen({ navigation }: NavigationOnlyScreenProps) {
    const messages = useGeneratedUiMessages();
    const localizedUiText = messages.uiLiterals;
    const { data: barriers, isLoading } = useBoomBarrierPlaceholder();
    const [openBarrierIds, setOpenBarrierIds] = useState<string[]>([]);
    const armAngle = useSharedValue(0);
    const armStyle = useAnimatedStyle(() => ({
        transform: [{ rotate: `${armAngle.value}deg` }],
    }));

    const handleManualOverride = (barrierId: string, name: string) => {
        HapticFeedback.medium();
        AppAlert.alert(String(localizedUiText.m_9d8964691963), formatUiLiteral(String(localizedUiText.m_8fa475e481a9), [name]), [
            { text: String(localizedUiText.m_19766ed6ccb2), style: 'cancel' },
            {
                text: String(localizedUiText.m_2fa05080a2a2),
                onPress: async () => {
                    const res = await hardwareIntegrationRepository.requestBoomBarrierManualOverride({
                        barrierId,
                        overrideType: 'MANUAL_SUPERVISOR',
                        reason: 'Manual barrier override requested from Society Hardware Console',
                    });
                    if (res.ok) {
                        HapticFeedback.success();
                        armAngle.value = withSpring(-32, { damping: 12, stiffness: 120 });
                        setOpenBarrierIds((prev) => (prev.includes(barrierId) ? prev : [...prev, barrierId]));
                        AppToast.show({ title: 'Boom Barrier Opened', message: `${name} gate arm raised for entry.`, tone: 'success' });
                    } else {
                        HapticFeedback.error();
                        AppAlert.alert(String(localizedUiText.m_54a0e8c17ebb), res.error.message);
                    }
                }
            }
        ]);
    };

    return (<ScreenContainer>
      <SafeAreaView style={styles.safe} edges={['top']}>
        <View style={styles.header}>
          <Pressable onPress={() => navigation.goBack()} style={styles.backButton}>
            <Ionicons name="arrow-back" size={24} color={Colors.textPrimary}/>
          </Pressable>
          <Text style={styles.title}>{localizedUiText.m_c1f6dc886c8c}</Text>
          <View style={styles.viewWidth}/>
        </View>

        <ScrollView contentContainerStyle={styles.scroll}>
          <HardwareWarningBanner />

          {isLoading ? (<Text style={styles.loading}>{localizedUiText.m_7a8da54f6dd6}</Text>) : ((barriers || []).map(b => (<View key={b.id} style={styles.card}>
                <View style={styles.row}>
                  <Text style={styles.name}>{b.name}</Text>
                  <StatusBadge moduleType="gatehardware" status={b.status}/>
                </View>
                <Text style={styles.text}>{localizedUiText.m_5f09e1f74a6d + " "}{b.deviceCode}{" " + localizedUiText.m_a6f0aff5052a + " "}{b.location}</Text>
                <Text style={styles.text}>{localizedUiText.m_f0746ac9355e + " "}{b.deniedCount}</Text>
                {b.lastOpenTime && <Text style={styles.time}>{localizedUiText.m_4390410ee208 + " "}{new Date(b.lastOpenTime).toLocaleTimeString()}</Text>}

                <View style={styles.gateStage}>
                  <View style={styles.gatePost}/>
                  <Animated.View style={[styles.gateArm, openBarrierIds.includes(b.id) ? styles.gateArmOpen : null, armStyle]}/>
                </View>

                <Pressable style={styles.overrideButton} onPress={() => handleManualOverride(b.id, b.name)}>
                  <Text style={styles.overrideButtonText}>{messages.hardwareConfig.executeOpen}</Text>
                </Pressable>
              </View>)))}
        </ScrollView>
      </SafeAreaView>
    </ScreenContainer>);
}
