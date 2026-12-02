import { useRef, useState } from "react";
import { Animated, Pressable, View } from "react-native";
import Svg, { Circle } from "react-native-svg";
import Ionicons from "@expo/vector-icons/Ionicons";
import { useAppTheme } from "../../../../shared/theme/useAppTheme";
import { SafeText } from "../../../../shared/components/SafeText";
import { useEmergencyHaptics } from "../hooks/useEmergencyHaptics";
import { styles, createSafeTextColorStyle, createViewBackgroundColorBorderColorStyle, createSafeTextColorStyle2, createPressableBackgroundColorBorderColorStyle, createViewBackgroundColorStyle, createAnimatedViewBackgroundColorWidthStyle } from "../styles/components/EmergencyHoldToConfirmButton.styles";
import { useMessages as useGeneratedUiMessages } from "../../../../messages/useMessages";
import { formatUiLiteral } from "../../../../shared/localization/formatUiLiteral";

const AnimatedSvgCircle = Animated.createAnimatedComponent(Circle);
const RING_SIZE = 76;
const RING_STROKE = 5;
const RING_RADIUS = (RING_SIZE - RING_STROKE) / 2;
const RING_CIRCUMFERENCE = 2 * Math.PI * RING_RADIUS;

type EmergencyHoldToConfirmButtonProps = {
    onConfirm: () => void;
    onCancel: () => void;
    actionLabel: string;
    holdMessage: string;
};
export function EmergencyHoldToConfirmButton({ onConfirm, onCancel, actionLabel, holdMessage, }: EmergencyHoldToConfirmButtonProps) {
    const localizedUiText = useGeneratedUiMessages().uiLiterals;
    const { colors } = useAppTheme();
    const haptics = useEmergencyHaptics();
    const [isPressing, setIsPressing] = useState(false);
    const [progressAnim] = useState(() => new Animated.Value(0));
    const timerRef = useRef<NodeJS.Timeout | null>(null);
    const handlePressIn = () => {
        setIsPressing(true);
        haptics.triggerSelection();
        Animated.timing(progressAnim, {
            toValue: 1,
            duration: 2000,
            useNativeDriver: false,
        }).start();
        timerRef.current = setTimeout(() => {
            haptics.triggerSuccess();
            onConfirm();
            handlePressOut();
        }, 2000);
    };
    const handlePressOut = () => {
        setIsPressing(false);
        if (timerRef.current) {
            clearTimeout(timerRef.current);
            timerRef.current = null;
        }
        progressAnim.setValue(0);
    };
    const widthInterpolate = progressAnim.interpolate({
        inputRange: [0, 1],
        outputRange: ['0%', '100%'],
    });
    const strokeOffsetInterpolate = progressAnim.interpolate({
        inputRange: [0, 1],
        outputRange: [RING_CIRCUMFERENCE, 0],
    });
    return (<View style={[styles.container, createViewBackgroundColorBorderColorStyle(colors.surface, colors.border)]}>
      <SafeText variant="bodyStrong" style={[styles.title, createSafeTextColorStyle2(colors.textPrimary)]}>
        {holdMessage}
      </SafeText>

      <Pressable onPressIn={handlePressIn} onPressOut={handlePressOut} style={({ pressed }) => [
            styles.holdButton,
            createPressableBackgroundColorBorderColorStyle(pressed ? `${colors.danger}20` : `${colors.danger}10`, colors.danger),
        ]} accessibilityRole="button" accessibilityLabel={formatUiLiteral(localizedUiText.m_4cbf952b19ad, [actionLabel])}>
        <View style={styles.ringWrap}>
          <Svg width={RING_SIZE} height={RING_SIZE}>
            <Circle cx={RING_SIZE / 2} cy={RING_SIZE / 2} r={RING_RADIUS} stroke={`${colors.danger}30`} strokeWidth={RING_STROKE} fill="none"/>
            <AnimatedSvgCircle cx={RING_SIZE / 2} cy={RING_SIZE / 2} r={RING_RADIUS} stroke={colors.danger} strokeWidth={RING_STROKE} strokeDasharray={`${RING_CIRCUMFERENCE} ${RING_CIRCUMFERENCE}`} strokeDashoffset={strokeOffsetInterpolate} strokeLinecap="round" rotation={-90} origin={`${RING_SIZE / 2}, ${RING_SIZE / 2}`} fill="none"/>
          </Svg>
          <View style={styles.ringCenterIcon}>
            <Ionicons name="finger-print" size={38} color={colors.danger}/>
          </View>
        </View>
        <SafeText variant="caption" style={createSafeTextColorStyle(colors.danger)}>
          {isPressing ? localizedUiText.m_dceab55f44c9 : localizedUiText.m_67a230da2431}
        </SafeText>

        <View style={[styles.progressBarContainer, createViewBackgroundColorStyle(colors.border)]}>
          <Animated.View style={[
            styles.progressBarFill,
            createAnimatedViewBackgroundColorWidthStyle(colors.danger, widthInterpolate),
        ]}/>
        </View>
      </Pressable>

      <Pressable onPress={onCancel} style={styles.cancelBtn} accessibilityRole="button" accessibilityLabel={localizedUiText.m_989e579ede12}>
        <SafeText variant="caption" color="secondary" style={styles.safeTextFontWeight}>{localizedUiText.m_ad8d698573fc}</SafeText>
      </Pressable>
    </View>);
}
export default EmergencyHoldToConfirmButton;

