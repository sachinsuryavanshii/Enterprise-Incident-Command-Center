import { useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import {
  Alert,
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
  ToggleButton,
  ToggleButtonGroup,
  Typography,
} from '@mui/material';
import { AlertOctagon, CheckCircle2, FileSearch, Flame, RefreshCw, Ticket, Users } from 'lucide-react';
import { dashboardApi, incidentApi, majorIncidentApi, unwrap } from '../../api/client';
import { useAuth } from '../../auth/AuthContext';
import { PageHeader } from '../../components/PageHeader';
import { ApiErrorAlert } from '../../components/ApiErrorAlert';
import { HorizontalBarChart, KpiCard, PriorityDonutChart, TrendAreaChart } from '../../components/Charts';
import { MajorProposalQueueCard } from '../../components/MajorProposalQueueCard';
import {
  IncidentStateChip,
  MajorIncidentStatusChip,
  PriorityChip,
  SyncStatusChip,
} from '../../components/StatusChips';
import { useDirectory } from '../../hooks/useDirectory';
import { formatDateTime } from '../../utils/format';

export function AdminDashboard() {
  const navigate = useNavigate();
  const queryClient = useQueryClient();
  const { isMajorIncidentManager } = useAuth();
  const { teamName, userName } = useDirectory();
  const [days, setDays] = useState<number>(7);

  const summaryQuery = useQuery({
    queryKey: ['dashboard', 'summary'],
    refetchInterval: 10000,
    queryFn: () => unwrap(dashboardApi.GET('/api/dashboard/summary')),
  });

  const trendsQuery = useQuery({
    queryKey: ['dashboard', 'trends', days],
    refetchInterval: 15000,
    queryFn: () => unwrap(dashboardApi.GET('/api/dashboard/trends', { params: { query: { days } } })),
  });

  const recentIncidentsQuery = useQuery({
    queryKey: ['incidents', 'all', 'dashboard-recent'],
    refetchInterval: 10000,
    queryFn: () =>
      unwrap(incidentApi.GET('/api/incidents', { params: { query: { scope: 'all', page: 0, size: 6 } } })),
  });

  const majorIncidentsQuery = useQuery({
    queryKey: ['major-incidents', 'dashboard-recent'],
    refetchInterval: 10000,
    queryFn: () => unwrap(majorIncidentApi.GET('/api/major-incidents', { params: { query: { page: 0, size: 5 } } })),
  });

  const summary = summaryQuery.data;
  const inc = summary?.incidents;
  const mi = summary?.majorIncidents;
  const prb = summary?.problems;
  const unavailable = summary?.unavailable ?? [];

  const byStateItems = [
    { label: 'New', value: inc?.byState?.NEW ?? 0, color: '#0284c7' },
    { label: 'In Progress', value: inc?.byState?.IN_PROGRESS ?? 0, color: '#d97706' },
    { label: 'Resolved', value: inc?.byState?.RESOLVED ?? 0, color: '#059669' },
    { label: 'Closed', value: inc?.byState?.CLOSED ?? 0, color: '#64748b' },
  ];

  const byPriorityItems = [
    { label: 'P1 · Critical', value: inc?.byPriority?.['1'] ?? 0, color: '#dc2626' },
    { label: 'P2 · High', value: inc?.byPriority?.['2'] ?? 0, color: '#ea580c' },
    { label: 'P3 · Moderate', value: inc?.byPriority?.['3'] ?? 0, color: '#ca8a04' },
    { label: 'P4 · Low', value: inc?.byPriority?.['4'] ?? 0, color: '#0284c7' },
    { label: 'P5 · Planning', value: inc?.byPriority?.['5'] ?? 0, color: '#64748b' },
  ];

  const trendData = (trendsQuery.data?.daily ?? []).map((d) => ({
    date: d.date ?? '',
    created: d.created ?? 0,
    resolved: d.resolved ?? 0,
  }));

  const loading = summaryQuery.isLoading || trendsQuery.isLoading;

  return (
    <Box>
      <PageHeader
        title="Executive Command Dashboard"
        subtitle="Cross-service operational health, incident trends, major war rooms, RCA progress, and directory governance."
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
                void trendsQuery.refetch();
                void recentIncidentsQuery.refetch();
                void majorIncidentsQuery.refetch();
                if (isMajorIncidentManager) void queryClient.invalidateQueries({ queryKey: ['major-proposals'] });
              }}
            >
              Refresh
            </Button>
            <Button variant="outlined" startIcon={<Users size={16} />} onClick={() => navigate('/admin/users-groups')}>
              Users & Groups
            </Button>
            <Button variant="contained" onClick={() => navigate('/servicenow')}>
              ServiceNow Sync
            </Button>
          </>
        }
      />

      {loading && <LinearProgress sx={{ mb: 2, borderRadius: 1 }} />}
      <ApiErrorAlert error={summaryQuery.error ?? trendsQuery.error} />

      {unavailable.length > 0 && (
        <Alert severity="warning" sx={{ mb: 3 }}>
          Partial dashboard data: downstream service(s) temporarily unavailable ({unavailable.join(', ')}).
        </Alert>
      )}

      {/* KPI Row */}
      <Grid container spacing={2.5} sx={{ mb: 3 }}>
        <Grid size={{ xs: 12, sm: 6, lg: 3 }}>
          <KpiCard
            label="Open Incidents"
            value={inc?.open ?? '—'}
            subtitle={`${inc?.total ?? 0} total recorded`}
            icon={<Ticket size={22} />}
            accentColor="#1e40af"
          />
        </Grid>
        <Grid size={{ xs: 12, sm: 6, lg: 3 }}>
          <KpiCard
            label="Critical (P1) Open"
            value={inc?.criticalOpen ?? '—'}
            subtitle={`${inc?.resolvedToday ?? 0} resolved today`}
            icon={<Flame size={22} />}
            accentColor="#dc2626"
          />
        </Grid>
        <Grid size={{ xs: 12, sm: 6, lg: 3 }}>
          <KpiCard
            label="Active Major Incidents"
            value={mi?.active ?? '—'}
            subtitle={`${mi?.total ?? 0} total declared`}
            icon={<AlertOctagon size={22} />}
            accentColor="#d97706"
          />
        </Grid>
        <Grid size={{ xs: 12, sm: 6, lg: 3 }}>
          <KpiCard
            label="Open Problems & RCA"
            value={prb?.open ?? '—'}
            subtitle={`${prb?.openActions ?? 0} open corrective actions`}
            icon={<FileSearch size={22} />}
            accentColor="#059669"
          />
        </Grid>
      </Grid>

      {/* Main Charts Row */}
      <Grid container spacing={2.5} sx={{ mb: 3 }}>
        <Grid size={{ xs: 12, lg: 8 }}>
          <Paper sx={{ p: 3, height: '100%' }}>
            <Stack direction="row" sx={{ justifyContent: 'space-between', alignItems: 'center', mb: 2 }}>
              <Box>
                <Typography variant="h6">Incident Volume Trend</Typography>
                <Typography variant="caption" color="text.secondary">
                  Daily created vs resolved incidents
                </Typography>
              </Box>
              <ToggleButtonGroup
                size="small"
                exclusive
                value={days}
                onChange={(_, val) => {
                  if (val) setDays(val);
                }}
              >
                <ToggleButton value={7}>7D</ToggleButton>
                <ToggleButton value={30}>30D</ToggleButton>
              </ToggleButtonGroup>
            </Stack>
            <TrendAreaChart data={trendData} />
          </Paper>
        </Grid>

        <Grid size={{ xs: 12, lg: 4 }}>
          <Paper sx={{ p: 3, height: '100%' }}>
            <Typography variant="h6" sx={{ mb: 0.5 }}>
              Incidents by Priority
            </Typography>
            <Typography variant="caption" color="text.secondary" sx={{ display: 'block', mb: 2.5 }}>
              Auto-calculated by ServiceNow Priority Data Lookup
            </Typography>
            <PriorityDonutChart items={byPriorityItems} />
          </Paper>
        </Grid>
      </Grid>

      {/* Secondary Breakdown Row */}
      <Grid container spacing={2.5} sx={{ mb: 3 }}>
        <Grid size={{ xs: 12, md: 6 }}>
          <Paper sx={{ p: 3, height: '100%' }}>
            <Typography variant="h6" sx={{ mb: 0.5 }}>
              Incident Lifecycle States
            </Typography>
            <Typography variant="caption" color="text.secondary" sx={{ display: 'block', mb: 2.5 }}>
              Current distribution across NEW, IN_PROGRESS, RESOLVED, CLOSED
            </Typography>
            <HorizontalBarChart items={byStateItems} />
          </Paper>
        </Grid>

        <Grid size={{ xs: 12, md: 6 }}>
          <Paper sx={{ p: 3, height: '100%' }}>
            <Typography variant="h6" sx={{ mb: 0.5 }}>
              Major Incidents & RCA Pipeline
            </Typography>
            <Typography variant="caption" color="text.secondary" sx={{ display: 'block', mb: 2.5 }}>
              Escalation and post-incident review status
            </Typography>
            <HorizontalBarChart
              items={[
                { label: 'MI · Declared', value: mi?.byStatus?.DECLARED ?? 0, color: '#dc2626' },
                { label: 'MI · Mitigating', value: mi?.byStatus?.MITIGATING ?? 0, color: '#d97706' },
                { label: 'MI · Resolved', value: mi?.byStatus?.RESOLVED ?? 0, color: '#059669' },
                {
                  label: 'Problem · New / Assess',
                  value: (prb?.byStatus?.New ?? 0) + (prb?.byStatus?.Assess ?? 0),
                  color: '#0284c7',
                },
                {
                  label: 'Problem · RCA / Fix',
                  value: (prb?.byStatus?.['Root Cause Analysis'] ?? 0) + (prb?.byStatus?.['Fix in Progress'] ?? 0),
                  color: '#7c3aed',
                },
                {
                  label: 'Problem · Resolved / Closed',
                  value: (prb?.byStatus?.Resolved ?? 0) + (prb?.byStatus?.Closed ?? 0),
                  color: '#64748b',
                },
              ]}
            />
          </Paper>
        </Grid>
      </Grid>

      {/* Major Incident Proposals Card (Review Queue for major_incident_manager) */}
      <MajorProposalQueueCard showQueueLink pageSize={10} />

      {/* Recent Incidents & Major Incidents */}
      <Grid container spacing={2.5}>
        <Grid size={{ xs: 12, lg: 7 }}>
          <Paper sx={{ overflow: 'hidden' }}>
            <Stack direction="row" sx={{ justifyContent: 'space-between', alignItems: 'center', px: 3, py: 2 }}>
              <Typography variant="h6">Recent Incidents</Typography>
              <Button size="small" onClick={() => navigate('/incidents')}>
                View all
              </Button>
            </Stack>
            <Box sx={{ overflowX: 'auto' }}>
              <Table size="small">
                <TableHead>
                  <TableRow>
                    <TableCell>Number</TableCell>
                    <TableCell>Summary</TableCell>
                    <TableCell>Category</TableCell>
                    <TableCell>Subcategory</TableCell>
                    <TableCell>Priority</TableCell>
                    <TableCell>State</TableCell>
                    <TableCell>Group</TableCell>
                    <TableCell>Sync Status</TableCell>
                  </TableRow>
                </TableHead>
                <TableBody>
                  {(recentIncidentsQuery.data?.items ?? []).map((row) => (
                    <TableRow
                      key={row.id}
                      hover
                      onClick={() => navigate(`/incidents/${row.id}`)}
                      sx={{ cursor: 'pointer' }}
                    >
                      <TableCell sx={{ fontWeight: 700, whiteSpace: 'nowrap' }}>{row.number}</TableCell>
                      <TableCell sx={{ maxWidth: 220, overflow: 'hidden', textOverflow: 'ellipsis', whiteSpace: 'nowrap' }}>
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
                      <TableCell>{row.assignedGroupName || teamName(row.assignedGroupSysId)}</TableCell>
                      <TableCell>
                        <SyncStatusChip status={row.syncStatus} />
                      </TableCell>
                    </TableRow>
                  ))}
                  {!recentIncidentsQuery.isLoading && (recentIncidentsQuery.data?.items ?? []).length === 0 && (
                    <TableRow>
                      <TableCell colSpan={8} align="center" sx={{ py: 4, color: 'text.secondary' }}>
                        No incidents recorded yet.
                      </TableCell>
                    </TableRow>
                  )}
                </TableBody>
              </Table>
            </Box>
          </Paper>
        </Grid>

        <Grid size={{ xs: 12, lg: 5 }}>
          <Paper sx={{ overflow: 'hidden' }}>
            <Stack direction="row" sx={{ justifyContent: 'space-between', alignItems: 'center', px: 3, py: 2 }}>
              <Typography variant="h6">Major Incidents</Typography>
              <Button size="small" onClick={() => navigate('/major-incidents')}>
                Manage
              </Button>
            </Stack>
            <Box sx={{ overflowX: 'auto' }}>
              <Table size="small">
                <TableHead>
                  <TableRow>
                    <TableCell>Summary</TableCell>
                    <TableCell>Commander</TableCell>
                    <TableCell>Status</TableCell>
                    <TableCell>Declared</TableCell>
                  </TableRow>
                </TableHead>
                <TableBody>
                  {(majorIncidentsQuery.data?.items ?? []).map((row) => (
                    <TableRow
                      key={row.id}
                      hover
                      onClick={() => navigate(`/major-incidents/${row.id}`)}
                      sx={{ cursor: 'pointer' }}
                    >
                      <TableCell sx={{ maxWidth: 180, overflow: 'hidden', textOverflow: 'ellipsis', whiteSpace: 'nowrap' }}>
                        {row.majorIncidentNumber ? `${row.majorIncidentNumber} · ` : ''}{row.summary}
                      </TableCell>
                      <TableCell>{row.commanderName || userName(row.commanderSysId)}</TableCell>
                      <TableCell>
                        <MajorIncidentStatusChip status={row.status} />
                      </TableCell>
                      <TableCell sx={{ whiteSpace: 'nowrap' }}>{formatDateTime(row.declaredAt)}</TableCell>
                    </TableRow>
                  ))}
                  {!majorIncidentsQuery.isLoading && (majorIncidentsQuery.data?.items ?? []).length === 0 && (
                    <TableRow>
                      <TableCell colSpan={4} align="center" sx={{ py: 4, color: 'text.secondary' }}>
                        <Stack spacing={0.5} sx={{ alignItems: 'center' }}>
                          <CheckCircle2 size={20} color="#059669" />
                          <Typography variant="body2">No major incidents declared.</Typography>
                        </Stack>
                      </TableCell>
                    </TableRow>
                  )}
                </TableBody>
              </Table>
            </Box>
          </Paper>
        </Grid>
      </Grid>
    </Box>
  );
}
