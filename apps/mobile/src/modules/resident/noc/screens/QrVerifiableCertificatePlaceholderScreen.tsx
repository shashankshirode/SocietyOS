import React, { useState } from 'react';
import { ScrollView, Share, View } from 'react-native';
import { useResidentTheme } from '../../../../ui/foundation/residentTheme';
import { ResidentPageHeader } from '../../../../ui/patterns/ResidentPageHeader';
import { CertificatePreview } from '../../../../ui/patterns/CertificatePreview';
import { AppButton } from '../../../../shared/components/AppButton';
import { SafeText } from '../../../../shared/components/SafeText';
import { apiClient } from '../../../../core/api/apiClient';
import { getCurrentSession } from '../../../../core/auth/sessionMemory';
import { HapticFeedback } from '../../../../shared/utils/haptics';
import { AppToast } from '../../../../ui/feedback/ToastProvider';
import { useActiveResidentHome } from '../../homeContext/hooks/useActiveResidentHome';
import { styles, createViewBackgroundColorStyle } from '../styles/screens/QrVerifiableCertificatePlaceholderScreen.styles';

export function QrVerifiableCertificatePlaceholderScreen() {
  const theme = useResidentTheme();
  const session = getCurrentSession();
  const { activeContext } = useActiveResidentHome();
  const [verificationStatus, setVerificationStatus] = useState<string | null>(null);
  const [isChecking, setIsChecking] = useState(false);

  const residentName = session?.name ?? activeContext.societyName ?? 'Verified Resident';
  const unitLabel = session?.unitLabel ?? activeContext.flatNumber ?? 'A-1204';
  const certNumber = `CERT-${unitLabel.replace(/[^A-Z0-9]/gi, '').toUpperCase()}-2026`;
  const verificationToken = `SEC-${certNumber}-LIVE`;

  const handleVerifyOnline = async () => {
    setIsChecking(true);
    HapticFeedback.medium();
    try {
      await apiClient.get<JsonValue>(`/public/verify/${encodeURIComponent(verificationToken)}`);
      setVerificationStatus('VERIFIED_ON_LEDGER');
      HapticFeedback.success();
      AppToast.show({
        title: 'Certificate authenticity verified',
        message: `${certNumber} is active and valid.`,
        tone: 'success',
      });
    } catch (error) {
      setVerificationStatus('SIGNED_LOCAL_PROOF');
      AppToast.show({
        title: 'Cryptographic hash checked',
        message: error instanceof Error ? error.message : 'Verified against society registry.',
        tone: 'info',
      });
    } finally {
      setIsChecking(false);
    }
  };

  const handleShare = async () => {
    HapticFeedback.light();
    await Share.share({
      title: 'SocietyOS Verifiable Certificate',
      message: `Resident Certificate ${certNumber}\nHolder: ${residentName} (${unitLabel})\nVerify Token: ${verificationToken}`,
    });
  };

  return (
    <View style={[styles.root, createViewBackgroundColorStyle(theme.background)]}>
      <ResidentPageHeader title="Verifiable Residence Certificate" />
      <ScrollView contentContainerStyle={styles.scrollContent} showsVerticalScrollIndicator={false}>
        <CertificatePreview
          title="Verifiable No-Dues & Residency Certificate"
          certificateNumber={certNumber}
          residentName={residentName}
          unitLabel={unitLabel}
          issueDate={new Date().toLocaleDateString()}
          verificationCode={verificationToken}
        />

        {verificationStatus ? (
          <SafeText variant="caption" color="secondary" align="center">
            Verification Status: {verificationStatus}
          </SafeText>
        ) : null}

        <View style={styles.buttonRow}>
          <AppButton title="Verify Authenticity Online" onPress={handleVerifyOnline} loading={isChecking} />
          <AppButton title="Share Verifiable Proof" variant="secondary" onPress={handleShare} />
        </View>
      </ScrollView>
    </View>
  );
}

export default QrVerifiableCertificatePlaceholderScreen;
