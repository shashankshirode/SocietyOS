import { apiClient } from '../../../../../core/api/apiClient';
import type { JsonObject } from '../../../../../core/api/api.types';
import { resolveDataSource } from '../../../../../core/dataSource/dataSourceResolver';
import type { Absent } from '../../../../../shared/types/absence.types';

interface CreateDocumentInput {
  id: string;
  name: string;
  category: string;
  sensitivity: string;
  societyId: string;
  uploadedBy: string;
  tags: string[];
  content?: string | Absent;
  mimeType?: string | Absent;
  size?: number | Absent;
}

interface DocumentVaultRecord {
  id: string;
  name: string;
  category: string;
  sensitivity: string;
  societyId: string;
  uploadedBy: string;
  tags: string[];
  content?: string | Absent;
  mimeType?: string | Absent;
  size?: number | Absent;
  status: 'ACTIVE' | 'ARCHIVED' | 'EXPIRED' | 'DELETED';
  createdAt: string;
  updatedAt?: string | Absent;
  uploadedAt: string;
}

interface DocumentVaultSource {
  createDocument(input: CreateDocumentInput): Promise<DocumentVaultRecord>;
  getDocument(documentId: string): Promise<DocumentVaultRecord | null>;
  updateDocument(documentId: string, input: Partial<DocumentVaultRecord>): Promise<DocumentVaultRecord>;
  deleteDocument(documentId: string): Promise<{ success: boolean }>;
  listDocuments(societyId: string): Promise<DocumentVaultRecord[]>;
}

function createMockSource(): DocumentVaultSource {
  const documents = new Map<string, DocumentVaultRecord>();
  return {
    async createDocument(input) {
      const record: DocumentVaultRecord = {
        ...input,
        status: 'ACTIVE',
        createdAt: new Date().toISOString(),
        uploadedAt: new Date().toISOString(),
      };
      documents.set(input.id, record);
      return record;
    },
    async getDocument(id) {
      return documents.get(id) ?? null;
    },
    async updateDocument(id, input) {
      const existing = documents.get(id);
      if (!existing) throw new Error('Document not found');
      const updated: DocumentVaultRecord = { ...existing, ...input, updatedAt: new Date().toISOString() };
      documents.set(id, updated);
      return updated;
    },
    async deleteDocument(id) {
      documents.delete(id);
      return { success: true };
    },
    async listDocuments(societyId) {
      return Array.from(documents.values()).filter((d) => d.societyId === societyId);
    },
  };
}

const apiSource: DocumentVaultSource = {
  async createDocument(input) {
    return apiClient.post<DocumentVaultRecord>('/documents', {
      title: input.name,
      fileName: input.name,
      category: input.category,
      visibility: input.sensitivity === 'SOCIETY_PUBLIC' ? 'SOCIETY_PUBLIC' : 'UNIT_PRIVATE',
      contentBase64: input.content ?? '',
      mimeType: input.mimeType ?? 'application/pdf',
    });
  },
  async getDocument(documentId) {
    const docs = await apiClient.get<DocumentVaultRecord[]>('/documents');
    return docs.find((d) => d.id === documentId) ?? null;
  },
  async updateDocument(documentId, input) {
    return apiClient.post<DocumentVaultRecord>('/documents', { id: documentId, ...(input as JsonObject) });
  },
  async deleteDocument(documentId) {
    await apiClient.delete(`/documents/${documentId}`);
    return { success: true };
  },
  async listDocuments() {
    return apiClient.get<DocumentVaultRecord[]>('/documents');
  },
};

const mockSource = createMockSource();

function getSource(): DocumentVaultSource {
  const ds = resolveDataSource('residentDocuments');
  if (ds.isApi) return apiSource;
  if (!(__DEV__ || process.env.NODE_ENV === 'development' || process.env.NODE_ENV === 'test')) {
    throw new Error('DOCUMENT_VAULT_CONTEXT_UNAVAILABLE: Production document vault cannot use mock source.');
  }
  return mockSource;
}

export const documentVaultRepository = {
  createDocument: (input: CreateDocumentInput) => getSource().createDocument(input),
  getDocument: (id: string) => getSource().getDocument(id),
  updateDocument: (id: string, input: Partial<DocumentVaultRecord>) => getSource().updateDocument(id, input),
  deleteDocument: (id: string) => getSource().deleteDocument(id),
  listDocuments: (societyId: string) => getSource().listDocuments(societyId),
};
