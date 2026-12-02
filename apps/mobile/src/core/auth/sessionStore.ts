import type { AuthSession, AuthSessionSnapshot } from './authSession.types';
import { clearTokens, setAccessToken } from './tokenStore';
import AsyncStorage from '@react-native-async-storage/async-storage';
import type { AppRole } from '../permissions/permission.types';
import { includeWhenPresent } from "../../shared/utils/presentProperty";
import type { Absent } from "../../shared/types/absence.types";
import { secureStorage } from '../security/secureStorage';
import { runtimePolicy } from '../config/runtimePolicy';
import { getAuthGateway } from './authGateway';
import {
    emitSessionChange,
    getCurrentSession,
    getSessionSnapshot,
    setInMemorySession,
    subscribeToSession,
} from './sessionMemory';

type JsonValue = string | number | boolean | null | { [key: string]: JsonValue } | JsonValue[];

const AUTH_SESSION_STORAGE_KEY = 'societyos.auth.session';
const SECURE_REFRESH_TOKEN_KEY = 'societyos.auth.refreshToken';

const appRoles: readonly AppRole[] = [
    'RESIDENT_OWNER', 'RESIDENT_TENANT', 'RESIDENT_FAMILY', 'SECURITY_GUARD', 'SECURITY_SUPERVISOR',
    'FACILITY_MANAGER', 'COMMITTEE_MEMBER', 'SECRETARY', 'CHAIRPERSON', 'TREASURER', 'SOCIETY_ADMIN',
    'SUPER_ADMIN', 'ELECTION_OFFICER', 'AUDITOR', 'VENDOR_USER', 'STAFF_USER',
];

function optionalString(value: JsonValue | Absent): string | Absent {
    return typeof value === 'string' ? value : undefined;
}

export { getCurrentSession, getSessionSnapshot, subscribeToSession };

function parseStoredSession(raw: string): AuthSession | null {
    const value: JsonValue = JSON.parse(raw);
    if (!value || Array.isArray(value) || typeof value !== 'object')
        return null;
    const roleValue = value.role;
    if (typeof value.userId !== 'string' ||
        typeof value.name !== 'string' ||
        typeof roleValue !== 'string' ||
        !appRoles.includes(roleValue as AppRole) ||
        typeof value.isMockSession !== 'boolean')
        return null;
    return {
        userId: value.userId,
        name: value.name,
        role: roleValue as AppRole,
        ...includeWhenPresent("personaKey", optionalString(value.personaKey)),
        ...includeWhenPresent("isHouseholdAdmin", typeof value.isHouseholdAdmin === 'boolean' ? value.isHouseholdAdmin : undefined),
        ...includeWhenPresent("societyId", optionalString(value.societyId)),
        ...includeWhenPresent("societyName", optionalString(value.societyName)),
        ...includeWhenPresent("unitId", optionalString(value.unitId)),
        ...includeWhenPresent("unitLabel", optionalString(value.unitLabel)),
        ...includeWhenPresent("gateName", optionalString(value.gateName)),
        ...includeWhenPresent("shiftLabel", optionalString(value.shiftLabel)),
        ...includeWhenPresent("token", optionalString(value.token)),
        ...includeWhenPresent("refreshToken", optionalString(value.refreshToken)),
        ...includeWhenPresent("expiresAt", optionalString(value.expiresAt)),
        isMockSession: value.isMockSession
    };
}

async function setSecureRefreshToken(token: string): Promise<boolean> {
    const result = await secureStorage.setItem(SECURE_REFRESH_TOKEN_KEY, token);
    return result.success;
}

async function getSecureRefreshToken(): Promise<string | null> {
    const result = await secureStorage.getItem(SECURE_REFRESH_TOKEN_KEY);
    return result.value ?? null;
}

async function removeSecureRefreshToken(): Promise<void> {
    await secureStorage.deleteItem(SECURE_REFRESH_TOKEN_KEY);
}

export async function setCurrentSession(session: AuthSession): Promise<void> {
    if (runtimePolicy.isProduction() && session.isMockSession) {
        throw new Error('[SecurityPolicy] Mock sessions are strictly forbidden in production release builds.');
    }

    setInMemorySession(session);
    const { token, refreshToken, ...untrustedMetadata } = session;
    await AsyncStorage.setItem(AUTH_SESSION_STORAGE_KEY, JSON.stringify(untrustedMetadata));
    if (token) {
        await setAccessToken(token);
    }
    if (refreshToken) {
        await setSecureRefreshToken(refreshToken);
    }
    emitSessionChange();
}

export async function clearCurrentSession(): Promise<void> {
    setInMemorySession(null);
    await AsyncStorage.removeItem(AUTH_SESSION_STORAGE_KEY);
    await removeSecureRefreshToken();
    await clearTokens();
    emitSessionChange();
}

export async function restoreCurrentSession(): Promise<AuthSession | null> {
    const existingSession = getCurrentSession();
    if (existingSession) {
        if (existingSession.expiresAt && Date.parse(existingSession.expiresAt) <= Date.now()) {
            await clearCurrentSession();
            return null;
        }
        if (runtimePolicy.isProduction() && existingSession.isMockSession) {
            await clearCurrentSession();
            return null;
        }
        return existingSession;
    }
    const raw = await AsyncStorage.getItem(AUTH_SESSION_STORAGE_KEY);
    if (!raw)
        return null;
    try {
        const restored = parseStoredSession(raw);
        if (!restored) {
            await AsyncStorage.removeItem(AUTH_SESSION_STORAGE_KEY);
            return null;
        }

        if (runtimePolicy.isProduction()) {
            if (restored.isMockSession) {
                await clearCurrentSession();
                return null;
            }
            const secureRefreshToken = await getSecureRefreshToken();
            if (!secureRefreshToken) {
                await clearCurrentSession();
                return null;
            }
            try {
                const gateway = getAuthGateway();
                const identityResult = await gateway.getCurrentIdentity();
                if (!identityResult.success || !identityResult.identity) {
                    await clearCurrentSession();
                    return null;
                }
                setInMemorySession(identityResult.identity);
                emitSessionChange();
                return identityResult.identity;
            } catch {
                await clearCurrentSession();
                return null;
            }
        }

        if (restored.expiresAt && Date.parse(restored.expiresAt) <= Date.now()) {
            await clearCurrentSession();
            return null;
        }
        const secureRefreshToken = await getSecureRefreshToken();
        const hydrated: AuthSession = {
            ...restored,
            ...(secureRefreshToken ? { refreshToken: secureRefreshToken } : {})
        };
        setInMemorySession(hydrated);
        emitSessionChange();
        return hydrated;
    }
    catch {
        await AsyncStorage.removeItem(AUTH_SESSION_STORAGE_KEY);
        return null;
    }
}

export async function clearSensitiveCachedData(): Promise<void> {
    await clearCurrentSession();
    secureStorage.clearWebDemoStorage();
    try {
        await AsyncStorage.multiRemove([
            AUTH_SESSION_STORAGE_KEY,
            'api_cache',
            'offline_gate_queue',
            'offline_gate_last_synced',
        ]);
    } catch {
        return;
    }
}

export const clearSensitiveCachedDataPlaceholder = clearSensitiveCachedData;
