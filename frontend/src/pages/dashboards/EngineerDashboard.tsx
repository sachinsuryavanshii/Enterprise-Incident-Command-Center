import { useNavigate } from 'react-router-dom';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import {
  Box,
  Button,
  Chip,
  Grid,
  LinearProgress,
  Paper,
  Stack,
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableRow,
  Typography,
} from '@mui/material';
import { Check, CheckCircle2, Cloud, Inbox, RefreshCw, Wrench } from 'lucide-react';
import { incidentApi, unwrap } from '../../api/client';
import { useAuth } from '../../auth/AuthContext';
import { useDirectory } from '../../hooks/useDirectory';
import { PageHeader } from '../../components/PageHeader';
import { ApiErrorAlert } from '../../components/ApiErrorAlert';
import { HorizontalBarChart, KpiCard } from '../../components/Charts';
import { MajorProposalQueueCard } from '../../components/MajorProposalQueueCard';
import { IncidentStateChip, PriorityChip, SyncStatusChip } from '../../components/StatusChips';
import { formatDateTime } from '../../utils/format';

export function EngineerDashboard() {
  const { user } = useAuth();
  const { teamName, userName } = useDirectory();
  const navigate = useNavigate();
  const queryClient = useQueryClient();

  const summaryQuery = useQuery({
    queryKey: ['incident-summary', 'team'],
    refetchInterval: 8000,
    queryFn: () => unwrap(incidentApi.GET('/api/incidents/summary', { params: { query: { scope: 'team' } } })),
  });

  const teamQueueQuery = useQuery({
    queryKey: ['incidents', 'team', 'engineer-dash'],
    refetchInterval: 8000,
    queryFn: () =>
      unwrap(incidentApi.GET('/api/incidents', { params: { query: { scope: 'team', page: 0, size: 12 } } })),
  });

  const acceptMutation = useMutation({
    mutationFn: (id: string) => unwrap(incidentApi.POST('/api/incidents/{id}/accept', { params: { path: { id } } })),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ['incidents'] });
      void queryClient.invalidateQueries({ queryKey: ['incident-summary'] });
    },
  });

  const summary = summaryQuery.data;
  const items = teamQueueQuery.data?.items ?? [];

  return (
    <Box>
      <PageHeader
        title={`Group Workbench · ${user?.group ?? teamName(user?.groupSysId)}`}
        subtitle="Triage and resolve incidents assigned to your group with live ServiceNow synchronization."
        actions={
          <>
            <Chip
              size="small"
              color="success"
              variant="outlined"
              label={`Last Synced: ${formatDateTime(summary?.syncedAt)}`}
              sx={{ alignSelf: 'center' }}
            />
            <Button
              variant="outlined"
              startIcon={<RefreshCw size={16} />}
              onClick={() => {
                void summaryQuery.refetch();
                void teamQueueQuery.refetch();
              }}
            >
              Refresh
            </Button>
            <Button variant="outlined" onClick={() => navigate('/servicenow')}>
              ServiceNow Sync
            </Button>
            <Button variant="contained" onClick={() => navigate('/incidents')}>
              Group Incidents
            </Button>
          </>
        }
      />

      {(teamQueueQuery.isLoading || summaryQuery.isLoading) && <LinearProgress sx={{ mb: 2 }} />}
      <ApiErrorAlert error={teamQueueQuery.error ?? summaryQuery.error ?? acceptMutation.error} />

      <MajorProposalQueueCard showQueueLink pageSize={10} />

      <Grid container spacing={2.5} sx={{ mb: 3 }}>
        <Grid size={{ xs: 12, sm: 6, lg: 3 }}>
          <KpiCard
            label="Group New Queue"
            value={summary?.newCount ?? 0}
            subtitle="Ready to accept"
            icon={<Inbox size={22} />}
            accentColor="#0284c7"
          />
        </Grid>
        <Grid size={{ xs: 12, sm: 6, lg: 3 }}>
          <KpiCard
            label="My Active Work"
            value={summary?.myActiveCount ?? 0}
            subtitle="In progress by you"
            icon={<Wrench size={22} />}
            accentColor="#d97706"
          />
        </Grid>
        <Grid size={{ xs: 12, sm: 6, lg: 3 }}>
          <KpiCard
            label="Resolved / Closed"
            value={summary?.resolvedCount ?? 0}
            subtitle="In your group"
            icon={<CheckCircle2 size={22} />}
            accentColor="#059669"
          />
        </Grid>
        <Grid size={{ xs: 12, sm: 6, lg: 3 }}>
          <KpiCard
            label="Total Group Incidents"
            value={summary?.total ?? items.length}
            subtitle="Live from ServiceNow"
            icon={<Cloud size={22} />}
            accentColor="#1e40af"
          />
        </Grid>
      </Grid>

      <Grid container spacing={2.5} sx={{ mb: 3 }}>
        <Grid size={{ xs: 12, md: 6 }}>
          <Paper sx={{ p: 3 }}>
            <Typography variant="h6" sx={{ mb: 2 }}>
              Group Queue by State
            </Typography>
            <HorizontalBarChart
              items={[
                { label: 'New', value: summary?.byState?.NEW ?? 0, color: '#0284c7' },
                { label: 'In Progress', value: summary?.byState?.IN_PROGRESS ?? 0, color: '#d97706' },
                { label: 'Resolved', value: summary?.byState?.RESOLVED ?? 0, color: '#059669' },
                { label: 'Closed', value: summary?.byState?.CLOSED ?? 0, color: '#64748b' },
              ]}
            />
          </Paper>
        </Grid>
        <Grid size={{ xs: 12, md: 6 }}>
          <Paper sx={{ p: 3 }}>
            <Typography variant="h6" sx={{ mb: 2 }}>
              Group Queue by Priority
            </Typography>
            <HorizontalBarChart
              items={[
                { label: 'P1 · Critical', value: summary?.byPriority?.['1'] ?? 0, color: '#dc2626' },
                { label: 'P2 · High', value: summary?.byPriority?.['2'] ?? 0, color: '#ea580c' },
                { label: 'P3 · Moderate', value: summary?.byPriority?.['3'] ?? 0, color: '#ca8a04' },
                {
                  label: 'P4–P5 · Low',
                  value: (summary?.byPriority?.['4'] ?? 0) + (summary?.byPriority?.['5'] ?? 0),
                  color: '#0284c7',
                },
              ]}
            />
          </Paper>
        </Grid>
      </Grid>

      <Paper sx={{ overflow: 'hidden' }}>
        <Stack direction="row" sx={{ justifyContent: 'space-between', alignItems: 'center', px: 3, py: 2 }}>
          <Typography variant="h6">Group Incident Queue ({items.length})</Typography>
          <Button size="small" onClick={() => navigate('/incidents')}>
            Open full table
          </Button>
        </Stack>
        <Box sx={{ overflowX: 'auto' }}>
          <Table size="small">
            <TableHead>
              <TableRow>
                <TableCell>Number</TableCell>
                <TableCell>Short Description</TableCell>
                <TableCell>Category</TableCell>
                <TableCell>Subcategory</TableCell>
                <TableCell>Priority</TableCell>
                <TableCell>State</TableCell>
                <TableCell>Assignee</TableCell>
                <TableCell>Sync Status</TableCell>
                <TableCell>Last Synced</TableCell>
                <TableCell align="right">Action</TableCell>
              </TableRow>
            </TableHead>
            <TableBody>
              {items.slice(0, 12).map((row) => (
                <TableRow
                  key={row.id}
                  hover
                  onClick={() => navigate(`/incidents/${row.id}`)}
                  sx={{ cursor: 'pointer' }}
                >
                  <TableCell sx={{ fontWeight: 700, whiteSpace: 'nowrap' }}>{row.number}</TableCell>
                  <TableCell sx={{ maxWidth: 240, overflow: 'hidden', textOverflow: 'ellipsis', whiteSpace: 'nowrap' }}>
                    {row.shortDescription}
                  </TableCell>
                  <TableCell>{row.category || '—'}</TableCell>
                  <TableCell>{row.subcategoryLabel || row.subcategory || '—'}</TableCell>
                  <TableCell>
                    <PriorityChip priority={row.priority} />
                  </TableCell>
                  <TableCell>
                    <IncidentStateChip state={row.state} label={row.stateLabel} />
                  </TableCell>
                  <TableCell>{row.assignedToName || userName(row.assignedToSysId)}</TableCell>
                  <TableCell>
                    <SyncStatusChip status={row.syncStatus} />
                  </TableCell>
                  <TableCell sx={{ whiteSpace: 'nowrap' }}>{formatDateTime(row.lastSyncedAt)}</TableCell>
                  <TableCell align="right" onClick={(e) => e.stopPropagation()}>
                    {row.allowedActions?.includes('ACCEPT') ? (
                      <Button
                        size="small"
                        variant="contained"
                        startIcon={<Check size={14} />}
                        disabled={acceptMutation.isPending}
                        onClick={() => row.id && acceptMutation.mutate(row.id)}
                      >
                        Accept
                      </Button>
                    ) : (
                      <Button size="small" variant="outlined" onClick={() => navigate(`/incidents/${row.id}`)}>
                        Open
                      </Button>
                    )}
                  </TableCell>
                </TableRow>
              ))}
              {!teamQueueQuery.isLoading && items.length === 0 && (
                <TableRow>
                  <TableCell colSpan={10} align="center" sx={{ py: 4, color: 'text.secondary' }}>
                    Your group queue is clear.
                  </TableCell>
                </TableRow>
              )}
            </TableBody>
          </Table>
        </Box>
      </Paper>
    </Box>
  );
}
