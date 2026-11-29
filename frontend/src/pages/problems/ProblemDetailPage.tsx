import { useEffect, useRef, useState, type FormEvent } from 'react';
import { useNavigate, useParams } from 'react-router-dom';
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
  Grid,
  LinearProgress,
  MenuItem,
  Paper,
  Stack,
  Step,
  StepLabel,
  Stepper,
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableRow,
  TextField,
  Typography,
} from '@mui/material';
import { ArrowLeft, ArrowRight, CheckCircle2, MessageSquare, Plus, RefreshCw, Save } from 'lucide-react';
import { rcaApi, unwrap } from '../../api/client';
import { useAuth } from '../../auth/AuthContext';
import { useDirectory } from '../../hooks/useDirectory';
import { PageHeader } from '../../components/PageHeader';
import { ApiErrorAlert } from '../../components/ApiErrorAlert';
import { ActionStatusChip, ProblemStatusChip, SyncStatusChip } from '../../components/StatusChips';
import { formatDateTime } from '../../utils/format';

interface RcaSnapshot {
  rootCause: string;
  rootCauseCategory: string;
  workaround: string;
}

export function ProblemDetailPage() {
  const { id } = useParams();
  const problemId = id ?? '';
  const navigate = useNavigate();
  const queryClient = useQueryClient();
  const { isAdmin, isItil, isMajorIncidentManager, isProblemManager } = useAuth();
  const canManageProblem = isAdmin || isProblemManager;
  const canAddActionOrComment = canManageProblem || isItil;
  const { users, userName } = useDirectory();

  // Stable local form state (never cleared by 5s background polling)
  const [rootCause, setRootCause] = useState('');
  const [rootCauseCategory, setRootCauseCategory] = useState('');
  const [workaround, setWorkaround] = useState('');
  const [snRcaChanged, setSnRcaChanged] = useState(false);

  const loadedKeyRef = useRef<string | null>(null);
  const savedRcaRef = useRef<RcaSnapshot>({ rootCause: '', rootCauseCategory: '', workaround: '' });
  const rawServerRcaRef = useRef<RcaSnapshot>({ rootCause: '', rootCauseCategory: '', workaround: '' });
  const userEditedRcaRef = useRef(false);

  const [commentType, setCommentType] = useState<'COMMENT' | 'WORK_NOTE'>('COMMENT');
  const [commentBody, setCommentBody] = useState('');

  const [actionOpen, setActionOpen] = useState(false);
  const [actionDesc, setActionDesc] = useState('');
  const [actionOwnerSysId, setActionOwnerSysId] = useState('');
  const [actionDueDate, setActionDueDate] = useState(() => new Date(Date.now() + 7 * 86400000).toISOString().slice(0, 10));

  const metadataQuery = useQuery({
    queryKey: ['problems', 'metadata'],
    queryFn: () => unwrap(rcaApi.GET('/api/problems/metadata')),
    staleTime: 5 * 60 * 1000,
  });

  const detailQuery = useQuery({
    queryKey: ['problem', problemId],
    refetchInterval: 5000,
    queryFn: () => unwrap(rcaApi.GET('/api/problems/{id}', { params: { path: { id: problemId } } })),
    enabled: problemId.length > 0,
  });

  const prb = detailQuery.data?.problem;
  const linkedIncidents = detailQuery.data?.incidents ?? [];
  const actions = detailQuery.data?.actions ?? [];
  const comments = detailQuery.data?.comments ?? [];
  const rcaCategories = metadataQuery.data?.rootCauseCategories ?? [];

  useEffect(() => {
    // Reset only when route problemId changes
    loadedKeyRef.current = null;
    userEditedRcaRef.current = false;
    setSnRcaChanged(false);
    setCommentBody('');
    setActionDesc('');
  }, [problemId]);

  useEffect(() => {
    if (!prb) return;
    const prbKey = prb.snSysId ?? prb.id ?? problemId;
    const incomingRaw: RcaSnapshot = {
      rootCause: prb.rootCause ?? '',
      rootCauseCategory: prb.rootCauseCategory ?? '',
      workaround: prb.workaround ?? '',
    };
    const fallbackCat = incomingRaw.rootCauseCategory || (rcaCategories[0]?.value ?? '');

    if (loadedKeyRef.current !== prbKey) {
      loadedKeyRef.current = prbKey;
      rawServerRcaRef.current = incomingRaw;
      savedRcaRef.current = {
        rootCause: incomingRaw.rootCause,
        rootCauseCategory: fallbackCat,
        workaround: incomingRaw.workaround,
      };
      userEditedRcaRef.current = false;
      setRootCause(incomingRaw.rootCause);
      setRootCauseCategory(fallbackCat);
      setWorkaround(incomingRaw.workaround);
      setSnRcaChanged(false);
      return;
    }

    if (!userEditedRcaRef.current && savedRcaRef.current.rootCauseCategory === '' && fallbackCat !== '') {
      savedRcaRef.current = { ...savedRcaRef.current, rootCauseCategory: fallbackCat };
      setRootCauseCategory(fallbackCat);
    }

    const rawChanged =
      incomingRaw.rootCause !== rawServerRcaRef.current.rootCause ||
      incomingRaw.rootCauseCategory !== rawServerRcaRef.current.rootCauseCategory ||
      incomingRaw.workaround !== rawServerRcaRef.current.workaround;

    if (rawChanged) {
      const hasUnsavedText =
        userEditedRcaRef.current &&
        (rootCause !== savedRcaRef.current.rootCause ||
          rootCauseCategory !== savedRcaRef.current.rootCauseCategory ||
          workaround !== savedRcaRef.current.workaround);

      if (hasUnsavedText) {
        setSnRcaChanged(true);
      } else {
        rawServerRcaRef.current = incomingRaw;
        savedRcaRef.current = {
          rootCause: incomingRaw.rootCause,
          rootCauseCategory: fallbackCat,
          workaround: incomingRaw.workaround,
        };
        setRootCause(incomingRaw.rootCause);
        setRootCauseCategory(fallbackCat);
        setWorkaround(incomingRaw.workaround);
        setSnRcaChanged(false);
      }
    }
  }, [prb, rcaCategories, problemId, rootCause, rootCauseCategory, workaround]);

  const reloadFromServer = () => {
    if (!prb) return;
    const fallbackCat = prb.rootCauseCategory || (rcaCategories[0]?.value ?? '');
    const incomingRaw: RcaSnapshot = {
      rootCause: prb.rootCause ?? '',
      rootCauseCategory: prb.rootCauseCategory ?? '',
      workaround: prb.workaround ?? '',
    };
    rawServerRcaRef.current = incomingRaw;
    savedRcaRef.current = {
      rootCause: incomingRaw.rootCause,
      rootCauseCategory: fallbackCat,
      workaround: incomingRaw.workaround,
    };
    userEditedRcaRef.current = false;
    setRootCause(incomingRaw.rootCause);
    setRootCauseCategory(fallbackCat);
    setWorkaround(incomingRaw.workaround);
    setSnRcaChanged(false);
  };

  const refresh = () => {
    void queryClient.invalidateQueries({ queryKey: ['problem', problemId] });
    void queryClient.invalidateQueries({ queryKey: ['problems'] });
    void queryClient.invalidateQueries({ queryKey: ['dashboard'] });
  };

  const saveRcaMutation = useMutation({
    mutationFn: () =>
      unwrap(
        rcaApi.PUT('/api/problems/{id}/rca', {
          params: { path: { id: problemId } },
          body: {
            rootCause: rootCause.trim(),
            rootCauseCategory: rootCauseCategory.trim(),
            workaround: workaround.trim() || undefined,
          },
        }),
      ),
    onSuccess: (updated) => {
      const cat = updated.rootCauseCategory || rootCauseCategory.trim();
      const rc = updated.rootCause ?? rootCause.trim();
      const wa = updated.workaround ?? workaround.trim();
      rawServerRcaRef.current = {
        rootCause: updated.rootCause ?? '',
        rootCauseCategory: updated.rootCauseCategory ?? '',
        workaround: updated.workaround ?? '',
      };
      savedRcaRef.current = { rootCause: rc, rootCauseCategory: cat, workaround: wa };
      userEditedRcaRef.current = false;
      setRootCause(rc);
      setRootCauseCategory(cat);
      setWorkaround(wa);
      setSnRcaChanged(false);
      refresh();
    },
  });

  const statusMutation = useMutation({
    mutationFn: (nextState: string) =>
      unwrap(
        rcaApi.PATCH('/api/problems/{id}/status', {
          params: { path: { id: problemId } },
          body: { status: nextState },
        }),
      ),
    onSuccess: refresh,
  });

  const commentMutation = useMutation({
    mutationFn: () =>
      unwrap(
        rcaApi.POST('/api/problems/{id}/comments', {
          params: { path: { id: problemId } },
          body: { type: commentType, body: commentBody.trim() },
        }),
      ),
    onSuccess: () => {
      setCommentBody('');
      refresh();
    },
  });

  const addActionMutation = useMutation({
    mutationFn: () =>
      unwrap(
        rcaApi.POST('/api/problems/{id}/actions', {
          params: { path: { id: problemId } },
          body: {
            description: actionDesc.trim(),
            ownerSysId: actionOwnerSysId,
            dueDate: actionDueDate,
          },
        }),
      ),
    onSuccess: () => {
      setActionOpen(false);
      setActionDesc('');
      refresh();
    },
  });

  const toggleActionMutation = useMutation({
    mutationFn: ({ actionId, status }: { actionId: string; status: string }) =>
      unwrap(
        rcaApi.PATCH('/api/problems/{id}/actions/{actionId}', {
          params: { path: { id: problemId, actionId } },
          body: { status },
        }),
      ),
    onSuccess: refresh,
  });

  const problemSteps = metadataQuery.data?.problemStates?.length
    ? metadataQuery.data.problemStates
    : [
        { value: '101', label: 'New' },
        { value: '102', label: 'Assess' },
        { value: '103', label: 'Root Cause Analysis' },
        { value: '104', label: 'Fix in Progress' },
        { value: '106', label: 'Resolved' },
        { value: '107', label: 'Closed' },
      ];
  const currentIdx = prb
    ? Math.max(
        0,
        problemSteps.findIndex((s) => s.value === prb.stateCode || s.label === prb.status),
      )
    : 0;
  const nextStates = prb?.nextStates ?? [];
  const isClosed = prb?.stateCode === '107' || prb?.status?.toUpperCase() === 'CLOSED';
  const linkedMiIncident = linkedIncidents.find((i) => Boolean(i.majorIncidentNumber) || Boolean(i.majorIncidentState));
  const displayedMiLabel = prb?.majorIncidentNumber || linkedMiIncident?.majorIncidentNumber || null;

  return (
    <Box key={problemId}>
      <PageHeader
        breadcrumb={
          <Button size="small" startIcon={<ArrowLeft size={15} />} onClick={() => navigate('/problems')} sx={{ px: 0 }}>
            Back to RCA & Problems
          </Button>
        }
        title={prb ? `${prb.number} · ${prb.title}` : `Problem ${id}`}
        subtitle={
          prb
            ? `Assigned to ${prb.assignedToName || userName(prb.assignedToSysId)} · Created ${formatDateTime(prb.createdAt)} · Last Synced: ${formatDateTime(prb.lastSyncedAt)}`
            : undefined
        }
        actions={
          prb &&
          canManageProblem &&
          !isClosed && (
            <>
              {nextStates.slice(0, 3).map((st) => (
                <Button
                  key={st.value}
                  variant={st.value === '107' || st.value === '106' ? 'contained' : 'outlined'}
                  endIcon={<ArrowRight size={16} />}
                  disabled={statusMutation.isPending}
                  onClick={() => st.value && statusMutation.mutate(st.value)}
                >
                  Move to {st.label}
                </Button>
              ))}
            </>
          )
        }
      />

      {detailQuery.isLoading && <LinearProgress sx={{ mb: 2 }} />}
      <ApiErrorAlert
        error={
          detailQuery.error ??
          saveRcaMutation.error ??
          statusMutation.error ??
          commentMutation.error ??
          addActionMutation.error ??
          toggleActionMutation.error
        }
      />

      {prb && (
        <Stack spacing={2.5}>
          <Paper sx={{ p: 3 }}>
            <Stepper activeStep={currentIdx} alternativeLabel>
              {problemSteps.map((s) => (
                <Step key={s.value ?? s.label}>
                  <StepLabel>{s.label}</StepLabel>
                </Step>
              ))}
            </Stepper>
          </Paper>

          <Grid container spacing={2.5}>
            <Grid size={{ xs: 12, lg: 7 }}>
              <Stack spacing={2.5}>
                <Paper sx={{ p: 3 }}>
                  <Stack direction="row" sx={{ justifyContent: 'space-between', alignItems: 'center', mb: 2 }}>
                    <Typography variant="h6">Root Cause Analysis (RCA)</Typography>
                    <ProblemStatusChip status={prb.status} />
                  </Stack>

                  {!canManageProblem && (
                    <Alert severity="info" sx={{ mb: 2 }}>
                      ITIL Engineer access: you can view RCA details, post comments/work notes, and add corrective actions. Problem Managers control RCA documentation, task completion, and workflow transitions.
                    </Alert>
                  )}

                  {canManageProblem && !isClosed && (
                    <Alert severity="info" sx={{ mb: 2 }}>
                      ServiceNow enforces Problem & RCA workflow rules (RCA required before Fix in Progress, all corrective actions closed before Resolved, Closed is final).
                    </Alert>
                  )}

                  {snRcaChanged && (
                    <Alert
                      severity="warning"
                      sx={{ mb: 2 }}
                      action={
                        <Button
                          color="inherit"
                          size="small"
                          startIcon={<RefreshCw size={14} />}
                          onClick={reloadFromServer}
                        >
                          Reload
                        </Button>
                      }
                    >
                      Updated in ServiceNow. Reload to see changes
                    </Alert>
                  )}

                  <Box
                    key={`rca-form-${prb.snSysId ?? prb.id ?? problemId}`}
                    component="form"
                    onSubmit={(e: FormEvent) => {
                      e.preventDefault();
                      saveRcaMutation.mutate();
                    }}
                  >
                    <Stack spacing={2}>
                      <TextField
                        select
                        label="Root Cause Category"
                        value={rootCauseCategory}
                        onChange={(e) => {
                          userEditedRcaRef.current = true;
                          setRootCauseCategory(e.target.value);
                        }}
                        required
                        disabled={!canManageProblem || isClosed}
                        helperText="Loaded live from ServiceNow (sys_choice on problem.u_root_cause_category)"
                        fullWidth
                      >
                        <MenuItem value="">
                          <em>Select a category...</em>
                        </MenuItem>
                        {rootCauseCategory &&
                          !rcaCategories.some((c) => c.value === rootCauseCategory) && (
                            <MenuItem value={rootCauseCategory}>{rootCauseCategory}</MenuItem>
                          )}
                        {rcaCategories.map((cat) => (
                          <MenuItem key={cat.value} value={cat.value ?? ''}>
                            {cat.label}
                          </MenuItem>
                        ))}
                      </TextField>
                      <TextField
                        label="Root Cause Analysis"
                        placeholder="Document the technical root cause, contributing factors, and timeline..."
                        value={rootCause}
                        onChange={(e) => {
                          userEditedRcaRef.current = true;
                          setRootCause(e.target.value);
                        }}
                        multiline
                        minRows={4}
                        required
                        disabled={!canManageProblem || isClosed}
                        fullWidth
                      />
                      <TextField
                        label="Workaround / Mitigation"
                        placeholder="Temporary workaround or permanent fix guidance..."
                        value={workaround}
                        onChange={(e) => {
                          userEditedRcaRef.current = true;
                          setWorkaround(e.target.value);
                        }}
                        multiline
                        minRows={2}
                        disabled={!canManageProblem || isClosed}
                        fullWidth
                      />
                      {canManageProblem && !isClosed && (
                        <Box>
                          <Button
                            type="submit"
                            variant="contained"
                            startIcon={<Save size={16} />}
                            disabled={saveRcaMutation.isPending || !rootCause.trim() || !rootCauseCategory}
                          >
                            {saveRcaMutation.isPending ? 'Saving RCA...' : 'Save RCA'}
                          </Button>
                        </Box>
                      )}
                    </Stack>
                  </Box>
                </Paper>

                <Paper sx={{ overflow: 'hidden' }}>
                  <Stack direction="row" sx={{ justifyContent: 'space-between', alignItems: 'center', px: 3, py: 2 }}>
                    <Typography variant="h6">Corrective Actions ({actions.length})</Typography>
                    {canAddActionOrComment && !isClosed && (
                      <Button size="small" variant="outlined" startIcon={<Plus size={15} />} onClick={() => setActionOpen(true)}>
                        Add Action
                      </Button>
                    )}
                  </Stack>
                  <Table size="small">
                    <TableHead>
                      <TableRow>
                        <TableCell>Task #</TableCell>
                        <TableCell>Action</TableCell>
                        <TableCell>Owner</TableCell>
                        <TableCell>Due Date</TableCell>
                        <TableCell>Status</TableCell>
                        {canManageProblem && <TableCell align="right">Toggle</TableCell>}
                      </TableRow>
                    </TableHead>
                    <TableBody>
                      {actions.map((act) => {
                        const actClosed = act.stateCode === '157' || act.status?.toUpperCase() === 'CLOSED';
                        return (
                          <TableRow key={act.id}>
                            <TableCell sx={{ fontWeight: 600, whiteSpace: 'nowrap' }}>{act.number}</TableCell>
                            <TableCell>{act.description}</TableCell>
                            <TableCell>{act.ownerName || userName(act.ownerSysId)}</TableCell>
                            <TableCell sx={{ whiteSpace: 'nowrap' }}>{act.dueDate ?? '—'}</TableCell>
                            <TableCell>
                              <ActionStatusChip status={act.status} />
                            </TableCell>
                            {canManageProblem && (
                              <TableCell align="right">
                                <Button
                                  size="small"
                                  variant="text"
                                  startIcon={<CheckCircle2 size={14} />}
                                  disabled={isClosed || toggleActionMutation.isPending}
                                  onClick={() =>
                                    act.id &&
                                    toggleActionMutation.mutate({
                                      actionId: act.id,
                                      status: actClosed ? '152' : '157',
                                    })
                                  }
                                >
                                  {actClosed ? 'Reopen' : 'Close Task'}
                                </Button>
                              </TableCell>
                            )}
                          </TableRow>
                        );
                      })}
                      {actions.length === 0 && (
                        <TableRow>
                          <TableCell colSpan={canManageProblem ? 6 : 5} align="center" sx={{ py: 3, color: 'text.secondary' }}>
                            No corrective actions defined yet.
                          </TableCell>
                        </TableRow>
                      )}
                    </TableBody>
                  </Table>
                </Paper>

                {/* Problem Activity & Comments */}
                <Paper sx={{ p: 3 }}>
                  <Stack direction="row" spacing={1} sx={{ alignItems: 'center', mb: 2 }}>
                    <MessageSquare size={18} />
                    <Typography variant="h6">Activity & Comments / Work Notes ({comments.length})</Typography>
                  </Stack>

                  <Stack spacing={1.5} sx={{ mb: canAddActionOrComment && !isClosed ? 3 : 0 }}>
                    {comments.map((c) => {
                      const isWorkNote = c.type === 'WORK_NOTE';
                      return (
                        <Box
                          key={c.id}
                          sx={{
                            p: 2,
                            borderRadius: 2,
                            bgcolor: isWorkNote ? '#fffbeb' : '#f8fafc',
                            border: `1px solid ${isWorkNote ? '#fde68a' : '#e2e8f0'}`,
                          }}
                        >
                          <Stack direction="row" sx={{ justifyContent: 'space-between', alignItems: 'center', mb: 0.75, gap: 1 }}>
                            <Stack direction="row" spacing={1} sx={{ alignItems: 'center', flexWrap: 'wrap' }}>
                              <Typography variant="subtitle2">{c.authorName ?? 'ServiceNow'}</Typography>
                              <Chip
                                size="small"
                                label={isWorkNote ? 'Internal Work Note' : 'Comment'}
                                color={isWorkNote ? 'warning' : 'default'}
                                variant="outlined"
                              />
                            </Stack>
                            <Typography variant="caption" color="text.secondary">
                              {formatDateTime(c.createdAt)}
                            </Typography>
                          </Stack>
                          <Typography variant="body2" sx={{ whiteSpace: 'pre-wrap' }}>
                            {c.body}
                          </Typography>
                        </Box>
                      );
                    })}
                    {comments.length === 0 && (
                      <Typography variant="body2" color="text.secondary">
                        No comments or work notes recorded yet.
                      </Typography>
                    )}
                  </Stack>

                  {canAddActionOrComment && !isClosed && (
                    <Box
                      key={`problem-comment-form-${prb.snSysId ?? prb.id ?? problemId}`}
                      component="form"
                      onSubmit={(e: FormEvent) => {
                        e.preventDefault();
                        commentMutation.mutate();
                      }}
                    >
                      <Stack spacing={1.5}>
                        <TextField
                          select
                          size="small"
                          label="Entry Type"
                          value={commentType}
                          onChange={(e) => setCommentType(e.target.value as 'COMMENT' | 'WORK_NOTE')}
                          sx={{ maxWidth: 260 }}
                        >
                          <MenuItem value="COMMENT">Public Comment</MenuItem>
                          <MenuItem value="WORK_NOTE">Internal Work Note</MenuItem>
                        </TextField>
                        <TextField
                          label={commentType === 'WORK_NOTE' ? 'Add internal work note...' : 'Add comment...'}
                          value={commentBody}
                          onChange={(e) => setCommentBody(e.target.value)}
                          multiline
                          minRows={2}
                          required
                          fullWidth
                        />
                        <Box>
                          <Button
                            type="submit"
                            variant="contained"
                            disabled={commentMutation.isPending || !commentBody.trim()}
                          >
                            {commentMutation.isPending ? 'Posting...' : 'Post Entry'}
                          </Button>
                        </Box>
                      </Stack>
                    </Box>
                  )}
                </Paper>
              </Stack>
            </Grid>

            <Grid size={{ xs: 12, lg: 5 }}>
              <Paper sx={{ p: 3 }}>
                <Typography variant="h6" sx={{ mb: 1.5 }}>
                  Problem Overview
                </Typography>
                <Typography variant="body2" color="text.secondary" sx={{ mb: 2.5, whiteSpace: 'pre-wrap' }}>
                  {prb.description}
                </Typography>

                <Stack spacing={1.5}>
                  <Stack direction="row" sx={{ justifyContent: 'space-between', alignItems: 'center' }}>
                    <Typography variant="body2" color="text.secondary">Problem Number</Typography>
                    <Typography variant="body2" sx={{ fontWeight: 700 }}>{prb.number}</Typography>
                  </Stack>
                  <Stack direction="row" sx={{ justifyContent: 'space-between', alignItems: 'center' }}>
                    <Typography variant="body2" color="text.secondary">ServiceNow Sync</Typography>
                    <SyncStatusChip status={prb.syncStatus} />
                  </Stack>
                  <Stack direction="row" sx={{ justifyContent: 'space-between' }}>
                    <Typography variant="body2" color="text.secondary">Last Synced</Typography>
                    <Typography variant="body2" sx={{ fontWeight: 600 }}>{formatDateTime(prb.lastSyncedAt)}</Typography>
                  </Stack>
                  <Stack direction="row" sx={{ justifyContent: 'space-between' }}>
                    <Typography variant="body2" color="text.secondary">Major Incident</Typography>
                    {displayedMiLabel ? (
                      <Chip
                        size="small"
                        color="error"
                        label={displayedMiLabel}
                        onClick={
                          isMajorIncidentManager
                            ? () => navigate(`/major-incidents/${linkedMiIncident?.snSysId ?? displayedMiLabel}`)
                            : undefined
                        }
                        sx={isMajorIncidentManager ? { cursor: 'pointer' } : undefined}
                      />
                    ) : (
                      <Typography variant="body2" sx={{ fontWeight: 600 }}>—</Typography>
                    )}
                  </Stack>

                  <Box>
                    <Typography variant="body2" color="text.secondary" sx={{ mb: 1 }}>
                      Linked Incidents ({linkedIncidents.length})
                    </Typography>
                    <Stack direction="row" spacing={1} useFlexGap sx={{ flexWrap: 'wrap' }}>
                      {linkedIncidents.map((linked) => (
                        <Chip
                          key={linked.snSysId ?? linked.number}
                          size="small"
                          label={`${linked.number} · ${linked.shortDescription}`}
                          onClick={() => navigate(`/incidents/${linked.snSysId ?? linked.number}`)}
                          sx={{ cursor: 'pointer' }}
                        />
                      ))}
                    </Stack>
                  </Box>
                </Stack>
              </Paper>
            </Grid>
          </Grid>
        </Stack>
      )}

      <Dialog open={actionOpen} onClose={() => setActionOpen(false)} fullWidth maxWidth="sm">
        <DialogTitle>Add Corrective Action</DialogTitle>
        <Box
          key={`action-form-${problemId}`}
          component="form"
          onSubmit={(e: FormEvent) => {
            e.preventDefault();
            addActionMutation.mutate();
          }}
        >
          <DialogContent dividers>
            <Stack spacing={2}>
              <ApiErrorAlert error={addActionMutation.error} />
              <TextField
                label="Action Description"
                value={actionDesc}
                onChange={(e) => setActionDesc(e.target.value)}
                required
                multiline
                minRows={2}
                fullWidth
              />
              <TextField
                select
                label="Action Owner"
                value={actionOwnerSysId}
                onChange={(e) => setActionOwnerSysId(e.target.value)}
                required
                fullWidth
              >
                {users
                  .filter((u) => u.group !== 'Employee_ICC')
                  .map((u) => (
                    <MenuItem key={u.id} value={u.id ?? ''}>
                      {u.fullName} ({u.group})
                    </MenuItem>
                  ))}
              </TextField>
              <TextField
                label="Due Date"
                type="date"
                value={actionDueDate}
                onChange={(e) => setActionDueDate(e.target.value)}
                slotProps={{ inputLabel: { shrink: true } }}
                required
                fullWidth
              />
            </Stack>
          </DialogContent>
          <DialogActions>
            <Button onClick={() => setActionOpen(false)}>Cancel</Button>
            <Button
              type="submit"
              variant="contained"
              disabled={addActionMutation.isPending || !actionDesc.trim() || !actionOwnerSysId}
            >
              Add Action
            </Button>
          </DialogActions>
        </Box>
      </Dialog>
    </Box>
  );
}
