import React from 'react';
import { WorkflowWorkspaceScreen, type WorkflowRecord } from '../../../../ui/patterns/WorkflowWorkspaceScreen';
import { useParkingAllocation } from '../hooks/useParkingAllocation';

export function ParkingAllocationScreen({ navigation }: NavigationOnlyScreenProps) {
  const { submit } = useParkingAllocation();

  return (
    <WorkflowWorkspaceScreen
      title="Parking Allocation"
      subtitle="Manage and sync parking allocation records directly with your live SocietyOS ledger."
      badgeLabel="PARKING & EV"
      workflowCode="PARKING_ALLO"
      icon="car-outline"
      accentColors={['#0F766E', '#059669']}
      fields={[
        { key: 'vehicleType', label: 'Vehicle Class', options: ['CAR', 'TWO_WHEELER', 'EV', 'COMMERCIAL'], required: true },
        { key: 'vehicleNumber', label: 'Registration Plate', placeholder: 'e.g., MH-02-EQ-7788', required: true },
        { key: 'unitId', label: 'Flat / Slot Number', placeholder: 'e.g., A-1204 / B1-24', required: true },
        { key: 'ownerName', label: 'Owner / Visitor Name', placeholder: 'Full name' }
      ]}
      submitLabel="Save Parking Allocation"
      successTitle="Parking Allocation Saved"
      recordsTitle="Recent Parking Allocation Records"
      
      onSubmit={async (values) => {
        const res = await submit(values);
        return (res ?? { ok: true }) as JsonValue;
      }}
      onBack={() => navigation.goBack()}
    />
  );
}
