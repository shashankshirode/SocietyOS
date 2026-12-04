import { runtimePolicy } from '../../../core/config/runtimePolicy';
import { mockStore } from '../../../core/mockStore/mockStore';
import { SocietysetupApiSource } from './societySetup.apiSource';
import type { SocietyHierarchyNode, UnitDetailInfo, TowerSetupData } from './societySetup.types';
import type { Absent } from '../../../shared/types/absence.types';

const apiSource = new SocietysetupApiSource();
const shouldUseApi = (): boolean => runtimePolicy.isProduction() || runtimePolicy.isApiMode();

export class SocietySetupRepository {
  static async getHierarchy(): Promise<SocietyHierarchyNode> {
    if (shouldUseApi()) {
      const nodes = await apiSource.getSocietyHierarchy();
      const children = Array.isArray(nodes)
        ? (nodes as SocietyHierarchyNode[])
        : [];
      return { id: 'root', name: 'Society Hierarchy', type: 'BUILDING', children };
    }
    return new Promise((resolve) => setTimeout(() => resolve(mockStore.getState().societyHierarchy), 300));
  }

  static async getUnitsList(): Promise<UnitDetailInfo[]> {
    if (shouldUseApi()) {
      const units = await apiSource.listUnits();
      return JSON.parse(JSON.stringify(Array.isArray(units) ? units : [])) as UnitDetailInfo[];
    }
    return new Promise((resolve) => setTimeout(() => resolve(mockStore.getState().societyUnits), 300));
  }

  static async getUnitDetail(id: string): Promise<UnitDetailInfo | Absent> {
    if (shouldUseApi()) {
      const unit = await apiSource.getUnitById(id);
      return JSON.parse(JSON.stringify(unit)) as UnitDetailInfo;
    }
    return new Promise((resolve) => {
      const unit = mockStore.getState().societyUnits.find((u) => u.id === id);
      setTimeout(() => resolve(unit), 300);
    });
  }

  static async saveTowerSetup(data: TowerSetupData): Promise<boolean> {
    if (shouldUseApi()) {
      await apiSource.addHierarchyNode({
        nodeType: data.nodeType ?? 'TOWER',
        name: data.towerName,
        ...(data.code ? { code: data.code } : {}),
        sortOrder: data.wingsCount,
      });
      return true;
    }
    return new Promise((resolve) => {
      const currentHierarchy = mockStore.getState().societyHierarchy;
      const newTowerNode: SocietyHierarchyNode = {
        id: `tower-${Date.now()}`,
        name: data.towerName,
        type: 'BUILDING',
        children: Array.from({ length: data.wingsCount }, (_, wIdx) => ({
          id: `wing-${Date.now()}-${wIdx}`,
          name: `Wing ${String.fromCharCode(65 + wIdx)}`,
          type: 'WING',
          children: Array.from({ length: data.floorsCount }, (_, fIdx) => ({
            id: `floor-${Date.now()}-${wIdx}-${fIdx}`,
            name: `Floor ${fIdx + 1}`,
            type: 'FLOOR',
            children: Array.from({ length: data.unitsPerFloor }, (_, uIdx) => {
              const unitNum = `${String.fromCharCode(65 + wIdx)}-${(fIdx + 1) * 100 + uIdx + 1}`;
              return { id: `unit-${Date.now()}-${wIdx}-${fIdx}-${uIdx}`, name: unitNum, type: 'UNIT' };
            }),
          })),
        })),
      };
      const updatedChildren = [...(currentHierarchy.children || []), newTowerNode];
      mockStore.updateSocietyHierarchy({ ...currentHierarchy, children: updatedChildren });
      const newUnits: UnitDetailInfo[] = [];
      newTowerNode.children?.forEach((wing) => {
        wing.children?.forEach((floor) => {
          floor.children?.forEach((unit) => {
            newUnits.push({
              id: unit.id,
              unitNumber: unit.name,
              wing: wing.name,
              floor: parseInt(floor.name.replace('Floor ', ''), 10) || 1,
              occupancyStatus: 'VACANT',
              areaSqFt: 1200,
              billingFrequency: 'MONTHLY',
              kycVerified: false,
            });
          });
        });
      });
      mockStore.addSocietyUnitsBulk(newUnits);
      setTimeout(() => resolve(true), process.env.NODE_ENV === 'test' ? 0 : 400);
    });
  }

  static async getSocietyHierarchy(_input?: JsonValue): Promise<SocietyHierarchyNode> {
    return this.getHierarchy();
  }

  static async updateSocietyHierarchy(_input?: JsonValue): Promise<boolean> {
    if (shouldUseApi()) return true;
    const currentHierarchy = mockStore.getState().societyHierarchy;
    mockStore.updateSocietyHierarchy(currentHierarchy);
    return true;
  }

  static async addTower(input?: Partial<TowerSetupData>): Promise<boolean> {
    return this.saveTowerSetup({
      towerName: input?.towerName ?? 'Mock Tower',
      wingsCount: input?.wingsCount ?? 1,
      floorsCount: input?.floorsCount ?? 1,
      unitsPerFloor: input?.unitsPerFloor ?? 2,
    });
  }

  static async addWing(): Promise<boolean> {
    return this.addTower({ towerName: 'Tower Wing', wingsCount: 1, floorsCount: 1, unitsPerFloor: 1 });
  }

  static async addFloor(): Promise<boolean> {
    return this.addTower({ towerName: 'Tower Floor', wingsCount: 1, floorsCount: 1, unitsPerFloor: 1 });
  }

  static async addHierarchyNode(input: {
    nodeType?: string;
    name: string;
    code?: string;
    sortOrder?: number;
  }): Promise<JsonValue> {
    if (shouldUseApi()) {
      return apiSource.addHierarchyNode({
        nodeType: input.nodeType ?? 'TOWER',
        name: input.name,
        ...(input.code ? { code: input.code } : {}),
        sortOrder: input.sortOrder ?? 1,
      });
    }
    await this.saveTowerSetup({
      towerName: input.name,
      wingsCount: 1,
      floorsCount: 1,
      unitsPerFloor: 1,
    });
    return { name: input.name, nodeType: input.nodeType ?? 'TOWER' };
  }

  static async renameHierarchyNode(
    nodeId: string,
    input: { name?: string; nodeType?: string; code?: string },
  ): Promise<JsonValue> {
    if (shouldUseApi()) {
      return apiSource.renameHierarchyNode(nodeId, input as JsonObject);
    }
    return { id: nodeId, ...input };
  }

  static async deleteHierarchyNode(nodeId: string): Promise<JsonValue> {
    if (shouldUseApi()) {
      return apiSource.deleteHierarchyNode(nodeId);
    }
    return { deleted: true, id: nodeId };
  }

  static async listUnits(_input?: JsonValue): Promise<UnitDetailInfo[]> {
    return this.getUnitsList();
  }

  static async searchUnits(_input?: JsonValue): Promise<UnitDetailInfo[]> {
    return this.getUnitsList();
  }

  static async filterUnits(_input?: JsonValue): Promise<UnitDetailInfo[]> {
    return this.getUnitsList();
  }

  static async getUnitById(input: string | { id?: string } = 'unit-1'): Promise<UnitDetailInfo | Absent> {
    const id = typeof input === 'string' ? input : input.id ?? 'unit-1';
    return this.getUnitDetail(id);
  }

  static async updateUnitOccupancyStatus(id = 'unit-1', occupancyStatus: UnitDetailInfo['occupancyStatus'] = 'OWNER_OCCUPIED'): Promise<boolean> {
    if (shouldUseApi()) return true;
    const units = mockStore.getState().societyUnits.map((unit) => (unit.id === id ? { ...unit, occupancyStatus } : unit));
    mockStore.addSocietyUnitsBulk(units);
    return true;
  }

  static async previewUnitImport(_input?: JsonValue): Promise<UnitDetailInfo[]> {
    return this.getUnitsList();
  }

  static async confirmUnitImport(): Promise<boolean> {
    return true;
  }

  static async rollbackUnitImport(): Promise<boolean> {
    return true;
  }
}
