import type { AuthSession, AuthSessionSnapshot } from './authSession.types';

type SessionListener = () => void;

let currentSession: AuthSession | null = null;
const listeners = new Set<SessionListener>();

export function emitSessionChange(): void {
  listeners.forEach((listener) => listener());
}

export function getCurrentSession(): AuthSession | null {
  return currentSession;
}

export function setInMemorySession(session: AuthSession | null): void {
  currentSession = session;
}

export function getSessionSnapshot(): AuthSessionSnapshot {
  return {
    session: currentSession,
    status: currentSession ? 'signedIn' : 'signedOut',
  };
}

export function subscribeToSession(listener: SessionListener): () => void {
  listeners.add(listener);
  return () => {
    listeners.delete(listener);
  };
}
