import { useMemo } from 'react';
import { useQuery } from '@tanstack/react-query';
import { assignmentApi, unwrap } from '../api/client';
import { useAuth } from '../auth/AuthContext';

export function useDirectory() {
  const { isAuthenticated } = useAuth();

  const teamsQuery = useQuery({
    queryKey: ['teams'],
    queryFn: () => unwrap(assignmentApi.GET('/api/teams')),
    enabled: isAuthenticated,
    staleTime: 5 * 60 * 1000,
  });

  const usersQuery = useQuery({
    queryKey: ['users'],
    queryFn: () => unwrap(assignmentApi.GET('/api/users')),
    enabled: isAuthenticated,
    staleTime: 5 * 60 * 1000,
  });

  const teams = teamsQuery.data ?? [];
  const users = usersQuery.data ?? [];

  const teamMap = useMemo(() => {
    const map = new Map<string, string>();
    for (const t of teams) {
      if (t.name) {
        if (t.id) map.set(t.id, t.name);
        if (t.snGroupSysId) map.set(t.snGroupSysId, t.name);
      }
    }
    return map;
  }, [teams]);

  const userMap = useMemo(() => {
    const map = new Map<string, { fullName?: string; groupSysId?: string; group?: string }>();
    for (const u of users) {
      if (u.id) map.set(u.id, u);
    }
    return map;
  }, [users]);

  return {
    teams,
    supportTeams: teams.filter((t) => t.supportGroup),
    users,
    isLoading: teamsQuery.isLoading || usersQuery.isLoading,
    teamName: (id?: string | null) => (!id ? '—' : teamMap.get(id) ?? id),
    userName: (id?: string | null) => {
      if (!id) return 'Unassigned';
      const u = userMap.get(id);
      return u?.fullName ?? id;
    },
  };
}
