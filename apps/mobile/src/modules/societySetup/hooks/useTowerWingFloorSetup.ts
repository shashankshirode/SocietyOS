import { useCallback, useEffect, useState } from 'react';
import { SocietySetupRepository } from '../data/societySetup.repository';
import type { TowerSetupData } from '../data/societySetup.types';

export interface HierarchyNodeRecord {
  id: string;
  parentNodeId?: string;
  nodeType: string;
  name: string;
  code: string;
  sortOrder: number;
}

export function useTowerWingFloorSetup() {
  const [nodes, setNodes] = useState<HierarchyNodeRecord[]>([]);
  const [isLoading, setIsLoading] = useState(true);
  const [isSubmitting, setIsSubmitting] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const loadHierarchy = useCallback(async () => {
    setIsLoading(true);
    setError(null);
    try {
      const res = await SocietySetupRepository.getHierarchy();
      const rawChildren = Array.isArray(res?.children) ? res.children : [];
      const mapped: HierarchyNodeRecord[] = rawChildren.map((item, idx) => {
        const rec = item as unknown as Record<string, unknown>;
        return {
          id: String(rec.id ?? `node-${idx}`),
          ...(rec.parentNodeId ? { parentNodeId: String(rec.parentNodeId) } : {}),
          nodeType: String(rec.nodeType ?? rec.type ?? 'TOWER'),
          name: String(rec.name ?? `Building ${idx + 1}`),
          code: String(rec.code ?? `BLD-${idx + 1}`),
          sortOrder: Number(rec.sortOrder ?? idx + 1),
        };
      });
      setNodes(mapped);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Unable to load buildings & wings');
    } finally {
      setIsLoading(false);
    }
  }, []);

  useEffect(() => {
    void loadHierarchy();
  }, [loadHierarchy]);

  const addNode = async (input: {
    nodeType: NonNullable<TowerSetupData['nodeType']>;
    name: string;
    code?: string;
  }) => {
    setIsSubmitting(true);
    try {
      await SocietySetupRepository.addHierarchyNode({
        nodeType: input.nodeType,
        name: input.name.trim(),
        ...(input.code?.trim() ? { code: input.code.trim() } : {}),
        sortOrder: nodes.length + 1,
      });
      await loadHierarchy();
      return { ok: true as const };
    } finally {
      setIsSubmitting(false);
    }
  };

  const renameNode = async (nodeId: string, name: string, nodeType?: string, code?: string) => {
    setIsSubmitting(true);
    try {
      await SocietySetupRepository.renameHierarchyNode(nodeId, {
        name: name.trim(),
        ...(nodeType ? { nodeType } : {}),
        ...(code?.trim() ? { code: code.trim() } : {}),
      });
      await loadHierarchy();
    } finally {
      setIsSubmitting(false);
    }
  };

  const deleteNode = async (nodeId: string) => {
    setIsSubmitting(true);
    try {
      await SocietySetupRepository.deleteHierarchyNode(nodeId);
      await loadHierarchy();
    } finally {
      setIsSubmitting(false);
    }
  };

  return {
    nodes,
    isLoading,
    isSubmitting,
    error,
    reload: loadHierarchy,
    addNode,
    renameNode,
    deleteNode,
  };
}
