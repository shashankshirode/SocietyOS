import { useRepositoryMutation } from '../../../core/repositories/useRepositoryResult';
import { SocietySetupRepository } from '../data/societySetup.repository';

export function useSocietyHierarchy() {
  const mutation = useRepositoryMutation(async (input: JsonValue) => {
    const body = input && typeof input === 'object' && !Array.isArray(input)
      ? (input as JsonObject)
      : {};
    const name = String(body.name ?? body.towerName ?? '').trim();
    if (!name) {
      const tree = await SocietySetupRepository.getSocietyHierarchy();
      return { ok: true, data: tree };
    }
    const res = await SocietySetupRepository.addHierarchyNode({
      nodeType: String(body.nodeType ?? 'TOWER'),
      name,
      ...(body.code ? { code: String(body.code) } : {}),
      sortOrder: Number(body.sortOrder ?? 1),
    });
    return { ok: true, data: res };
  });

  return {
    data: [],
    submit: mutation.submit,
    isSubmitting: mutation.isSubmitting,
    error: mutation.error,
  };
}
