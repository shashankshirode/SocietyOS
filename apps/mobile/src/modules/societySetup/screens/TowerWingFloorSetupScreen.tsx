import React, { useState } from 'react';
import { ActivityIndicator, Modal, ScrollView, Text, View } from 'react-native';
import { SafeAreaView } from 'react-native-safe-area-context';
import { AppCard } from '../../../shared/cards/AppCard';
import { AppButton } from '../../../shared/components/AppButton';
import { AppHeader } from '../../../shared/components/AppHeader';
import { StatusBadge } from '../../../shared/components/StatusBadge';
import { Colors } from '../../../shared/constants/colors';
import { EmptyState } from '../../../shared/feedback/EmptyState';
import { FormField } from '../../../shared/forms/FormField';
import { FilterChips } from '../../../shared/lists/FilterChips';
import { AppAlert } from '../../../ui/modal/AppAlert';
import type { TowerSetupData } from '../data/societySetup.types';
import { useTowerWingFloorSetup, type HierarchyNodeRecord } from '../hooks/useTowerWingFloorSetup';
import { styles } from '../styles/screens/TowerWingFloorSetupScreen.styles';

const STRUCTURE_LEVEL_OPTIONS: ReadonlyArray<{ label: string; value: NonNullable<TowerSetupData['nodeType']> }> = [
  { label: 'Building / Tower', value: 'TOWER' },
  { label: 'Wing', value: 'WING' },
  { label: 'Block', value: 'BLOCK' },
  { label: 'Phase', value: 'PHASE' },
  { label: 'Floor', value: 'FLOOR' },
  { label: 'Zone', value: 'ZONE' },
];

export function TowerWingFloorSetupScreen({ navigation }: {
  navigation: {
    navigate: (route: string, params?: JsonObject) => void;
    goBack: () => void;
  };
}) {
  const {
    nodes,
    isLoading,
    isSubmitting,
    error,
    reload,
    addNode,
    renameNode,
    deleteNode,
  } = useTowerWingFloorSetup();

  const [nodeType, setNodeType] = useState<NonNullable<TowerSetupData['nodeType']>>('TOWER');
  const [name, setName] = useState('');
  const [code, setCode] = useState('');
  const [editingNode, setEditingNode] = useState<HierarchyNodeRecord | null>(null);
  const [editName, setEditName] = useState('');
  const [editType, setEditType] = useState<string>('TOWER');

  const handleAddBuilding = async () => {
    if (name.trim().length < 2) {
      AppAlert.alert('Validation Error', 'Enter a building or wing name (e.g., Ashwa, Shastra, Kanha).');
      return;
    }
    try {
      await addNode({ nodeType, name: name.trim(), ...(code.trim() ? { code: code.trim() } : {}) });
      setName('');
      setCode('');
      AppAlert.alert('Saved', `Added "${name.trim()}" to society structure.`);
    } catch (err) {
      AppAlert.alert('Save Failed', err instanceof Error ? err.message : 'Unable to save building name.');
    }
  };

  const handleSaveRename = async () => {
    if (!editingNode || editName.trim().length < 2) {
      AppAlert.alert('Validation Error', 'Building name must be at least 2 characters.');
      return;
    }
    try {
      await renameNode(editingNode.id, editName.trim(), editType);
      setEditingNode(null);
      AppAlert.alert('Updated', `Renamed structure node to "${editName.trim()}".`);
    } catch (err) {
      AppAlert.alert('Update Failed', err instanceof Error ? err.message : 'Unable to rename building.');
    }
  };

  const handleDeleteNode = (node: HierarchyNodeRecord) => {
    AppAlert.alert(
      'Remove Building / Wing',
      `Remove "${node.name}" from the active society structure? Units linked to this node will remain intact.`,
      [
        { text: 'Cancel', style: 'cancel' },
        {
          text: 'Remove',
          style: 'destructive',
          onPress: () => {
            void deleteNode(node.id).catch((err) => {
              AppAlert.alert('Remove Failed', err instanceof Error ? err.message : 'Unable to delete node.');
            });
          },
        },
      ],
    );
  };

  return (
    <SafeAreaView style={styles.safe} edges={['top']}>
      <AppHeader title="Buildings, Towers & Wings" showBack onBack={navigation.goBack} />

      <ScrollView contentContainerStyle={styles.content} showsVerticalScrollIndicator={false}>
        <AppCard style={styles.card}>
          <Text style={styles.title}>Add Custom Building / Wing Name</Text>
          <Text style={styles.desc}>
            Use custom names instead of generic A/B wings (e.g. Ashwa, Shastra, Kanha, Kanhaiya).
          </Text>

          <FilterChips
            options={STRUCTURE_LEVEL_OPTIONS.map((o) => ({ label: o.label, value: o.value }))}
            selected={nodeType}
            onChange={(val) => setNodeType(val as NonNullable<TowerSetupData['nodeType']>)}
          />

          <FormField
            label="Building / Wing Name"
            required
            placeholder="e.g., Ashwa, Shastra, Kanha"
            value={name}
            onChangeText={setName}
          />

          <FormField
            label="Short Code (Optional)"
            placeholder="e.g., ASW-01"
            value={code}
            onChangeText={setCode}
            autoCapitalize="characters"
          />

          <AppButton
            title={isSubmitting ? 'Saving...' : 'Add Building / Wing'}
            onPress={() => void handleAddBuilding()}
            disabled={isSubmitting || name.trim().length < 2}
          />
        </AppCard>

        <Text style={styles.sectionTitle}>Configured Buildings &amp; Wings ({nodes.length})</Text>

        {isLoading ? (
          <View style={styles.centered}>
            <ActivityIndicator size="large" color={Colors.primary} />
          </View>
        ) : error ? (
          <EmptyState
            title="Unable to Load Buildings"
            description={error}
            iconName="alert-circle-outline"
            actionLabel="Retry"
            onAction={() => void reload()}
          />
        ) : nodes.length === 0 ? (
          <EmptyState
            title="No Buildings Added Yet"
            description="Add your society's custom building or wing names using the form above."
            iconName="business-outline"
          />
        ) : (
          nodes.map((node) => (
            <AppCard key={node.id} style={styles.nodeCard}>
              <View style={styles.nodeHeader}>
                <Text style={styles.nodeName}>{node.name}</Text>
                <StatusBadge label={node.nodeType} type="neutral" />
              </View>
              <Text style={styles.nodeMeta}>Code: {node.code}</Text>
              <View style={styles.nodeActions}>
                <AppButton
                  title="Rename"
                  variant="outline"
                  size="sm"
                  style={styles.actionBtnFlex}
                  onPress={() => {
                    setEditingNode(node);
                    setEditName(node.name);
                    setEditType(node.nodeType);
                  }}
                />
                <AppButton
                  title="Remove"
                  variant="danger"
                  size="sm"
                  style={styles.actionBtnFlex}
                  onPress={() => handleDeleteNode(node)}
                />
              </View>
            </AppCard>
          ))
        )}
      </ScrollView>

      <Modal
        visible={Boolean(editingNode)}
        transparent
        animationType="fade"
        onRequestClose={() => setEditingNode(null)}
      >
        <View style={styles.modalOverlay}>
          <AppCard style={styles.modalCard}>
            <Text style={styles.modalTitle}>Rename Building / Wing</Text>
            <FilterChips
              options={STRUCTURE_LEVEL_OPTIONS.map((o) => ({ label: o.label, value: o.value }))}
              selected={editType}
              onChange={setEditType}
            />
            <FormField
              label="Updated Name"
              required
              placeholder="e.g., Ashwa"
              value={editName}
              onChangeText={setEditName}
            />
            <View style={styles.nodeActions}>
              <AppButton
                title="Cancel"
                variant="outline"
                style={styles.actionBtnFlex}
                onPress={() => setEditingNode(null)}
              />
              <AppButton
                title={isSubmitting ? 'Saving...' : 'Save Name'}
                style={styles.actionBtnFlex}
                disabled={isSubmitting || editName.trim().length < 2}
                onPress={() => void handleSaveRename()}
              />
            </View>
          </AppCard>
        </View>
      </Modal>
    </SafeAreaView>
  );
}
