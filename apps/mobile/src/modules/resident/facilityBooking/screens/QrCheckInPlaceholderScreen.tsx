import React, { useCallback, useState } from 'react';
import { WorkflowWorkspaceScreen, type WorkflowRecord } from '../../../../ui/patterns/WorkflowWorkspaceScreen';
import { QrBadgeCard } from '../../../../ui/patterns/QrBadgeCard';
import { useFacilityQrCheckIn } from '../hooks/useFacilityQrCheckIn';
import { facilityRepository } from '../data/facility.repository';
import { getCurrentSession } from '../../../../core/auth/sessionMemory';

export function QrCheckInPlaceholderScreen({ navigation }: NavigationOnlyScreenProps) {
  const { submit } = useFacilityQrCheckIn();
  const session = getCurrentSession();
  const [activeBookingId, setActiveBookingId] = useState('CLUBHOUSE-BOOKING-101');

  const loadBookings = useCallback(async (): Promise<readonly WorkflowRecord[]> => {
    const res = await facilityRepository.getMyBookings({});
    if (!res.ok) return [];
    const first = res.data[0];
    if (first) {
      setActiveBookingId(first.id);
    }
    return res.data.map((booking) => ({
      id: booking.id,
      title: `${booking.facilityName} (${booking.slot})`,
      subtitle: `${booking.date} • Booking ID: ${booking.id}`,
      status: booking.status,
    }));
  }, []);

  return (
    <WorkflowWorkspaceScreen
      title="Amenity QR Check-In"
      subtitle="Scan or verify your clubhouse, court, or hall reservation QR pass at the facility kiosk."
      badgeLabel="AMENITY ACCESS"
      workflowCode="FACILITY_QR"
      icon="qr-code-outline"
      accentColors={['#1D4ED8', '#3B82F6']}
      topSection={
        <QrBadgeCard
          value={`societyos://facility-checkin/${activeBookingId}/${session?.unitId ?? 'A-101'}`}
          title="Active Facility Entry Pass"
          codeLabel={activeBookingId}
          subtitle={`Holder: ${session?.name ?? 'Resident'} • Unit ${session?.unitLabel ?? 'A-101'}`}
        />
      }
      fields={[
        { key: 'facilityType', label: 'Facility Zone', options: ['CLUBHOUSE', 'TENNIS_COURT', 'SWIMMING_POOL', 'BANQUET_HALL'], required: true },
        { key: 'bookingId', label: 'Booking Reference ID', defaultValue: activeBookingId, placeholder: 'Enter booking ID', required: true },
        { key: 'guestCount', label: 'Guests Accompanying', defaultValue: '2', keyboardType: 'numeric' },
      ]}
      presets={[
        { label: 'Clubhouse Morning Slot', values: { facilityType: 'CLUBHOUSE', bookingId: activeBookingId, guestCount: '2' } },
        { label: 'Banquet Hall Event', values: { facilityType: 'BANQUET_HALL', bookingId: activeBookingId, guestCount: '15' } },
      ]}
      submitLabel="Verify QR & Check In"
      successTitle="Facility Check-In Recorded"
      recordsTitle="Your Amenity Bookings"
      onLoadRecords={loadBookings}
      onSubmit={async (values) => {
        const bookingId = values.bookingId || activeBookingId;
        setActiveBookingId(bookingId);
        return submit({
          id: bookingId,
          bookingId,
          facilityType: values.facilityType ?? 'CLUBHOUSE',
          guestCount: values.guestCount ?? '1',
        });
      }}
      onBack={() => navigation.goBack()}
    />
  );
}
