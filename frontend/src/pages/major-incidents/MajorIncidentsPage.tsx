import { useState, type FormEvent } from 'react';
import { useNavigate } from 'react-router-dom';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import {
  Alert,
  Box,
  Button,
  Chip,
  Dialog,
  DialogActions,
  DialogContent,
  DialogTitle,
  LinearProgress,
  MenuItem,
  Paper,
  Stack,
  Table,
  TableBody,
  TableCell,
  TableHead,
  TablePagination,
  TableRow,
  TextField,
} from '@mui/material';
import { AlertOctagon, Plus, RefreshCw } from 'lucide-react';
import { incidentApi, majorIncidentApi, unwrap } from '../../api/client';
import { useAuth } from '../../auth/AuthContext';
import { useDirectory } from '../../hooks/useDirectory';
import { PageHeader } from '../../components/PageHeader';
import { ApiErrorAlert } from '../../components/ApiErrorAlert';
import { MajorProposalQueueCard } from '../../components/MajorProposalQueueCard';
import { MajorIncidentStatusChip, SyncStatusChip } from '../../components/StatusChips';
import { formatDateTime } from '../../utils/format';

export function MajorIncidentsPage() {
  const navigate = useNavigate();
  const queryClient = useQueryClient();
  const { isMajorIncidentManager } = useAuth();
  const { users, userName } = useDirectory();

  const [statusFilter, setStatusFilter] = useState('');
  const [page, setPage] = useState(0);
  const [size, setSize] = useState(10);

  const [declareOpen, setDeclareOpen] = useState(false);
  const [incidentId, setIncidentId] = useState('');
  const [summary, setSummary] = useState('');
  const [impactSummary, setImpactSummary] = useState('');
  const [commanderSysId, setCommanderSysId] = useState('');

  const listQuery = useQuery({
    queryKey: ['major-incidents', statusFilter, page, size],
    refetchInterval: 8000,
    queryFn: () =>
      unwrap(
        majorIncidentApi.GET('/api/major-incidents', {
          params: { query: { status: statusFilter || undefined, page, size } },
        }),
      ),
  });

  const eligibleIncidentsQuery = useQuery({
    queryKey: ['incidents', 'all', 'eligible-p1'],
    queryFn: () =>
      unwrap(incidentApi.GET('/api/incidents', { params: { query: { scope: 'all', page: 0, size: 100 } } })),
    enabled: declareOpen,
  });

  const eligibleP1 = (eligibleIncidentsQuery.data?.items ?? []).filter(
    (i) => i.priority === 1 && (i.state === 'NEW' || i.state === 'IN_PROGRESS') && !i.majorIncidentState,
  );

  const declareMutation = useMutation({
    mutationFn: () =>
      unwrap(
        majorIncidentApi.POST('/api/major-incidents', {
          body: {
            incidentId,
            summary: summary.trim(),
            impactSummary: impactSummary.trim(),
            commanderSysId: commanderSysId || undefined,
          },
        }),
      ),
    onSuccess: (created) => {
      void queryClient.invalidateQueries({ queryKey: ['major-incidents'] });
      void queryClient.invalidateQueries({ queryKey: ['incidents'] });
      void queryClient.invalidateQueries({ queryKey: ['dashboard'] });
      setDeclareOpen(false);
      setIncidentId('');
      setSummary('');
      setImpactSummary('');
      if (created.id) navigate(`/major-incidents/${created.id}`);
    },
  });

  const rows = listQuery.data?.items ?? [];
  const total = listQuery.data?.total ?? 0;
  const latestSync = rows[0]?.lastSyncedAt ?? (listQuery.dataUpdatedAt ? new Date(listQuery.dataUpdatedAt).toISOString() : undefined);

  return (
    <Box>
      <PageHeader
        title="Major Incident Command"
        subtitle="Escalate P1 outages, coordinate war-room timelines, and synchronize workflow state live with ServiceNow."
        actions={
          <>
            <Chip
              size="small"
              color="success"
              variant="outlined"
              label={`Last Synced: ${formatDateTime(latestSync)}`}
              sx={{ alignSelf: 'center' }}
            />
            <Button
              variant="outlined"
              startIcon={<RefreshCw size={16} />}
              onClick={() => {
                void listQuery.refetch();
                if (isMajorIncidentManager) void queryClient.invalidateQueries({ queryKey: ['major-proposals'] });
              }}
            >
              Refresh
            </Button>
            <Button
              variant="contained"
              color="secondary"
              startIcon={<Plus size={16} />}
              onClick={() => setDeclareOpen(true)}
            >
              Declare Major Incident
            </Button>
          </>
        }
      />

      <ApiErrorAlert error={listQuery.error} />

      <MajorProposalQueueCard title="Pending Major Incident Proposals" pageSize={25} />

      <Paper sx={{ p: 2, mb: 2.5 }}>
        <Stack direction="row" spacing={2} sx={{ alignItems: 'center' }}>
          <TextField
            select
            size="small"
            label="Filter by Status"
            value={statusFilter}
            onChange={(e) => {
              setStatusFilter(e.target.value);
              setPage(0);
            }}
            sx={{ minWidth: 220 }}
          >
            <MenuItem value="">All Statuses</MenuItem>
            <MenuItem value="DECLARED">Declared</MenuItem>
            <MenuItem value="MITIGATING">Mitigating</MenuItem>
            <MenuItem value="RESOLVED">Resolved</MenuItem>
            <MenuItem value="CLOSED">Closed</MenuItem>
          </TextField>
        </Stack>
      </Paper>

      <Paper sx={{ overflow: 'hidden' }}>
        {listQuery.isLoading && <LinearProgress />}
        <Box sx={{ overflowX: 'auto' }}>
          <Table>
            <TableHead>
              <TableRow>
                <TableCell>MI #</TableCell>
                <TableCell>Incident Number</TableCell>
                <TableCell>Summary</TableCell>
                <TableCell>Commander</TableCell>
                <TableCell>Status</TableCell>
                <TableCell>Sync Status</TableCell>
                <TableCell>Declared At</TableCell>
                <TableCell>Last Synced</TableCell>
              </TableRow>
            </TableHead>
            <TableBody>
              {rows.map((row) => (
                <TableRow
                  key={row.id}
                  hover
                  onClick={() => navigate(`/major-incidents/${row.id}`)}
                  sx={{ cursor: 'pointer' }}
                >
                  <TableCell sx={{ fontWeight: 700, color: 'error.main', whiteSpace: 'nowrap' }}>
                    {row.majorIncidentNumber || '—'}
                  </TableCell>
                  <TableCell sx={{ fontWeight: 700, color: 'secondary.main', whiteSpace: 'nowrap' }}>
                    {row.incidentNumber}
                  </TableCell>
                  <TableCell sx={{ maxWidth: 280, overflow: 'hidden', textOverflow: 'ellipsis', whiteSpace: 'nowrap' }}>
                    {row.summary}
                  </TableCell>
                  <TableCell>{row.commanderName || userName(row.commanderSysId)}</TableCell>
                  <TableCell>
                    <MajorIncidentStatusChip status={row.status} />
                  </TableCell>
                  <TableCell>
                    <SyncStatusChip status={row.syncStatus} />
                  </TableCell>
                  <TableCell sx={{ whiteSpace: 'nowrap' }}>{formatDateTime(row.declaredAt)}</TableCell>
                  <TableCell sx={{ whiteSpace: 'nowrap' }}>{formatDateTime(row.lastSyncedAt)}</TableCell>
                </TableRow>
              ))}
              {!listQuery.isLoading && rows.length === 0 && (
                <TableRow>
                  <TableCell colSpan={8} align="center" sx={{ py: 5, color: 'text.secondary' }}>
                    No major incidents found.
                  </TableCell>
                </TableRow>
              )}
            </TableBody>
          </Table>
        </Box>
        <TablePagination
          component="div"
          count={total}
          page={page}
          onPageChange={(_, p) => setPage(p)}
          rowsPerPage={size}
          onRowsPerPageChange={(e) => {
            setSize(Number(e.target.value));
            setPage(0);
          }}
          rowsPerPageOptions={[10, 20, 50]}
        />
      </Paper>

      <Dialog open={declareOpen} onClose={() => setDeclareOpen(false)} fullWidth maxWidth="sm">
        <DialogTitle>
          <Stack direction="row" spacing={1} sx={{ alignItems: 'center' }}>
            <AlertOctagon size={20} color="#dc2626" />
            <span>Declare Major Incident</span>
          </Stack>
        </DialogTitle>
        <Box
          component="form"
          onSubmit={(e: FormEvent) => {
            e.preventDefault();
            declareMutation.mutate();
          }}
        >
          <DialogContent dividers>
            <Stack spacing={2}>
              <ApiErrorAlert error={declareMutation.error} />
              <Alert severity="info">
                Only active Priority 1 (Impact=1, Urgency=1) incidents without an existing Major Incident can be escalated.
              </Alert>
              <TextField
                select
                label="Select Eligible P1 Incident"
                value={incidentId}
                onChange={(e) => {
                  const val = e.target.value;
                  setIncidentId(val);
                  const chosen = eligibleP1.find((x) => x.id === val || x.snSysId === val);
                  if (chosen && !summary) setSummary(chosen.shortDescription ?? '');
                }}
                required
                fullWidth
              >
                {eligibleP1.map((inc) => (
                  <MenuItem key={inc.id} value={inc.snSysId ?? inc.id ?? ''}>
                    {inc.number} · {inc.shortDescription} ({inc.stateLabel ?? inc.state})
                  </MenuItem>
                ))}
                {eligibleP1.length === 0 && (
                  <MenuItem disabled value="">
                    No unlinked active P1 incidents available
                  </MenuItem>
                )}
              </TextField>

              <TextField
                label="War-Room Summary"
                value={summary}
                onChange={(e) => setSummary(e.target.value)}
                required
                fullWidth
              />
              <TextField
                label="Business Impact Summary"
                value={impactSummary}
                onChange={(e) => setImpactSummary(e.target.value)}
                required
                multiline
                minRows={3}
                fullWidth
              />
              <TextField
                select
                label="Incident Commander (optional)"
                value={commanderSysId}
                onChange={(e) => setCommanderSysId(e.target.value)}
                fullWidth
              >
                <MenuItem value="">Assign to me</MenuItem>
                {users
                  .filter((u) => u.group !== 'Employee_ICC')
                  .map((u) => (
                    <MenuItem key={u.id} value={u.id ?? ''}>
                      {u.fullName} ({u.group})
                    </MenuItem>
                  ))}
              </TextField>
            </Stack>
          </DialogContent>
          <DialogActions>
            <Button onClick={() => setDeclareOpen(false)}>Cancel</Button>
            <Button
              type="submit"
              variant="contained"
              color="secondary"
              disabled={declareMutation.isPending || !incidentId || !summary.trim() || !impactSummary.trim()}
            >
              {declareMutation.isPending ? 'Declaring...' : 'Declare Major Incident'}
            </Button>
          </DialogActions>
        </Box>
      </Dialog>
    </Box>
  );
}
