import React from 'react';
import { TowerWingFloorSetupScreen } from './TowerWingFloorSetupScreen';

export function SocietyHierarchyScreen({ navigation }: {
  navigation: {
    navigate: (route: string, params?: JsonObject) => void;
    goBack: () => void;
  };
}) {
  return <TowerWingFloorSetupScreen navigation={navigation} />;
}
