import { useEffect, useState, type FormEvent } from 'react';
import { useNavigate, useSearchParams } from 'react-router-dom';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import {
  Box,
  Button,
  Checkbox,
  Chip,
  Dialog,
  DialogActions,
  DialogContent,
  DialogTitle,
  FormControlLabel,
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
  Typography,
} from '@mui/material';
import { Plus, RefreshCw } from 'lucide-react';
import { incidentApi, majorIncidentApi, rcaApi, unwrap } from '../../api/client';
import { useAuth } from '../../auth/AuthContext';
import { useDirectory } from '../../hooks/useDirectory';
import { PageHeader } from '../../components/PageHeader';
import { ApiErrorAlert } from '../../components/ApiErrorAlert';
import { ProblemStatusChip, SyncStatusChip } from '../../components/StatusChips';
import { formatDateTime } from '../../utils/format';

export function ProblemsPage() {
  const navigate = useNavigate();
  const [searchParams, setSearchParams] = useSearchParams();
  const queryClient = useQueryClient();
  const { isProblemManager } = useAuth();
  const { userName } = useDirectory();

  const [statusFilter, setStatusFilter] = useState('');
  const [page, setPage] = useState(0);
  const [size, setSize] = useState(10);

  const [createOpen, setCreateOpen] = useState(false);
  const [title, setTitle] = useState('');
  const [description, setDescription] = useState('');
  const [selectedIncidentIds, setSelectedIncidentIds] = useState<string[]>([]);
  const [majorIncidentId, setMajorIncidentId] = useState('');

  useEffect(() => {
    const miParam = searchParams.get('createFromMi');
    const incParam = searchParams.get('inc') ?? searchParams.get('createFromInc');
    if (miParam || incParam) {
      setCreateOpen(true);
      if (miParam) setMajorIncidentId(miParam);
      if (incParam) setSelectedIncidentIds([incParam]);
      setSearchParams({}, { replace: true });
    }
  }, [searchParams, setSearchParams]);

  const metadataQuery = useQuery({
    queryKey: ['problems', 'metadata'],
    queryFn: () => unwrap(rcaApi.GET('/api/problems/metadata')),
    staleTime: 5 * 60 * 1000,
  });

  const listQuery = useQuery({
    queryKey: ['problems', statusFilter, page, size],
    refetchInterval: 8000,
    queryFn: () =>
      unwrap(
        rcaApi.GET('/api/problems', {
          params: { query: { status: statusFilter || undefined, page, size } },
        }),
      ),
  });

  const incidentsQuery = useQuery({
    queryKey: ['incidents', 'all', 'for-problem'],
    queryFn: () =>
      unwrap(incidentApi.GET('/api/incidents', { params: { query: { scope: 'all', page: 0, size: 50 } } })),
    enabled: createOpen,
  });

  const majorIncidentsQuery = useQuery({
    queryKey: ['major-incidents', 'for-problem'],
    queryFn: () => unwrap(majorIncidentApi.GET('/api/major-incidents', { params: { query: { page: 0, size: 50 } } })),
    enabled: createOpen,
  });

  const createMutation = useMutation({
    mutationFn: () =>
      unwrap(
        rcaApi.POST('/api/problems', {
          body: {
            title: title.trim(),
            description: description.trim(),
            incidentIds: selectedIncidentIds,
            majorIncidentId: majorIncidentId || undefined,
          },
        }),
      ),
    onSuccess: (created) => {
      void queryClient.invalidateQueries({ queryKey: ['problems'] });
      void queryClient.invalidateQueries({ queryKey: ['dashboard'] });
      setCreateOpen(false);
      setTitle('');
      setDescription('');
      setSelectedIncidentIds([]);
      setMajorIncidentId('');
      if (created.id) navigate(`/problems/${created.id}`);
    },
  });

  const toggleIncident = (incId: string) => {
    setSelectedIncidentIds((prev) =>
      prev.includes(incId) ? prev.filter((x) => x !== incId) : [...prev, incId],
    );
  };

  const rows = listQuery.data?.items ?? [];
  const total = listQuery.data?.total ?? 0;
  const latestSync = rows[0]?.lastSyncedAt ?? (listQuery.dataUpdatedAt ? new Date(listQuery.dataUpdatedAt).toISOString() : undefined);
  const problemStates = metadataQuery.data?.problemStates ?? [];

  return (
    <Box>
      <PageHeader
        title="RCA & Problem Management"
        subtitle="Investigate root causes, document workarounds, and synchronize problem tasks live with ServiceNow."
        actions={
          <>
            <Chip
              size="small"
              color="success"
              variant="outlined"
              label={`Last Synced: ${formatDateTime(latestSync)}`}
              sx={{ alignSelf: 'center' }}
            />
            <Button variant="outlined" startIcon={<RefreshCw size={16} />} onClick={() => void listQuery.refetch()}>
              Refresh
            </Button>
            {isProblemManager && (
              <Button variant="contained" startIcon={<Plus size={16} />} onClick={() => setCreateOpen(true)}>
                Create Problem
              </Button>
            )}
          </>
        }
      />

      <ApiErrorAlert error={listQuery.error} />

      <Paper sx={{ p: 2, mb: 2.5 }}>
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
          {problemStates.map((st) => (
            <MenuItem key={st.value} value={st.value ?? ''}>
              {st.label}
            </MenuItem>
          ))}
        </TextField>
      </Paper>

      <Paper sx={{ overflow: 'hidden' }}>
        {listQuery.isLoading && <LinearProgress />}
        <Box sx={{ overflowX: 'auto' }}>
          <Table>
            <TableHead>
              <TableRow>
                <TableCell>Number</TableCell>
                <TableCell>Title</TableCell>
                <TableCell>Root Cause Category</TableCell>
                <TableCell>Major Incident</TableCell>
                <TableCell>Status</TableCell>
                <TableCell>Assigned To</TableCell>
                <TableCell>Sync Status</TableCell>
                <TableCell>Last Synced</TableCell>
              </TableRow>
            </TableHead>
            <TableBody>
              {rows.map((row) => (
                <TableRow
                  key={row.id}
                  hover
                  onClick={() => navigate(`/problems/${row.id}`)}
                  sx={{ cursor: 'pointer' }}
                >
                  <TableCell sx={{ fontWeight: 700, color: 'primary.main', whiteSpace: 'nowrap' }}>{row.number}</TableCell>
                  <TableCell sx={{ maxWidth: 280, overflow: 'hidden', textOverflow: 'ellipsis', whiteSpace: 'nowrap' }}>
                    {row.title}
                  </TableCell>
                  <TableCell>{row.rootCauseCategory || 'Pending RCA'}</TableCell>
                  <TableCell>{row.majorIncidentNumber ?? '—'}</TableCell>
                  <TableCell>
                    <ProblemStatusChip status={row.status} />
                  </TableCell>
                  <TableCell>{row.assignedToName || userName(row.assignedToSysId)}</TableCell>
                  <TableCell>
                    <SyncStatusChip status={row.syncStatus} />
                  </TableCell>
                  <TableCell sx={{ whiteSpace: 'nowrap' }}>{formatDateTime(row.lastSyncedAt)}</TableCell>
                </TableRow>
              ))}
              {!listQuery.isLoading && rows.length === 0 && (
                <TableRow>
                  <TableCell colSpan={8} align="center" sx={{ py: 5, color: 'text.secondary' }}>
                    No problems recorded yet.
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

      <Dialog open={createOpen} onClose={() => setCreateOpen(false)} fullWidth maxWidth="sm">
        <DialogTitle>Create Problem Record</DialogTitle>
        <Box
          component="form"
          onSubmit={(e: FormEvent) => {
            e.preventDefault();
            createMutation.mutate();
          }}
        >
          <DialogContent dividers>
            <Stack spacing={2}>
              <ApiErrorAlert error={createMutation.error} />
              <TextField
                label="Problem Title"
                value={title}
                onChange={(e) => setTitle(e.target.value)}
                required
                fullWidth
              />
              <TextField
                label="Problem Description"
                value={description}
                onChange={(e) => setDescription(e.target.value)}
                required
                multiline
                minRows={3}
                fullWidth
              />
              <TextField
                select
                label="Linked Major Incident (optional)"
                value={majorIncidentId}
                onChange={(e) => setMajorIncidentId(e.target.value)}
                fullWidth
              >
                <MenuItem value="">None</MenuItem>
                {(majorIncidentsQuery.data?.items ?? []).map((m) => (
                  <MenuItem key={m.id} value={m.incidentNumber ?? m.id ?? ''}>
                    {m.majorIncidentNumber ? `${m.majorIncidentNumber} · ` : ''}
                    {m.incidentNumber} · {m.summary} ({m.status})
                  </MenuItem>
                ))}
              </TextField>

              <Box>
                <Typography variant="subtitle2" sx={{ mb: 1 }}>
                  Link Incidents (select at least one)
                </Typography>
                <Box
                  sx={{
                    maxHeight: 190,
                    overflowY: 'auto',
                    p: 1.5,
                    borderRadius: 2,
                    border: '1px solid #e2e8f0',
                    bgcolor: '#f8fafc',
                  }}
                >
                  {(incidentsQuery.data?.items ?? []).map((inc) => {
                    const incKey = inc.snSysId ?? inc.id ?? '';
                    return (
                      <FormControlLabel
                        key={incKey}
                        sx={{ display: 'flex', mr: 0 }}
                        control={
                          <Checkbox
                            size="small"
                            checked={Boolean(incKey) && selectedIncidentIds.includes(incKey)}
                            onChange={() => incKey && toggleIncident(incKey)}
                          />
                        }
                        label={
                          <Stack direction="row" spacing={1} sx={{ alignItems: 'center' }}>
                            <Chip size="small" label={inc.number} />
                            <Typography variant="body2" noWrap sx={{ maxWidth: 320 }}>
                              {inc.shortDescription}
                            </Typography>
                          </Stack>
                        }
                      />
                    );
                  })}
                </Box>
              </Box>
            </Stack>
          </DialogContent>
          <DialogActions>
            <Button onClick={() => setCreateOpen(false)}>Cancel</Button>
            <Button
              type="submit"
              variant="contained"
              disabled={createMutation.isPending || !title.trim() || !description.trim() || selectedIncidentIds.length === 0}
            >
              {createMutation.isPending ? 'Creating...' : 'Create Problem'}
            </Button>
          </DialogActions>
        </Box>
      </Dialog>
    </Box>
  );
}
