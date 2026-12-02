import React, { useState } from 'react';
import { ScrollView, View } from 'react-native';
import { SafeAreaView } from 'react-native-safe-area-context';
import { AppHeader } from '../../../shared/components/AppHeader';
import { AppButton } from '../../../shared/components/AppButton';
import { AppText } from '../../../shared/components/AppText';
import { AppCard } from '../../../shared/cards/AppCard';
import { SocietyInput } from '../../../shared/components/SocietyInput';
import { FilePickerButton } from '../../../shared/files/FilePickerButton';
import { SelectedFileCard } from '../../../shared/files/SelectedFileCard';
import type { SelectedFile } from '../../../shared/files/filePicker.types';
import { useAppTheme } from '../../../shared/theme/useAppTheme';
import { apiClient } from '../../../core/api/apiClient';
import { HapticFeedback } from '../../../shared/utils/haptics';
import { AppToast } from '../../../ui/feedback/ToastProvider';
import { styles, createSafeAreaViewBackgroundColorStyle } from '../styles/screens/UnitImportPlaceholderScreen.styles';
import { useMessages as useGeneratedUiMessages } from '../../../messages/useMessages';

export function UnitImportPlaceholderScreen({
  navigation,
}: {
  navigation: {
    navigate: (route: string, params?: JsonObject) => void;
    goBack: () => void;
  };
}) {
  const localizedUiText = useGeneratedUiMessages().uiLiterals;
  const { colors } = useAppTheme();
  const [selectedFile, setSelectedFile] = useState<SelectedFile | null>(null);
  const [towerCode, setTowerCode] = useState('A');
  const [floorCount, setFloorCount] = useState('12');
  const [unitsPerFloor, setUnitsPerFloor] = useState('4');
  const [isSubmitting, setIsSubmitting] = useState(false);

  const estimatedTotal = Math.max(0, Number(floorCount || '0') * Number(unitsPerFloor || '0'));

  const handleImportSubmit = async () => {
    setIsSubmitting(true);
    HapticFeedback.medium();
    try {
      await apiClient.post<JsonValue>('/migration/batches', {
        sourceType: selectedFile ? 'CSV_UPLOAD' : 'MATRIX_GENERATOR',
        fileName: selectedFile?.name ?? `${towerCode}-matrix.csv`,
        towerCode,
        floors: Number(floorCount || '1'),
        unitsPerFloor: Number(unitsPerFloor || '1'),
        totalUnits: estimatedTotal,
      });
      HapticFeedback.success();
      AppToast.show({
        title: 'Unit import batch staged',
        message: `${selectedFile ? selectedFile.name : `${estimatedTotal} units generated for Tower ${towerCode}`}`,
        tone: 'success',
      });
      navigation.navigate('UnitImportPreview', {
        towerCode,
        totalUnits: estimatedTotal,
        fileName: selectedFile?.name ?? `${towerCode}-matrix.csv`,
      });
    } catch (error) {
      HapticFeedback.error();
      AppToast.show({
        title: 'Import staging failed',
        message: error instanceof Error ? error.message : 'Unable to create migration batch',
        tone: 'error',
      });
    } finally {
      setIsSubmitting(false);
    }
  };

  return (
    <SafeAreaView style={[styles.container, createSafeAreaViewBackgroundColorStyle(colors.background)]} edges={['top']}>
      <AppHeader title={localizedUiText.m_5aa90c875c01} showBack onBack={navigation.goBack} />
      <ScrollView contentContainerStyle={styles.scroll}>
        <AppCard style={styles.card}>
          <AppText variant="h3" style={styles.title}>
            Bulk Flat & Unit Importer
          </AppText>
          <AppText variant="body" style={styles.desc}>
            Upload a CSV/Excel unit sheet or auto-generate your tower floor grid in one click.
          </AppText>

          <FilePickerButton onFilePicked={setSelectedFile} />

          {selectedFile ? (
            <View style={styles.cardWrapper}>
              <SelectedFileCard file={selectedFile} onRemove={() => setSelectedFile(null)} />
            </View>
          ) : null}
        </AppCard>

        <AppCard style={styles.card}>
          <AppText variant="h3" style={styles.title}>
            Or Auto-Generate Tower Grid ({estimatedTotal} Units)
          </AppText>
          <SocietyInput label="Tower Code / Name" value={towerCode} onChangeText={setTowerCode} placeholder="A" />
          <SocietyInput label="Total Floors" value={floorCount} onChangeText={setFloorCount} keyboardType="numeric" placeholder="12" />
          <SocietyInput label="Flats per Floor" value={unitsPerFloor} onChangeText={setUnitsPerFloor} keyboardType="numeric" placeholder="4" />
        </AppCard>

        <AppButton
          title={`Stage & Preview Import (${selectedFile ? selectedFile.name : `${estimatedTotal} Units`})`}
          onPress={handleImportSubmit}
          loading={isSubmitting}
          disabled={!selectedFile && estimatedTotal <= 0}
          style={styles.submitBtn}
        />
      </ScrollView>
    </SafeAreaView>
  );
}
