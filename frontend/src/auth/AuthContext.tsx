import { createContext, useCallback, useContext, useEffect, useMemo, useState, type ReactNode } from 'react';
import { useQueryClient } from '@tanstack/react-query';
import { assignmentApi, unwrap } from '../api/client';
import { session, type AuthUser } from '../api/session';

interface AuthContextValue {
  token: string | null;
  user: AuthUser | null;
  isAuthenticated: boolean;
  groups: string[];
  roles: string[];
  hasRole: (role: string) => boolean;
  inGroup: (group: string) => boolean;
  isAdmin: boolean;
  isItil: boolean;
  isEngineer: boolean;
  isEmployee: boolean;
  isMajorIncidentManager: boolean;
  isProblemManager: boolean;
  canUseCatalog: boolean;
  canCreateIncident: boolean;
  login: (email: string, password: string) => Promise<AuthUser>;
  logout: () => void;
}

const AuthContext = createContext<AuthContextValue | null>(null);

export function AuthProvider({ children }: { children: ReactNode }) {
  const queryClient = useQueryClient();
  const [token, setToken] = useState<string | null>(() => session.getToken());
  const [user, setUser] = useState<AuthUser | null>(() => session.getUser());

  const logout = useCallback(() => {
    session.clear();
    setToken(null);
    setUser(null);
    queryClient.clear();
  }, [queryClient]);

  useEffect(() => {
    session.onUnauthorized(() => {
      setToken(null);
      setUser(null);
      queryClient.clear();
    });
    return () => session.onUnauthorized(null);
  }, [queryClient]);

  const login = useCallback(async (email: string, password: string) => {
    const res = await unwrap(
      assignmentApi.POST('/api/auth/login', {
        body: { email: email.trim(), password },
      }),
    );
    if (!res.token || !res.user) {
      throw new Error('Invalid login response from server');
    }
    session.setSession(res.token, res.user);
    setToken(res.token);
    setUser(res.user);
    queryClient.clear();
    return res.user;
  }, [queryClient]);

  const value = useMemo<AuthContextValue>(() => {
    const roles = user?.roles ?? [];
    const groups = user?.groups ?? (user?.group ? [user.group] : []);
    const hasRole = (role: string) => roles.some((r) => r.toLowerCase() === role.toLowerCase());
    const inGroup = (group: string) =>
      groups.some((g) => g.toLowerCase() === group.toLowerCase()) ||
      user?.group?.toLowerCase() === group.toLowerCase();

    const isAdmin =
      inGroup('Administration_ICC') ||
      (hasRole('itil') && hasRole('major_incident_manager') && hasRole('problem_manager'));
    const isItil = hasRole('itil');
    const isEngineer = isItil && !isAdmin;
    const isEmployee = !isItil;

    return {
      token,
      user,
      isAuthenticated: Boolean(token && user && groups.length > 0 && roles.length > 0),
      groups,
      roles,
      hasRole,
      inGroup,
      isAdmin,
      isItil,
      isEngineer,
      isEmployee,
      isMajorIncidentManager: hasRole('major_incident_manager'),
      isProblemManager: hasRole('problem_manager'),
      canUseCatalog: hasRole('catalog') || isItil,
      canCreateIncident: hasRole('catalog') || isItil,
      login,
      logout,
    };
  }, [token, user, login, logout]);

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth(): AuthContextValue {
  const ctx = useContext(AuthContext);
  if (!ctx) throw new Error('useAuth must be used inside AuthProvider');
  return ctx;
}
