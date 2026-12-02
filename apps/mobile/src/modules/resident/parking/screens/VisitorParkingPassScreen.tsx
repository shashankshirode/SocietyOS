import React from 'react';
import { WorkflowWorkspaceScreen, type WorkflowRecord } from '../../../../ui/patterns/WorkflowWorkspaceScreen';
import { useVisitorParkingPass } from '../hooks/useVisitorParkingPass';

export function VisitorParkingPassScreen({ navigation, }: NavigationOnlyScreenProps) {
  const { submit } = useVisitorParkingPass();

  return (
    <WorkflowWorkspaceScreen
      title="Visitor Parking Pass"
      subtitle="Manage and sync visitor parking pass records directly with your live SocietyOS ledger."
      badgeLabel="PARKING & EV"
      workflowCode="VISITOR_PARK"
      icon="car-outline"
      accentColors={['#0F766E', '#059669']}
      fields={[
        { key: 'vehicleType', label: 'Vehicle Class', options: ['CAR', 'TWO_WHEELER', 'EV', 'COMMERCIAL'], required: true },
        { key: 'vehicleNumber', label: 'Registration Plate', placeholder: 'e.g., MH-02-EQ-7788', required: true },
        { key: 'unitId', label: 'Flat / Slot Number', placeholder: 'e.g., A-1204 / B1-24', required: true },
        { key: 'ownerName', label: 'Owner / Visitor Name', placeholder: 'Full name' }
      ]}
      submitLabel="Save Visitor Parking Pass"
      successTitle="Visitor Parking Pass Saved"
      recordsTitle="Recent Visitor Parking Pass Records"
      
      onSubmit={async (values) => {
        const res = await submit({
          societyId: 'soc-palm-grove-01',
          unitId: values.unitId || 'A-101',
          visitorName: values.ownerName || 'Guest Visitor',
          mobileNumber: '9820012345',
          vehicleNumber: values.vehicleNumber || 'MH-02-GU-9001',
          vehicleType: 'CAR',
          visitPurpose: 'Guest Parking',
          expectedDate: new Date().toISOString().slice(0, 10),
          expectedTime: '11:00',
          duration: '4 hours',
          visitingFlat: values.unitId || 'A-101',
        });
        return (res ?? { ok: true }) as JsonValue;
      }}
      onBack={() => navigation.goBack()}
    />
  );
}
