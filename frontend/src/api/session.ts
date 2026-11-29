import type { components } from './generated/assignment';

export type AuthUser = components['schemas']['UserResponse'];

const STORAGE_KEY = 'icc.session.v2';

interface StoredSession {
  token: string;
  user: AuthUser;
}

function readStored(): StoredSession | null {
  try {
    sessionStorage.removeItem('icc.session.v1');
    const raw = sessionStorage.getItem(STORAGE_KEY);
    if (!raw) return null;
    const parsed = JSON.parse(raw) as StoredSession;
    return parsed?.token && parsed?.user ? parsed : null;
  } catch {
    return null;
  }
}

let cached: StoredSession | null = readStored();
let unauthorizedHandler: (() => void) | null = null;

export const session = {
  getToken: (): string | null => cached?.token ?? null,
  getUser: (): AuthUser | null => cached?.user ?? null,
  setSession: (token: string, user: AuthUser): void => {
    cached = { token, user };
    try {
      sessionStorage.setItem(STORAGE_KEY, JSON.stringify(cached));
    } catch {
      /* ignore storage errors */
    }
  },
  setToken: (value: string | null): void => {
    if (!value) {
      session.clear();
    } else if (cached) {
      cached = { ...cached, token: value };
    }
  },
  clear: (): void => {
    cached = null;
    try {
      sessionStorage.removeItem(STORAGE_KEY);
    } catch {
      /* ignore */
    }
  },
  onUnauthorized: (handler: (() => void) | null): void => {
    unauthorizedHandler = handler;
  },
  notifyUnauthorized: (): void => {
    session.clear();
    unauthorizedHandler?.();
  },
};
