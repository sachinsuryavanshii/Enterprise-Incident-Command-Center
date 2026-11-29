import { useNavigate } from 'react-router-dom';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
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
  Typography,
} from '@mui/material';
import { AlertTriangle, CheckCircle2, CloudCog, RefreshCw, ShieldCheck, Wifi, XCircle } from 'lucide-react';
import { incidentApi, unwrap } from '../../api/client';
import { PageHeader } from '../../components/PageHeader';
import { ApiErrorAlert } from '../../components/ApiErrorAlert';
import { KpiCard } from '../../components/Charts';
import { formatDateTime } from '../../utils/format';

export function ServiceNowPage() {
  const navigate = useNavigate();
  const queryClient = useQueryClient();

  const statusQuery = useQuery({
    queryKey: ['servicenow', 'status'],
    queryFn: () => unwrap(incidentApi.GET('/api/incidents/servicenow/status')),
  });

  const recentQuery = useQuery({
    queryKey: ['servicenow', 'recent'],
    refetchInterval: 10000,
    queryFn: () => unwrap(incidentApi.GET('/api/incidents/servicenow/recent', { params: { query: { limit: 15 } } })),
  });

  const errorsQuery = useQuery({
    queryKey: ['servicenow', 'errors'],
    refetchInterval: 15000,
    queryFn: () => unwrap(incidentApi.GET('/api/incidents/servicenow/errors')),
  });

  const testMutation = useMutation({
    mutationFn: () => unwrap(incidentApi.POST('/api/incidents/servicenow/test')),
    onSuccess: (res) => {
      if (res.connected) {
        void recentQuery.refetch();
      }
    },
  });

  const pollMutation = useMutation({
    mutationFn: () => unwrap(incidentApi.POST('/api/incidents/servicenow/poll')),
    onSuccess: () => {
      void recentQuery.refetch();
      void errorsQuery.refetch();
      void queryClient.invalidateQueries({ queryKey: ['incidents'] });
      void queryClient.invalidateQueries({ queryKey: ['dashboard'] });
    },
  });

  const status = statusQuery.data;
  const testRes = testMutation.data;
  const pollRes = pollMutation.data;
  const recent = recentQuery.data ?? [];
  const syncErrors = errorsQuery.data ?? [];
  const syncedAt = recentQuery.dataUpdatedAt ? new Date(recentQuery.dataUpdatedAt).toISOString() : undefined;

  return (
    <Box>
      <PageHeader
        title="ServiceNow Two-Way Integration"
        subtitle="Verify REST Table API connectivity, trigger sys_updated_on polling & failed-sync retries, and inspect live records in React."
        actions={
          <>
            <Chip
              size="small"
              color="success"
              variant="outlined"
              label={`Last Synced: ${formatDateTime(syncedAt)}`}
              sx={{ alignSelf: 'center' }}
            />
            <Button
              variant="outlined"
              startIcon={<RefreshCw size={16} />}
              disabled={pollMutation.isPending}
              onClick={() => pollMutation.mutate()}
            >
              {pollMutation.isPending ? 'Polling & Retrying...' : 'Poll & Retry Sync'}
            </Button>
            <Button
              variant="contained"
              startIcon={<Wifi size={16} />}
              disabled={testMutation.isPending}
              onClick={() => testMutation.mutate()}
            >
              {testMutation.isPending ? 'Testing Connection...' : 'Test Live Connection'}
            </Button>
          </>
        }
      />

      {(statusQuery.isLoading || recentQuery.isLoading) && <LinearProgress sx={{ mb: 2 }} />}
      <ApiErrorAlert error={statusQuery.error ?? testMutation.error ?? pollMutation.error ?? recentQuery.error} />

      {testRes && (
        <Alert
          severity={testRes.connected ? 'success' : 'error'}
          icon={testRes.connected ? <CheckCircle2 size={20} /> : <XCircle size={20} />}
          sx={{ mb: 3 }}
        >
          <strong>{testRes.connected ? 'Connected' : 'Connection Failed'}:</strong> {testRes.message}
          {' · '}Latency: {testRes.latencyMs} ms · Mode: {testRes.mockMode ? 'Mock' : 'Live REST'}
        </Alert>
      )}

      {pollRes && (
        <Alert severity="info" sx={{ mb: 3 }}>
          <strong>Sync Cycle Complete:</strong> Polled {pollRes.polledCount ?? 0} ServiceNow update(s) · Updated{' '}
          {pollRes.updatedCount ?? 0} · Created {pollRes.createdCount ?? 0} · Retried {pollRes.retriedCount ?? 0}
          {(pollRes.syncedNumbers?.length ?? 0) > 0 && ` (${pollRes.syncedNumbers?.join(', ')})`}
        </Alert>
      )}

      <Grid container spacing={2.5} sx={{ mb: 3 }}>
        <Grid size={{ xs: 12, sm: 6, lg: 3 }}>
          <KpiCard
            label="Integration Status"
            value={status?.enabled ? 'Enabled' : 'Disabled'}
            subtitle={status?.mockMode ? 'Mock mode active' : 'Live ServiceNow PDI'}
            icon={<CloudCog size={22} />}
            accentColor={status?.enabled ? '#059669' : '#64748b'}
          />
        </Grid>
        <Grid size={{ xs: 12, sm: 6, lg: 3 }}>
          <KpiCard
            label="Authentication"
            value={status?.authMode ?? '—'}
            subtitle={status?.credentialsConfigured ? 'Credentials configured' : 'Missing credentials'}
            icon={<ShieldCheck size={22} />}
            accentColor="#1e40af"
          />
        </Grid>
        <Grid size={{ xs: 12, sm: 12, lg: 6 }}>
          <Paper sx={{ p: 2.5, height: '100%', display: 'flex', flexDirection: 'column', justifyContent: 'center' }}>
            <Typography variant="caption" color="text.secondary" sx={{ fontWeight: 600, textTransform: 'uppercase' }}>
              Configured ServiceNow API Endpoint
            </Typography>
            <Stack direction="row" spacing={2} sx={{ justifyContent: 'space-between', alignItems: 'center', mt: 1 }}>
              <Typography variant="h6" sx={{ wordBreak: 'break-all' }}>
                {status?.instanceUrl || 'Not configured'}
              </Typography>
              <Chip size="small" color={syncErrors.length === 0 ? 'success' : 'warning'} label={`${syncErrors.length} Pending Errors`} />
            </Stack>
          </Paper>
        </Grid>
      </Grid>

      <Paper sx={{ overflow: 'hidden', mb: 3 }}>
        <Stack direction="row" sx={{ justifyContent: 'space-between', alignItems: 'center', px: 3, py: 2 }}>
          <Box>
            <Typography variant="h6">Live ServiceNow Incidents (Table API)</Typography>
            <Typography variant="caption" color="text.secondary">
              Fetched directly via Spring Boot API from ServiceNow Table API
            </Typography>
          </Box>
          <Chip size="small" label={`${recent.length} records`} variant="outlined" />
        </Stack>

        <Box sx={{ overflowX: 'auto' }}>
          <Table size="small">
            <TableHead>
              <TableRow>
                <TableCell>Number</TableCell>
                <TableCell>Short Description</TableCell>
                <TableCell>State</TableCell>
                <TableCell>Priority</TableCell>
                <TableCell>Category</TableCell>
                <TableCell>Subcategory</TableCell>
                <TableCell>Updated On (UTC)</TableCell>
                <TableCell align="right">Details</TableCell>
              </TableRow>
            </TableHead>
            <TableBody>
              {recent.map((row) => (
                <TableRow
                  key={row.sysId}
                  hover
                  onClick={() => row.sysId && navigate(`/incidents/${row.sysId}`)}
                  sx={{ cursor: row.sysId ? 'pointer' : 'default' }}
                >
                  <TableCell sx={{ fontWeight: 700, whiteSpace: 'nowrap', color: 'primary.main' }}>{row.number}</TableCell>
                  <TableCell sx={{ maxWidth: 280, overflow: 'hidden', textOverflow: 'ellipsis', whiteSpace: 'nowrap' }}>
                    {row.shortDescription}
                  </TableCell>
                  <TableCell>
                    <Chip size="small" label={row.stateLabel || row.state} variant="outlined" />
                  </TableCell>
                  <TableCell>{row.priority ? `P${row.priority}` : '—'}</TableCell>
                  <TableCell>{row.category || '—'}</TableCell>
                  <TableCell>{row.subcategoryLabel || row.subcategory || '—'}</TableCell>
                  <TableCell sx={{ whiteSpace: 'nowrap' }}>{row.updatedOn || '—'}</TableCell>
                  <TableCell align="right">
                    {row.sysId && (
                      <Button size="small" onClick={() => navigate(`/incidents/${row.sysId}`)}>
                        Inspect
                      </Button>
                    )}
                  </TableCell>
                </TableRow>
              ))}
              {!recentQuery.isLoading && recent.length === 0 && (
                <TableRow>
                  <TableCell colSpan={8} align="center" sx={{ py: 5, color: 'text.secondary' }}>
                    No records returned. Click "Test Live Connection" to verify ServiceNow PDI is awake.
                  </TableCell>
                </TableRow>
              )}
            </TableBody>
          </Table>
        </Box>
      </Paper>

      <Paper sx={{ overflow: 'hidden' }}>
        <Stack direction="row" spacing={1} sx={{ alignItems: 'center', px: 3, py: 2 }}>
          <AlertTriangle size={18} color="#d97706" />
          <Typography variant="h6">Sync Retry & Error Log ({syncErrors.length})</Typography>
        </Stack>
        <Box sx={{ overflowX: 'auto' }}>
          <Table size="small">
            <TableHead>
              <TableRow>
                <TableCell>Entity</TableCell>
                <TableCell>Incident #</TableCell>
                <TableCell>Operation</TableCell>
                <TableCell>Retries</TableCell>
                <TableCell>Error</TableCell>
              </TableRow>
            </TableHead>
            <TableBody>
              {syncErrors.map((err) => (
                <TableRow key={err.id} hover>
                  <TableCell>{err.entityType}</TableCell>
                  <TableCell sx={{ fontWeight: 600 }}>{err.incidentNumber ?? err.snSysId ?? '—'}</TableCell>
                  <TableCell>{err.operation}</TableCell>
                  <TableCell>{err.retryCount ?? 0}</TableCell>
                  <TableCell sx={{ maxWidth: 420, wordBreak: 'break-word' }}>{err.errorMessage}</TableCell>
                </TableRow>
              ))}
              {!errorsQuery.isLoading && syncErrors.length === 0 && (
                <TableRow>
                  <TableCell colSpan={5} align="center" sx={{ py: 4, color: 'text.secondary' }}>
                    No unresolved sync errors.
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
