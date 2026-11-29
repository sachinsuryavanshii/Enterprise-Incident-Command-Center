import { useQuery } from '@tanstack/react-query';
import { incidentApi, unwrap } from '../api/client';

export function useIncidentMetadata(enabled = true) {
  return useQuery({
    queryKey: ['incidents', 'metadata'],
    queryFn: () => unwrap(incidentApi.GET('/api/incidents/metadata')),
    staleTime: 60 * 1000,
    enabled,
  });
}

export function useIncidentSubcategories(category: string, enabled = true) {
  const normalized = category.trim();
  return useQuery({
    queryKey: ['incidents', 'subcategories', normalized],
    queryFn: () =>
      unwrap(
        incidentApi.GET('/api/incidents/subcategories', {
          params: { query: { category: normalized } },
        }),
      ),
    staleTime: 60 * 1000,
    enabled: enabled && normalized.length > 0,
  });
}
