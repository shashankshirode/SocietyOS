import { useEffect, useState } from "react";
import { ScrollView, Text, View, TextInput, Pressable } from "react-native";
import { AppAlert } from "../../../ui/modal/AppAlert";
import { SafeAreaView } from "react-native-safe-area-context";
import Ionicons from "@expo/vector-icons/Ionicons";
import { Colors } from "../../../shared/constants/colors";
import { ScreenContainer } from "../../../shared/layouts/ScreenContainer";
import { HardwareWarningBanner } from "../components/HardwareWarningBanner";
import { useRegisterHardwareDevice } from "../hooks/useRegisterHardwareDevice";
import { fetchHardwareVendorTemplates } from "../data/hardwareIntegration.apiSource";
import { runtimePolicy } from "../../../core/config/runtimePolicy";
import type {
    HardwareConnectionType,
    HardwareDeviceType,
    HardwareLinkedModule,
    HardwareVendorTemplate,
} from "../../../shared/types/hardware.types";
import { styles } from "../styles/screens/RegisterHardwareDeviceScreen.styles";
import { useMessages as useGeneratedUiMessages } from "../../../messages/useMessages";

const DEVICE_TYPES: HardwareDeviceType[] = [
    'BOOM_BARRIER',
    'ANPR_CAMERA',
    'RFID_READER',
    'BIOMETRIC_DEVICE',
    'CCTV_CAMERA',
    'SMART_ELECTRICITY_METER',
    'SMART_WATER_METER',
    'SMART_GAS_METER',
    'EV_CHARGER',
    'IOT_SENSOR',
];

const PROTOCOLS = [
    'REST_WEBHOOK',
    'REST_POLLING',
    'MQTT_BRIDGE',
    'MODBUS_TCP_BRIDGE',
    'OCPP_1_6J',
    'ONVIF_RTSP',
    'ZK_ADMS_PUSH',
    'CSV_FILE_IMPORT',
];

const AUTH_TYPES = ['API_KEY', 'BEARER_TOKEN', 'HMAC_SHA256', 'BASIC_AUTH', 'NONE'];

const BUILTIN_PRESETS: HardwareVendorTemplate[] = [
    {
        id: 'tpl-hik',
        templateCode: 'HIKVISION_ISAPI_ANPR',
        vendorName: 'Hikvision',
        modelFamily: 'iDS-2CD7A ANPR',
        deviceType: 'ANPR_CAMERA',
        protocol: 'REST_WEBHOOK',
        authType: 'HMAC_SHA256',
        payloadMapping: { primaryField: 'ANPR.licensePlate' },
        isBuiltIn: true,
    },
    {
        id: 'tpl-faac',
        templateCode: 'FAAC_CAME_MODBUS_BARRIER',
        vendorName: 'FAAC / CAME / Magnetic',
        modelFamily: 'Universal IP Barrier Relay',
        deviceType: 'BOOM_BARRIER',
        protocol: 'REST_POLLING',
        authType: 'API_KEY',
        payloadMapping: { primaryField: 'barrier.state' },
        isBuiltIn: true,
    },
    {
        id: 'tpl-zk',
        templateCode: 'ZKTECO_ESSL_ADMS',
        vendorName: 'ZKTeco / eSSL',
        modelFamily: 'SpeedFace / ADMS Terminal',
        deviceType: 'BIOMETRIC_DEVICE',
        protocol: 'ZK_ADMS_PUSH',
        authType: 'API_KEY',
        payloadMapping: { primaryField: 'pin' },
        isBuiltIn: true,
    },
    {
        id: 'tpl-elm',
        templateCode: 'ELMEASURE_SCHNEIDER_METER',
        vendorName: 'Elmeasure / Schneider',
        modelFamily: 'Modbus Smart Meter Gateway',
        deviceType: 'SMART_ELECTRICITY_METER',
        protocol: 'MODBUS_TCP_BRIDGE',
        authType: 'API_KEY',
        payloadMapping: { primaryField: 'totalKwh' },
        isBuiltIn: true,
    },
    {
        id: 'tpl-ocpp',
        templateCode: 'OCPP_16J_EV_CHARGER',
        vendorName: 'ABB / Delta / Kazam',
        modelFamily: 'OCPP 1.6J EVSE',
        deviceType: 'EV_CHARGER',
        protocol: 'OCPP_1_6J',
        authType: 'BEARER_TOKEN',
        payloadMapping: { primaryField: 'meterValueKwh' },
        isBuiltIn: true,
    },
    {
        id: 'tpl-custom',
        templateCode: 'GENERIC_REST_WEBHOOK',
        vendorName: 'Custom OEM / Any Brand',
        modelFamily: 'Configurable HTTP/MQTT/Modbus',
        deviceType: 'IOT_SENSOR',
        protocol: 'REST_WEBHOOK',
        authType: 'API_KEY',
        payloadMapping: { primaryField: 'value' },
        isBuiltIn: true,
    },
];

function inferLinkedModule(dtype: HardwareDeviceType): HardwareLinkedModule {
    if (dtype === 'CCTV_CAMERA') return 'CCTV';
    if (dtype === 'BIOMETRIC_DEVICE') return 'ATTENDANCE';
    if (dtype === 'EV_CHARGER') return 'EV_CHARGING';
    if (dtype === 'SMART_ELECTRICITY_METER' || dtype === 'SMART_WATER_METER' || dtype === 'SMART_GAS_METER') return 'BILLING';
    return 'GATE';
}

export function RegisterHardwareDeviceScreen({ navigation }: NavigationOnlyScreenProps) {
    const messages = useGeneratedUiMessages();
    const localizedUiText = messages.uiLiterals;
    const hwText = messages.hardwareConfig;
    const { submit: registerDevice, isSubmitting } = useRegisterHardwareDevice();

    const [templates, setTemplates] = useState<HardwareVendorTemplate[]>(BUILTIN_PRESETS);
    const [selectedTemplate, setSelectedTemplate] = useState<string>('GENERIC_REST_WEBHOOK');
    const [name, setName] = useState('');
    const [type, setType] = useState<HardwareDeviceType>('BOOM_BARRIER');
    const [vendor, setVendor] = useState('');
    const [modelName, setModelName] = useState('');
    const [firmwareVersion, setFirmwareVersion] = useState('');
    const [deviceCode, setDeviceCode] = useState('');
    const [location, setLocation] = useState('');
    const [protocol, setProtocol] = useState('REST_WEBHOOK');
    const [endpointUrl, setEndpointUrl] = useState('');
    const [authType, setAuthType] = useState('API_KEY');
    const [credentialSecret, setCredentialSecret] = useState('');
    const [primaryMappingPath, setPrimaryMappingPath] = useState('event.value');
    const [connectionType] = useState<HardwareConnectionType>('API_CONNECTOR');
    const [confirmed, setConfirmed] = useState(false);

    useEffect(() => {
        if (!runtimePolicy.isApiMode() && !runtimePolicy.isProduction()) return;
        void fetchHardwareVendorTemplates().then((res) => {
            if (res.ok && res.data.length > 0) {
                setTemplates(res.data);
            }
        });
    }, []);

    const applyTemplate = (tpl: HardwareVendorTemplate) => {
        setSelectedTemplate(tpl.templateCode);
        setType(tpl.deviceType);
        setVendor(tpl.vendorName);
        setModelName(tpl.modelFamily);
        setProtocol(tpl.protocol);
        setAuthType(tpl.authType);
        const firstPath = Object.values(tpl.payloadMapping ?? {})[0];
        if (firstPath) setPrimaryMappingPath(firstPath);
    };

    const handleRegister = async () => {
        if (!name || !vendor || !deviceCode || !location || !confirmed) {
            AppAlert.alert(String(localizedUiText.m_142762b3bdf8), String(localizedUiText.m_7c41935e443c));
            return;
        }
        const linkedModule = inferLinkedModule(type);
        const res = await registerDevice({
            name,
            type,
            vendor,
            modelName: modelName || vendor,
            firmwareVersion: firmwareVersion || 'v1.0',
            deviceCode,
            location,
            linkedModule,
            connectionType,
            protocol,
            endpointUrl,
            authType,
            credentialSecret,
            templateCode: selectedTemplate,
            payloadMapping: { primaryField: primaryMappingPath },
        });
        if (res.ok) {
            AppAlert.alert(String(localizedUiText.m_c88a0b907419), String(localizedUiText.m_28e1ca58bd75), [
                { text: String(localizedUiText.m_565339bc4d33), onPress: () => navigation.goBack() }
            ]);
        } else {
            AppAlert.alert(String(localizedUiText.m_54a0e8c17ebb), res.error?.message || String(localizedUiText.m_d40e3b08ef50));
        }
    };

    return (<ScreenContainer>
      <SafeAreaView style={styles.safe} edges={['top']}>
        <View style={styles.header}>
          <Pressable onPress={() => navigation.goBack()} style={styles.backButton}>
            <Ionicons name="arrow-back" size={24} color={Colors.textPrimary}/>
          </Pressable>
          <Text style={styles.title}>{localizedUiText.m_171c0cd11a58}</Text>
          <View style={styles.viewWidth}/>
        </View>

        <ScrollView contentContainerStyle={styles.scroll}>
          <HardwareWarningBanner />

          <View style={styles.form}>
            <Text style={styles.label}>{hwText.templatePickerLabel}</Text>
            <Text style={styles.hint}>{hwText.customDriverHint}</Text>
            <View style={styles.chipRow}>
              {templates.map((tpl) => {
                const selected = selectedTemplate === tpl.templateCode;
                return (
                  <Pressable key={tpl.templateCode} style={[styles.chip, selected && styles.chipSelected]} onPress={() => applyTemplate(tpl)}>
                    <Text style={[styles.chipText, selected && styles.chipTextSelected]}>{tpl.vendorName}</Text>
                  </Pressable>
                );
              })}
            </View>

            <Text style={styles.label}>{hwText.deviceTypeLabel}</Text>
            <View style={styles.chipRow}>
              {DEVICE_TYPES.map((dt) => (
                <Pressable key={dt} style={[styles.chip, type === dt && styles.chipSelected]} onPress={() => setType(dt)}>
                  <Text style={[styles.chipText, type === dt && styles.chipTextSelected]}>{dt.replace(/_/g, ' ')}</Text>
                </Pressable>
              ))}
            </View>

            <Text style={styles.label}>{localizedUiText.m_d21d48b87613}</Text>
            <TextInput style={styles.input} value={name} onChangeText={setName} placeholder={localizedUiText.m_997330898203}/>

            <Text style={styles.label}>{localizedUiText.m_555fa82915ed}</Text>
            <TextInput style={styles.input} value={vendor} onChangeText={setVendor} placeholder={localizedUiText.m_5d69f5915ffb}/>

            <Text style={styles.label}>{hwText.modelLabel}</Text>
            <TextInput style={styles.input} value={modelName} onChangeText={setModelName} placeholder={hwText.modelPlaceholder}/>

            <Text style={styles.label}>{hwText.firmwareLabel}</Text>
            <TextInput style={styles.input} value={firmwareVersion} onChangeText={setFirmwareVersion} placeholder={hwText.firmwarePlaceholder}/>

            <Text style={styles.label}>{localizedUiText.m_90a859128402}</Text>
            <TextInput style={styles.input} value={deviceCode} onChangeText={setDeviceCode} placeholder={localizedUiText.m_5bd12dbf80b7}/>

            <Text style={styles.label}>{localizedUiText.m_692d4cc7005a}</Text>
            <TextInput style={styles.input} value={location} onChangeText={setLocation} placeholder={localizedUiText.m_cf62a209a051}/>

            <Text style={styles.label}>{hwText.protocolLabel}</Text>
            <View style={styles.chipRow}>
              {PROTOCOLS.map((proto) => (
                <Pressable key={proto} style={[styles.chip, protocol === proto && styles.chipSelected]} onPress={() => setProtocol(proto)}>
                  <Text style={[styles.chipText, protocol === proto && styles.chipTextSelected]}>{proto}</Text>
                </Pressable>
              ))}
            </View>

            <Text style={styles.label}>{hwText.endpointLabel}</Text>
            <TextInput style={styles.input} value={endpointUrl} onChangeText={setEndpointUrl} placeholder={hwText.endpointPlaceholder} autoCapitalize="none"/>

            <Text style={styles.label}>{hwText.authTypeLabel}</Text>
            <View style={styles.chipRow}>
              {AUTH_TYPES.map((auth) => (
                <Pressable key={auth} style={[styles.chip, authType === auth && styles.chipSelected]} onPress={() => setAuthType(auth)}>
                  <Text style={[styles.chipText, authType === auth && styles.chipTextSelected]}>{auth}</Text>
                </Pressable>
              ))}
            </View>

            <Text style={styles.label}>{hwText.secretLabel}</Text>
            <TextInput style={styles.input} value={credentialSecret} onChangeText={setCredentialSecret} placeholder={hwText.secretPlaceholder} secureTextEntry/>

            <Text style={styles.label}>{hwText.mappingLabel}</Text>
            <TextInput style={styles.input} value={primaryMappingPath} onChangeText={setPrimaryMappingPath} placeholder={hwText.mappingPlaceholder} autoCapitalize="none"/>

            <Pressable style={styles.checkboxRow} onPress={() => setConfirmed(!confirmed)}>
              <Ionicons name={confirmed ? "checkbox" : "square-outline"} size={24} color={Colors.primary}/>
              <Text style={styles.checkboxLabel}>{localizedUiText.m_437b716a0e57}</Text>
            </Pressable>

            <Pressable style={styles.button} onPress={handleRegister} disabled={isSubmitting}>
              <Text style={styles.buttonText}>{isSubmitting ? localizedUiText.m_9ef767a32782 : localizedUiText.m_bad34f1d32cf}</Text>
            </Pressable>
          </View>
        </ScrollView>
      </SafeAreaView>
    </ScreenContainer>);
}
