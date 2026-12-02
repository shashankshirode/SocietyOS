import React, { useCallback, useState } from 'react';
import { WorkflowWorkspaceScreen, type WorkflowRecord } from '../../../../ui/patterns/WorkflowWorkspaceScreen';
import { QrBadgeCard } from '../../../../ui/patterns/QrBadgeCard';
import { parcelRepository } from '../data/parcelHandover.repository';

export function ParcelOtpQrPlaceholderScreen({ navigation }: NavigationOnlyScreenProps) {
  const [selectedParcelId, setSelectedParcelId] = useState('parcel-1');
  const [selectedOtp, setSelectedOtp] = useState('482910');

  const loadParcels = useCallback(async (): Promise<readonly WorkflowRecord[]> => {
    const res = await parcelRepository.getParcels();
    if (!res.ok) return [];
    const pending = res.data.find((p) => p.status === 'PENDING_PICKUP') ?? res.data[0];
    if (pending) {
      setSelectedParcelId(pending.id);
      if (pending.pickupOtp) setSelectedOtp(pending.pickupOtp);
    }
    return res.data.map((parcel) => ({
      id: parcel.id,
      title: `${parcel.courierCompany} • Flat ${parcel.recipientFlat}`,
      subtitle: `Recipient: ${parcel.recipientName} • OTP: ${parcel.pickupOtp}`,
      status: parcel.status,
      timestamp: parcel.receivedTime,
    }));
  }, []);

  return (
    <WorkflowWorkspaceScreen
      title="Parcel QR & OTP Handover"
      subtitle="Present your dynamic QR token or 6-digit pickup OTP at the security desk to collect deliveries securely."
      badgeLabel="PARCEL DESK"
      workflowCode="PARCEL_OTP"
      icon="cube-outline"
      accentColors={['#B45309', '#EA580C']}
      topSection={
        <QrBadgeCard
          value={`societyos://parcel-pickup/${selectedParcelId}/${selectedOtp}`}
          title="Dynamic Parcel Pickup Token"
          codeLabel={`OTP: ${selectedOtp}`}
          subtitle={`Parcel Ref: ${selectedParcelId}`}
        />
      }
      fields={[
        { key: 'parcelId', label: 'Parcel ID', defaultValue: selectedParcelId, placeholder: 'Enter parcel ID', required: true },
        { key: 'otpCode', label: '6-Digit Pickup OTP', defaultValue: selectedOtp, keyboardType: 'numeric', placeholder: 'e.g., 482910', required: true },
      ]}
      presets={[
        { label: 'Use Active Parcel', values: { parcelId: selectedParcelId, otpCode: selectedOtp } },
      ]}
      submitLabel="Verify OTP & Confirm Pickup"
      successTitle="Parcel Handover Verified"
      recordsTitle="Incoming Society Parcels"
      onLoadRecords={loadParcels}
      onSubmit={async (values) => {
        const parcelId = values.parcelId || selectedParcelId;
        const otp = values.otpCode || selectedOtp;
        setSelectedParcelId(parcelId);
        setSelectedOtp(otp);
        const res = await parcelRepository.confirmPickup(parcelId, otp);
        return { ok: res.ok, parcelId, status: res.ok ? 'COLLECTED' : 'FAILED' };
      }}
      onBack={() => navigation.goBack()}
    />
  );
}
