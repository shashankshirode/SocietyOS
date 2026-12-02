import { getAccessToken } from '../auth/tokenStore';
import { getCurrentSession } from '../auth/sessionMemory';
import { apiConfig } from './apiConfig';
import {
  ApiClientError,
  toApiClientError,
  AuthenticationExpiredError,
  PermissionDeniedError,
  NotFoundError,
  ConflictError,
  RequestValidationError,
  RateLimitedError,
  ServiceUnavailableError,
} from './apiError';
import type { ApiResponse, JsonObject } from './api.types';
import { createCorrelationId, getMockRequestContext, type RequestContext } from './requestContext';
import { includeWhenPresent } from "../../shared/utils/presentProperty";
import type { Absent } from "../../shared/types/absence.types";
type HttpMethod = 'GET' | 'POST' | 'PATCH' | 'PUT' | 'DELETE';
type RequestOptions = {
    query?: Record<string, string | number | boolean | Absent>;
    body?: JsonObject;
    context?: RequestContext;
    idempotencyKey?: string;
    timeoutMs?: number;
    signal?: AbortSignal;
};
function resolveEndpointUrl(baseUrl: string, path: string): string {
    const trimmedBase = baseUrl.replace(/\/+$/, '');
    const normalizedPath = path.startsWith('/') ? path : `/${path}`;
    if (/\/api\/v1$/i.test(trimmedBase)) {
        if (normalizedPath.startsWith('/api/v1/')) {
            return `${trimmedBase}${normalizedPath.slice('/api/v1'.length)}`;
        }
        if (normalizedPath === '/api/v1') {
            return trimmedBase;
        }
        if (normalizedPath.startsWith('/v1/')) {
            return `${trimmedBase}${normalizedPath.slice('/v1'.length)}`;
        }
        if (normalizedPath.startsWith('/api/')) {
            return `${trimmedBase}${normalizedPath.slice('/api'.length)}`;
        }
    }
    return `${trimmedBase}${normalizedPath}`;
}
function buildUrl(path: string, query?: RequestOptions['query']): string {
    const url = new URL(resolveEndpointUrl(apiConfig.baseUrl, path));
    Object.entries(query ?? {}).forEach(([key, value]) => {
        if (value !== undefined) {
            url.searchParams.set(key, String(value));
        }
    });
    return url.toString();
}
async function buildHeaders(options: RequestOptions): Promise<Record<string, string>> {
    const session = getCurrentSession();
    const sessionContext: RequestContext = session ? {
        ...(session.societyId ? { societyId: session.societyId } : {}),
        ...(session.unitId ? { unitId: session.unitId } : {}),
        actorUserId: session.userId,
        roles: [session.role],
        activeRole: session.role,
    } : (options.context || (process.env.NODE_ENV === 'test' ? getMockRequestContext() : {}));
    const context = {
        ...sessionContext,
        ...options.context
    };
    const token = await getAccessToken();
    const headers: Record<string, string> = {
        'Content-Type': 'application/json',
        Accept: 'application/json',
        'X-Correlation-Id': context.correlationId ?? createCorrelationId(),
        'X-Client-App': apiConfig.clientApp,
        'X-Client-Version': apiConfig.clientVersion
    };
    if (token) {
        headers.Authorization = `Bearer ${token}`;
    }
    if (context.societyId) {
        headers['X-Society-Id'] = context.societyId;
    }
    if (context.unitId) {
        headers['X-Unit-Id'] = context.unitId;
    }
    if (context.activeRole) {
        headers['X-Actor-Role'] = context.activeRole;
    }
    if (context.residentProfileId) {
        headers['X-Resident-Profile-Id'] = context.residentProfileId;
    }
    if (context.locale) {
        headers['Accept-Language'] = context.locale;
    }
    if (context.timezone) {
        headers['X-Timezone'] = context.timezone;
    }
    if (options.idempotencyKey) {
        headers['Idempotency-Key'] = options.idempotencyKey;
    }
    return headers;
}
async function request<T>(method: HttpMethod, path: string, options: RequestOptions = {}): Promise<T> {
    const controller = new AbortController();
    const timeout = setTimeout(() => controller.abort(), options.timeoutMs ?? apiConfig.timeoutMs);
    const cancelFromCaller = () => controller.abort();
    if (options.signal?.aborted) {
        controller.abort();
    }
    else {
        options.signal?.addEventListener('abort', cancelFromCaller);
    }
    try {
        const response = await fetch(buildUrl(path, options.query), {
            method,
            headers: await buildHeaders(options),
            ...includeWhenPresent("body", options.body ? JSON.stringify(options.body) : undefined),
            signal: controller.signal
        });
        const payload = (await response.json()) as ApiResponse<T>;
        if (!response.ok || !payload.success) {
            const error = payload.success
                ? {
                    code: `HTTP_${response.status}`,
                    message: response.statusText || 'Request failed.'
                }
                : payload.error;
            if (response.status === 401) {
                throw new AuthenticationExpiredError(error.message, payload.traceId);
            }
            if (response.status === 403) {
                throw new PermissionDeniedError(error.message, payload.traceId);
            }
            if (response.status === 404) {
                throw new NotFoundError(error.message, payload.traceId);
            }
            if (response.status === 409) {
                throw new ConflictError(error.message, payload.traceId);
            }
            if (response.status === 422 || response.status === 400) {
                throw new RequestValidationError(error.message, error.fieldErrors, payload.traceId);
            }
            if (response.status === 429) {
                const retryAfterHeader = response.headers.get('Retry-After');
                const retryAfterSeconds = retryAfterHeader ? parseInt(retryAfterHeader, 10) : undefined;
                throw new RateLimitedError(error.message, retryAfterSeconds, payload.traceId);
            }
            if (response.status >= 500) {
                throw new ServiceUnavailableError(error.message, response.status, payload.traceId);
            }
            throw new ApiClientError({
                code: error.code,
                message: error.message,
                status: response.status,
                ...includeWhenPresent("fieldErrors", error.fieldErrors),
                traceId: payload.traceId
            });
        }
        return payload.data;
    }
    catch (error) {
        throw toApiClientError(error);
    }
    finally {
        clearTimeout(timeout);
        options.signal?.removeEventListener('abort', cancelFromCaller);
    }
}
export const apiClient = {
    get: <T>(path: string, options?: Omit<RequestOptions, 'body' | 'idempotencyKey'>) => request<T>('GET', path, options),
    post: <T>(path: string, body?: JsonObject, options?: Omit<RequestOptions, 'body'>) => request<T>('POST', path, { ...options, ...includeWhenPresent("body", body) }),
    patch: <T>(path: string, body?: JsonObject, options?: Omit<RequestOptions, 'body'>) => request<T>('PATCH', path, { ...options, ...includeWhenPresent("body", body) }),
    put: <T>(path: string, body?: JsonObject, options?: Omit<RequestOptions, 'body'>) => request<T>('PUT', path, { ...options, ...includeWhenPresent("body", body) }),
    delete: <T>(path: string, options?: Omit<RequestOptions, 'body'>) => request<T>('DELETE', path, options)
};
