import { runtimePolicy } from '../../../core/config/runtimePolicy';
import { GuardMockSource } from './guard.mockSource';
import { GuardApiSource } from './guard.apiSource';

const mockSource = new GuardMockSource();
const apiSource = new GuardApiSource();

const shouldUseApi = (): boolean => runtimePolicy.isProduction() || runtimePolicy.isApiMode();

export class GuardRepository {
  static async listExpectedVisitors(params?: JsonValue) {
    return shouldUseApi() ? apiSource.listExpectedVisitors(params) : mockSource.listExpectedVisitors(params);
  }
  static async verifyVisitorPass(params?: JsonValue) {
    return shouldUseApi() ? apiSource.verifyVisitorPass(params) : mockSource.verifyVisitorPass(params);
  }
  static async createManualGateEntry(params?: JsonValue) {
    return shouldUseApi() ? apiSource.createManualGateEntry(params) : mockSource.createManualGateEntry(params);
  }
  static async createDeliveryEntry(params?: JsonValue) {
    return shouldUseApi() ? apiSource.createDeliveryEntry(params) : mockSource.createDeliveryEntry(params);
  }
  static async createCabEntry(params?: JsonValue) {
    return shouldUseApi() ? apiSource.createCabEntry(params) : mockSource.createCabEntry(params);
  }
  static async createVendorGateEntry(params?: JsonValue) {
    return shouldUseApi() ? apiSource.createVendorGateEntry(params) : mockSource.createVendorGateEntry(params);
  }
  static async createMaterialGatePass(params?: JsonValue) {
    return shouldUseApi() ? apiSource.createMaterialGatePass(params) : mockSource.createMaterialGatePass(params);
  }
  static async listGateLogs(params?: JsonValue) {
    return shouldUseApi() ? apiSource.listGateLogs(params) : mockSource.listGateLogs(params);
  }
  static async listOfflineGateEntries(params?: JsonValue) {
    return shouldUseApi() ? apiSource.listOfflineGateEntries(params) : mockSource.listOfflineGateEntries(params);
  }
  static async listWatchlistEntries(params?: JsonValue) {
    return shouldUseApi() ? apiSource.listWatchlistEntries(params) : mockSource.listWatchlistEntries(params);
  }
}
