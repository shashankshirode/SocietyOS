import React from 'react';
import { WorkflowWorkspaceScreen, type WorkflowRecord } from '../../../../ui/patterns/WorkflowWorkspaceScreen';
import { useVehicleRegistration } from '../hooks/useVehicleRegistration';

export function VehicleRegistrationScreen({ navigation }: NavigationOnlyScreenProps) {
  const { submit } = useVehicleRegistration();

  return (
    <WorkflowWorkspaceScreen
      title="Vehicle Registration"
      subtitle="Manage and sync vehicle registration records directly with your live SocietyOS ledger."
      badgeLabel="PARKING & EV"
      workflowCode="VEHICLE_REGI"
      icon="car-outline"
      accentColors={['#0F766E', '#059669']}
      fields={[
        { key: 'vehicleType', label: 'Vehicle Class', options: ['CAR', 'TWO_WHEELER', 'EV', 'COMMERCIAL'], required: true },
        { key: 'vehicleNumber', label: 'Registration Plate', placeholder: 'e.g., MH-02-EQ-7788', required: true },
        { key: 'unitId', label: 'Flat / Slot Number', placeholder: 'e.g., A-1204 / B1-24', required: true },
        { key: 'ownerName', label: 'Owner / Visitor Name', placeholder: 'Full name' }
      ]}
      submitLabel="Save Vehicle Registration"
      successTitle="Vehicle Registration Saved"
      recordsTitle="Recent Vehicle Registration Records"
      
      onSubmit={async (values) => {
        const res = await submit({
          societyId: 'soc-palm-grove-01',
          unitId: values.unitId || 'A-101',
          vehicleType: 'CAR',
          vehicleNumber: values.vehicleNumber || 'MH-02-AB-1234',
          makeModel: 'Resident Vehicle',
          color: 'White',
          fuelType: values.vehicleType === 'EV' ? 'ELECTRIC' : 'PETROL',
          ownerName: values.ownerName || 'Verified Resident',
          linkedResidentName: values.ownerName || 'Verified Resident',
        });
        return (res ?? { ok: true }) as JsonValue;
      }}
      onBack={() => navigation.goBack()}
    />
  );
}
