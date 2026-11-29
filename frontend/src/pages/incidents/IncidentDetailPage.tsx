import { useState, type FormEvent } from 'react';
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
  Divider,
  Grid,
  LinearProgress,
  MenuItem,
  Paper,
  Stack,
  TextField,
  Typography,
} from '@mui/material';
import {
  AlertOctagon,
  ArrowLeft,
  ArrowRightLeft,
  Check,
  CheckCircle2,
  CloudDownload,
  Clock,
  Edit3,
  FileSearch,
  Flame,
  Lock,
  MessageSquare,
  RotateCcw,
  X,
} from 'lucide-react';
import { incidentApi, majorIncidentApi, unwrap } from '../../api/client';
import { useAuth } from '../../auth/AuthContext';
import { useDirectory } from '../../hooks/useDirectory';
import { useIncidentMetadata, useIncidentSubcategories } from '../../hooks/useIncidentChoices';
import { PageHeader } from '../../components/PageHeader';
import { ApiErrorAlert } from '../../components/ApiErrorAlert';
import {
  IncidentStateChip,
  MajorIncidentProposalBadge,
  PriorityChip,
  SyncStatusChip,
} from '../../components/StatusChips';
import { formatDateTime, impactUrgencyLabel } from '../../utils/format';

export function IncidentDetailPage() {
  const { id } = useParams();
  const incidentId = id ?? '';
  const navigate = useNavigate();
  const queryClient = useQueryClient();
  const { user, isItil, isEmployee, isMajorIncidentManager, isProblemManager } = useAuth();
  const { supportTeams, users, teamName, userName } = useDirectory();

  const [commentType, setCommentType] = useState<'COMMENT' | 'WORK_NOTE'>('COMMENT');
  const [commentBody, setCommentBody] = useState('');

  // Dialog states
  const [resolveOpen, setResolveOpen] = useState(false);
  const [resolutionCode, setResolutionCode] = useState('');
  const [resolutionNotes, setResolutionNotes] = useState('');

  const [reopenOpen, setReopenOpen] = useState(false);
  const [reopenReason, setReopenReason] = useState('');

  const [reassignOpen, setReassignOpen] = useState(false);
  const [newGroupSysId, setNewGroupSysId] = useState('');

  const [editOpen, setEditOpen] = useState(false);
  const [editCategory, setEditCategory] = useState('');
  const [editSubcategory, setEditSubcategory] = useState('');
  const [editImpact, setEditImpact] = useState(2);
  const [editUrgency, setEditUrgency] = useState(2);
  const [editState, setEditState] = useState('');
  const [editAssigneeSysId, setEditAssigneeSysId] = useState('');
  const [editDescription, setEditDescription] = useState('');
  const [editResolutionCode, setEditResolutionCode] = useState('');
  const [editResolutionNotes, setEditResolutionNotes] = useState('');

  const [majorOpen, setMajorOpen] = useState(false);
  const [miSummary, setMiSummary] = useState('');
  const [miImpactSummary, setMiImpactSummary] = useState('');
  const [miCommanderSysId, setMiCommanderSysId] = useState('');

  const [proposeOpen, setProposeOpen] = useState(false);
  const [proposalReason, setProposalReason] = useState('');
  const [approveOpen, setApproveOpen] = useState(false);
  const [approveComment, setApproveComment] = useState('');
  const [rejectOpen, setRejectOpen] = useState(false);
  const [rejectComment, setRejectComment] = useState('');

  const metadataQuery = useIncidentMetadata();
  const editSubcategoriesQuery = useIncidentSubcategories(editCategory, editOpen);

  const detailQuery = useQuery({
    queryKey: ['incident', incidentId],
    refetchInterval: 5000,
    queryFn: () => unwrap(incidentApi.GET('/api/incidents/{id}', { params: { path: { id: incidentId } } })),
    enabled: incidentId.length > 0,
  });

  const categories = metadataQuery.data?.categories ?? [];
  const editSubcategories = editSubcategoriesQuery.data?.subcategories ?? [];
  const editSubcategoryRequired = Boolean(
    editSubcategoriesQuery.data?.required ?? metadataQuery.data?.subcategoryRequired,
  );
  const editNeedsSubcategory = editSubcategoryRequired && editSubcategories.length > 0;
  const stateChoices = metadataQuery.data?.states ?? [];
  const closeCodes = metadataQuery.data?.closeCodes ?? [];
  const defaultCloseCode = closeCodes[0]?.value ?? 'Solved (Permanently)';

  const refreshIncident = () => {
    void queryClient.invalidateQueries({ queryKey: ['incident', incidentId] });
    void queryClient.invalidateQueries({ queryKey: ['incidents'] });
    void queryClient.invalidateQueries({ queryKey: ['incident-summary'] });
    void queryClient.invalidateQueries({ queryKey: ['major-proposals'] });
    void queryClient.invalidateQueries({ queryKey: ['major-incidents'] });
    void queryClient.invalidateQueries({ queryKey: ['dashboard'] });
  };

  const acceptMutation = useMutation({
    mutationFn: () => unwrap(incidentApi.POST('/api/incidents/{id}/accept', { params: { path: { id: incidentId } } })),
    onSuccess: refreshIncident,
  });

  const closeMutation = useMutation({
    mutationFn: () => unwrap(incidentApi.POST('/api/incidents/{id}/close', { params: { path: { id: incidentId } } })),
    onSuccess: refreshIncident,
  });

  const reopenMutation = useMutation({
    mutationFn: () =>
      unwrap(
        incidentApi.PUT('/api/incidents/{number}/reopen', {
          params: { path: { number: inc?.number ?? incidentId } },
          body: { reason: reopenReason.trim() },
        }),
      ),
    onSuccess: () => {
      setReopenOpen(false);
      setReopenReason('');
      refreshIncident();
    },
  });

  const resolveMutation = useMutation({
    mutationFn: () =>
      unwrap(
        incidentApi.POST('/api/incidents/{id}/resolve', {
          params: { path: { id: incidentId } },
          body: {
            resolutionCode: resolutionCode || defaultCloseCode,
            resolutionNotes: resolutionNotes.trim(),
          },
        }),
      ),
    onSuccess: () => {
      setResolveOpen(false);
      setResolutionNotes('');
      refreshIncident();
    },
  });

  const reassignMutation = useMutation({
    mutationFn: () =>
      unwrap(
        incidentApi.POST('/api/incidents/{id}/reassign', {
          params: { path: { id: incidentId } },
          body: { groupSysId: newGroupSysId },
        }),
      ),
    onSuccess: () => {
      setReassignOpen(false);
      refreshIncident();
    },
  });

  const editMutation = useMutation({
    mutationFn: () => {
      const resolving = editState === '6' || editState.toUpperCase() === 'RESOLVED';
      return unwrap(
        incidentApi.PATCH('/api/incidents/{id}', {
          params: { path: { id: incidentId } },
          body: {
            category: editCategory || undefined,
            subcategory: editSubcategory,
            impact: editImpact,
            urgency: editUrgency,
            state: editState || undefined,
            assignedToSysId: editAssigneeSysId || undefined,
            description: editDescription.trim(),
            resolutionCode: resolving ? (editResolutionCode || defaultCloseCode) : undefined,
            resolutionNotes: resolving ? editResolutionNotes.trim() : undefined,
          },
        }),
      );
    },
    onSuccess: () => {
      setEditOpen(false);
      refreshIncident();
    },
  });

  const commentMutation = useMutation({
    mutationFn: () =>
      unwrap(
        incidentApi.POST('/api/incidents/{id}/comments', {
          params: { path: { id: incidentId } },
          body: { type: commentType, body: commentBody.trim() },
        }),
      ),
    onSuccess: () => {
      setCommentBody('');
      refreshIncident();
    },
  });

  const pullSyncMutation = useMutation({
    mutationFn: () => unwrap(incidentApi.POST('/api/incidents/{id}/pull', { params: { path: { id: incidentId } } })),
    onSuccess: refreshIncident,
  });

  const declareMajorMutation = useMutation({
    mutationFn: () =>
      unwrap(
        majorIncidentApi.POST('/api/major-incidents', {
          body: {
            incidentId: inc?.snSysId ?? inc?.number ?? incidentId,
            summary: miSummary.trim(),
            impactSummary: miImpactSummary.trim(),
            commanderSysId: miCommanderSysId || undefined,
          },
        }),
      ),
    onSuccess: (created) => {
      setMajorOpen(false);
      refreshIncident();
      if (created.id) navigate(`/major-incidents/${created.id}`);
    },
  });

  const proposeMajorMutation = useMutation({
    mutationFn: () =>
      unwrap(
        incidentApi.POST('/api/incidents/{number}/propose-major', {
          params: { path: { number: inc?.number ?? incidentId } },
          body: { reason: proposalReason.trim() },
        }),
      ),
    onSuccess: () => {
      setProposeOpen(false);
      setProposalReason('');
      refreshIncident();
    },
  });

  const approveProposalMutation = useMutation({
    mutationFn: () =>
      unwrap(
        incidentApi.POST('/api/incidents/{number}/major-proposal/approve', {
          params: { path: { number: inc?.number ?? incidentId } },
          body: { comment: approveComment.trim() || undefined },
        }),
      ),
    onSuccess: (updated) => {
      setApproveOpen(false);
      setApproveComment('');
      refreshIncident();
      const targetId = updated.snSysId ?? updated.id ?? inc?.snSysId ?? inc?.number;
      if (targetId) navigate(`/major-incidents/${targetId}`);
    },
  });

  const rejectProposalMutation = useMutation({
    mutationFn: () =>
      unwrap(
        incidentApi.POST('/api/incidents/{number}/major-proposal/reject', {
          params: { path: { number: inc?.number ?? incidentId } },
          body: { comment: rejectComment.trim() },
        }),
      ),
    onSuccess: () => {
      setRejectOpen(false);
      setRejectComment('');
      refreshIncident();
    },
  });

  const inc = detailQuery.data?.incident;
  const comments = detailQuery.data?.comments ?? [];
  const slas = inc?.slas ?? [];
  const allowed = inc?.allowedActions ?? [];
  const activeError =
    detailQuery.error ??
    acceptMutation.error ??
    closeMutation.error ??
    reopenMutation.error ??
    resolveMutation.error ??
    reassignMutation.error ??
    editMutation.error ??
    commentMutation.error ??
    pullSyncMutation.error ??
    proposeMajorMutation.error ??
    approveProposalMutation.error ??
    rejectProposalMutation.error;

  const canAccept = allowed.includes('ACCEPT');
  const canResolve = allowed.includes('RESOLVE');
  const canReopen = allowed.includes('REOPEN');
  const canClose = allowed.includes('CLOSE');
  const canEdit = allowed.includes('UPDATE');
  const canReassign = allowed.includes('REASSIGN');
  const canPull = allowed.includes('PULL');
  const canDeclareMajor = isMajorIncidentManager && allowed.includes('DECLARE_MAJOR');
  const canProposeMajor = isItil && allowed.includes('PROPOSE_MAJOR');
  const canApproveProposal = isMajorIncidentManager && allowed.includes('APPROVE_MAJOR_PROPOSAL');
  const canRejectProposal = isMajorIncidentManager && allowed.includes('REJECT_MAJOR_PROPOSAL');
  const isSelfProposal = Boolean(
    inc?.majorIncidentState === 'PROPOSED' &&
      inc?.majorProposedBySysId &&
      (inc.majorProposedBySysId === user?.snUserSysId || inc.majorProposedBySysId === user?.id),
  );
  const canComment = isItil && allowed.includes('COMMENT');

  const openEditDialog = () => {
    if (!inc) return;
    const catMatch = categories.find(
      (c) =>
        c.value?.toLowerCase() === inc.categoryValue?.toLowerCase() ||
        c.value?.toLowerCase() === inc.category?.toLowerCase() ||
        c.label?.toLowerCase() === inc.category?.toLowerCase(),
    );
    const stateMatch = stateChoices.find(
      (s) => s.label?.toUpperCase().replace(/\s+/g, '_') === inc.state?.toUpperCase() || s.value === inc.state,
    );
    setEditCategory(catMatch?.value ?? inc.categoryValue ?? (inc.category ?? '').toLowerCase());
    setEditSubcategory(inc.subcategory ?? '');
    setEditImpact(inc.impact ?? 2);
    setEditUrgency(inc.urgency ?? 2);
    setEditState(stateMatch?.value ?? inc.state ?? 'NEW');
    setEditAssigneeSysId(inc.assignedToSysId ?? '');
    setEditDescription(inc.description ?? '');
    setEditResolutionCode(inc.resolutionCode ?? defaultCloseCode);
    setEditResolutionNotes(inc.resolutionNotes ?? '');
    setEditOpen(true);
  };

  const openReassignDialog = () => {
    setNewGroupSysId(inc?.assignedGroupSysId ?? '');
    setReassignOpen(true);
  };

  const openMajorDialog = () => {
    setMiSummary(inc?.shortDescription ?? '');
    setMiImpactSummary('');
    setMiCommanderSysId(user?.snUserSysId ?? user?.id ?? '');
    setMajorOpen(true);
  };

  const supportUsers = users.filter((u) => u.group !== 'Employee_ICC');

  return (
    <Box>
      <PageHeader
        breadcrumb={
          <Button
            size="small"
            startIcon={<ArrowLeft size={15} />}
            onClick={() => navigate('/incidents')}
            sx={{ px: 0 }}
          >
            Back to Incidents
          </Button>
        }
        title={inc ? `${inc.number} · ${inc.shortDescription}` : `Incident ${id}`}
        subtitle={
          inc
            ? `Reported by ${inc.reporterName || userName(inc.reporterSysId)} on ${formatDateTime(inc.createdAt)}`
            : undefined
        }
        actions={
          inc && (
            <>
              {canAccept && (
                <Button
                  variant="contained"
                  color="primary"
                  startIcon={<Check size={16} />}
                  disabled={acceptMutation.isPending}
                  onClick={() => acceptMutation.mutate()}
                >
                  Accept Incident
                </Button>
              )}
              {canResolve && (
                <Button
                  variant="contained"
                  color="success"
                  startIcon={<CheckCircle2 size={16} />}
                  onClick={() => setResolveOpen(true)}
                >
                  Resolve
                </Button>
              )}
              {canReopen && (
                <Button
                  variant="outlined"
                  color="warning"
                  startIcon={<RotateCcw size={16} />}
                  disabled={reopenMutation.isPending}
                  onClick={() => {
                    reopenMutation.reset();
                    setReopenReason('');
                    setReopenOpen(true);
                  }}
                >
                  Reopen
                </Button>
              )}
              {canClose && (
                <Button
                  variant="contained"
                  color="inherit"
                  startIcon={<Lock size={16} />}
                  disabled={closeMutation.isPending}
                  onClick={() => closeMutation.mutate()}
                >
                  Close Ticket
                </Button>
              )}
              {canEdit && (
                <Button variant="outlined" startIcon={<Edit3 size={16} />} onClick={openEditDialog}>
                  Edit
                </Button>
              )}
              {canReassign && (
                <Button variant="outlined" startIcon={<ArrowRightLeft size={16} />} onClick={openReassignDialog}>
                  Reassign
                </Button>
              )}
              {canProposeMajor && (
                <Button
                  variant="contained"
                  color="warning"
                  startIcon={<Flame size={16} />}
                  onClick={() => {
                    proposeMajorMutation.reset();
                    setProposalReason('');
                    setProposeOpen(true);
                  }}
                >
                  Propose Major Incident
                </Button>
              )}
              {inc.majorIncidentState === 'PROPOSED' && isMajorIncidentManager && (
                <>
                  <Button
                    variant="contained"
                    color="success"
                    startIcon={<Check size={16} />}
                    disabled={!canApproveProposal || approveProposalMutation.isPending}
                    title={isSelfProposal ? 'Proposers cannot approve their own Major Incident proposal.' : undefined}
                    onClick={() => {
                      approveProposalMutation.reset();
                      setApproveComment('');
                      setApproveOpen(true);
                    }}
                  >
                    Approve
                  </Button>
                  {canRejectProposal && (
                    <Button
                      variant="outlined"
                      color="error"
                      startIcon={<X size={16} />}
                      disabled={rejectProposalMutation.isPending}
                      onClick={() => {
                        rejectProposalMutation.reset();
                        setRejectComment('');
                        setRejectOpen(true);
                      }}
                    >
                      Reject
                    </Button>
                  )}
                </>
              )}
              {canDeclareMajor && (
                <Button
                  variant="contained"
                  color="secondary"
                  startIcon={<AlertOctagon size={16} />}
                  onClick={openMajorDialog}
                >
                  Declare Major Incident
                </Button>
              )}
              {isProblemManager && !inc.linkedProblemSysId && (
                <Button
                  variant="outlined"
                  startIcon={<FileSearch size={16} />}
                  onClick={() =>
                    navigate(
                      `/problems?createFromInc=${encodeURIComponent(inc.snSysId ?? inc.id ?? '')}`,
                    )
                  }
                >
                  Create Problem
                </Button>
              )}
            </>
          )
        }
      />

      {detailQuery.isLoading && <LinearProgress sx={{ mb: 2 }} />}
      <ApiErrorAlert error={activeError} />

      {inc && (
        <Grid container spacing={2.5}>
          {/* Left Main Column */}
          <Grid size={{ xs: 12, lg: 8 }}>
            <Stack spacing={2.5}>
              {isEmployee && (
                <Alert severity="info">
                  Read-only view (sn_incident_read). You can track progress and comments on your incident here; contact
                  Service Desk for updates.
                </Alert>
              )}

              <Paper sx={{ p: 3 }}>
                <Stack direction="row" spacing={1} sx={{ flexWrap: 'wrap', mb: 2 }}>
                  <IncidentStateChip state={inc.state} label={inc.stateLabel} />
                  <PriorityChip priority={inc.priority} />
                  <Chip size="small" label={inc.category} variant="outlined" />
                  {(inc.subcategoryLabel || inc.subcategory) && (
                    <Chip size="small" label={inc.subcategoryLabel || inc.subcategory} variant="outlined" />
                  )}
                  <SyncStatusChip status={inc.syncStatus} />
                  <MajorIncidentProposalBadge
                    majorIncidentState={inc.majorIncidentState}
                    majorIncidentNumber={inc.majorIncidentNumber}
                    onClick={
                      inc.majorIncidentState && inc.majorIncidentState !== 'PROPOSED'
                        ? () => navigate(`/major-incidents/${inc.snSysId ?? inc.number}`)
                        : undefined
                    }
                  />
                  {inc.linkedProblemSysId && (
                    <Chip
                      size="small"
                      color="warning"
                      variant="outlined"
                      label={inc.linkedProblemNumber ? `Problem: ${inc.linkedProblemNumber}` : 'Linked Problem / RCA'}
                      onClick={!isEmployee ? () => navigate(`/problems/${inc.linkedProblemSysId}`) : undefined}
                      sx={!isEmployee ? { cursor: 'pointer' } : undefined}
                    />
                  )}
                </Stack>

                {inc.majorIncidentState === 'PROPOSED' && (
                  <Alert severity="warning" icon={<Flame size={18} />} sx={{ mb: 2.5 }}>
                    <Typography variant="subtitle2">
                      Major Incident Proposed · Awaiting Reviewer Approval
                    </Typography>
                    <Typography variant="body2" sx={{ mt: 0.5 }}>
                      Proposed by <strong>{inc.majorProposedByName || userName(inc.majorProposedBySysId)}</strong>
                      {inc.majorProposedAt ? ` on ${formatDateTime(inc.majorProposedAt)}` : ''}
                    </Typography>
                    {inc.majorProposalReason && (
                      <Typography variant="body2" sx={{ mt: 0.5, whiteSpace: 'pre-wrap' }}>
                        <strong>Justification / Business Impact:</strong> {inc.majorProposalReason}
                      </Typography>
                    )}
                    {isSelfProposal && isMajorIncidentManager && (
                      <Typography variant="caption" color="error.main" sx={{ display: 'block', mt: 0.75, fontWeight: 600 }}>
                        Self-approval policy: you cannot approve your own Major Incident proposal. Another Major Incident Manager must approve it (you may still reject it).
                      </Typography>
                    )}
                  </Alert>
                )}

                {!inc.majorIncidentState && inc.majorRejectionReason && (
                  <Alert severity="error" sx={{ mb: 2.5 }}>
                    <Typography variant="subtitle2">Major Incident Proposal Rejected</Typography>
                    <Typography variant="body2" sx={{ mt: 0.5 }}>
                      Reviewed by <strong>{inc.majorReviewedByName || userName(inc.majorReviewedBySysId)}</strong>
                      {inc.majorReviewedAt ? ` on ${formatDateTime(inc.majorReviewedAt)}` : ''} · Incident returned to In Progress.
                    </Typography>
                    <Typography variant="body2" sx={{ mt: 0.5, whiteSpace: 'pre-wrap' }}>
                      <strong>Rejection Reason:</strong> {inc.majorRejectionReason}
                    </Typography>
                  </Alert>
                )}

                <Typography variant="subtitle2" color="text.secondary" sx={{ mb: 0.75 }}>
                  Description
                </Typography>
                <Typography variant="body1" sx={{ whiteSpace: 'pre-wrap', lineHeight: 1.65 }}>
                  {inc.description}
                </Typography>

                {(inc.resolutionCode || inc.resolutionNotes) && (
                  <>
                    <Divider sx={{ my: 2.5 }} />
                    <Alert severity="success" icon={<CheckCircle2 size={18} />}>
                      <Typography variant="subtitle2">Resolution · {inc.resolutionCode}</Typography>
                      <Typography variant="body2" sx={{ mt: 0.5, whiteSpace: 'pre-wrap' }}>
                        {inc.resolutionNotes}
                      </Typography>
                    </Alert>
                  </>
                )}
              </Paper>

              {/* Comments & Work Notes */}
              <Paper sx={{ p: 3 }}>
                <Stack direction="row" spacing={1} sx={{ alignItems: 'center', mb: 2 }}>
                  <MessageSquare size={18} />
                  <Typography variant="h6">
                    Activity & {isEmployee ? 'Comments' : 'Comments / Work Notes'} ({comments.length})
                  </Typography>
                </Stack>

                <Stack spacing={1.5} sx={{ mb: canComment ? 3 : 0 }}>
                  {comments.map((c) => {
                    const isWorkNote = c.type === 'WORK_NOTE';
                    const authorDisplay = c.authorName ?? userName(c.authorSysId);
                    const sourceLabel = c.source === 'servicenow' ? 'ServiceNow' : 'ICC';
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
                            <Typography variant="subtitle2">{authorDisplay}</Typography>
                            <Chip
                              size="small"
                              label={isWorkNote ? 'Internal Work Note' : 'Customer Comment'}
                              color={isWorkNote ? 'warning' : 'default'}
                              variant="outlined"
                            />
                            <Chip
                              size="small"
                              label={sourceLabel}
                              color={c.source === 'servicenow' ? 'info' : 'default'}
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
                      No comments or notes recorded yet.
                    </Typography>
                  )}
                </Stack>

                {canComment && (
                  <Box
                    key={`incident-comment-form-${incidentId}`}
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
                        sx={{ maxWidth: 280 }}
                      >
                        <MenuItem value="COMMENT">Public Comment (visible to reporter)</MenuItem>
                        <MenuItem value="WORK_NOTE">Internal Work Note (engineers only)</MenuItem>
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
                          {commentMutation.isPending ? 'Posting & Syncing...' : 'Post Entry'}
                        </Button>
                      </Box>
                    </Stack>
                  </Box>
                )}
              </Paper>
            </Stack>
          </Grid>

          {/* Right Metadata & ServiceNow Sync Column */}
          <Grid size={{ xs: 12, lg: 4 }}>
            <Stack spacing={2.5}>
              <Paper sx={{ p: 3 }}>
                <Typography variant="h6" sx={{ mb: 2 }}>
                  Ticket Details
                </Typography>
                <Stack spacing={1.5}>
                  <MetaRow label="Incident Number" value={inc.number ?? '—'} />
                  {inc.majorIncidentNumber && (
                    <MetaRow label="Major Incident #" value={inc.majorIncidentNumber} />
                  )}
                  {inc.linkedProblemSysId && (
                    <MetaRow label="Linked Problem" value={inc.linkedProblemNumber || inc.linkedProblemSysId} />
                  )}
                  <MetaRow label="Category" value={inc.category || '—'} />
                  <MetaRow label="Subcategory" value={inc.subcategoryLabel || inc.subcategory || '—'} />
                  <MetaRow label="Assigned Group" value={inc.assignedGroupName || teamName(inc.assignedGroupSysId)} />
                  <MetaRow label="Assigned Engineer" value={inc.assignedToName || userName(inc.assignedToSysId)} />
                  <MetaRow label="Reporter" value={inc.reporterName || userName(inc.reporterSysId)} />
                  <MetaRow label="Impact" value={impactUrgencyLabel(inc.impact)} />
                  <MetaRow label="Urgency" value={impactUrgencyLabel(inc.urgency)} />
                  <MetaRow label="Created" value={formatDateTime(inc.createdAt)} />
                  <MetaRow label="Updated" value={formatDateTime(inc.updatedAt)} />
                  {inc.resolvedAt && <MetaRow label="Resolved" value={formatDateTime(inc.resolvedAt)} />}
                  {inc.closedAt && <MetaRow label="Closed" value={formatDateTime(inc.closedAt)} />}
                </Stack>
              </Paper>

              {slas.length > 0 && (
                <Paper sx={{ p: 3 }}>
                  <Stack direction="row" spacing={1} sx={{ alignItems: 'center', mb: 2 }}>
                    <Clock size={18} />
                    <Typography variant="h6">ServiceNow SLAs ({slas.length})</Typography>
                  </Stack>
                  <Stack spacing={1.25}>
                    {slas.map((sla) => (
                      <Box
                        key={sla.sysId}
                        sx={{
                          p: 1.5,
                          borderRadius: 1.5,
                          bgcolor: sla.breached ? '#fef2f2' : '#f8fafc',
                          border: `1px solid ${sla.breached ? '#fecaca' : '#e2e8f0'}`,
                        }}
                      >
                        <Stack direction="row" sx={{ justifyContent: 'space-between', alignItems: 'center', mb: 0.5 }}>
                          <Typography variant="subtitle2">{sla.slaName}</Typography>
                          <Chip
                            size="small"
                            color={sla.breached ? 'error' : 'info'}
                            label={sla.breached ? 'Breached' : sla.stage || 'Active'}
                          />
                        </Stack>
                        <Typography variant="caption" color="text.secondary">
                          Progress: {sla.percentage ?? '0'}% · Target: {sla.plannedEndTime || '—'}
                        </Typography>
                      </Box>
                    ))}
                  </Stack>
                </Paper>
              )}

              <Paper sx={{ p: 3 }}>
                <Stack direction="row" sx={{ justifyContent: 'space-between', alignItems: 'center', mb: 2 }}>
                  <Typography variant="h6">ServiceNow Sync</Typography>
                  <SyncStatusChip status={inc.syncStatus} />
                </Stack>

                <Stack spacing={1.5} sx={{ mb: 2 }}>
                  <MetaRow label="Incident Number" value={inc.number ?? '—'} />
                  <MetaRow label="Last Synced" value={formatDateTime(inc.lastSyncedAt)} />
                  <MetaRow label="Sync Source" value={inc.syncSource ?? 'servicenow'} />
                  {inc.snSysId && <MetaRow label="Internal sys_id" value={inc.snSysId} mono />}
                </Stack>

                {inc.syncError && (
                  <Alert severity="error" sx={{ mb: 2 }}>
                    {inc.syncError}
                  </Alert>
                )}

                {canPull && inc.snSysId && (
                  <Button
                    variant="outlined"
                    size="small"
                    startIcon={<CloudDownload size={15} />}
                    disabled={pullSyncMutation.isPending}
                    onClick={() => pullSyncMutation.mutate()}
                    fullWidth
                  >
                    {pullSyncMutation.isPending ? 'Refreshing...' : 'Pull Latest from ServiceNow'}
                  </Button>
                )}
              </Paper>
            </Stack>
          </Grid>
        </Grid>
      )}

      {/* Resolve Dialog */}
      <Dialog open={resolveOpen} onClose={() => setResolveOpen(false)} fullWidth maxWidth="sm">
        <DialogTitle>Resolve Incident {inc?.number}</DialogTitle>
        <Box
          component="form"
          onSubmit={(e: FormEvent) => {
            e.preventDefault();
            resolveMutation.mutate();
          }}
        >
          <DialogContent dividers>
            <Stack spacing={2}>
              <ApiErrorAlert error={resolveMutation.error} />
              <TextField
                select
                label="Resolution Code"
                value={resolutionCode || defaultCloseCode}
                onChange={(e) => setResolutionCode(e.target.value)}
                fullWidth
              >
                {(closeCodes.length ? closeCodes : [{ value: defaultCloseCode, label: defaultCloseCode }]).map((c) => (
                  <MenuItem key={c.value} value={c.value ?? ''}>
                    {c.label}
                  </MenuItem>
                ))}
              </TextField>
              <TextField
                label="Resolution Notes"
                value={resolutionNotes}
                onChange={(e) => setResolutionNotes(e.target.value)}
                required
                multiline
                minRows={3}
                fullWidth
              />
            </Stack>
          </DialogContent>
          <DialogActions>
            <Button onClick={() => setResolveOpen(false)}>Cancel</Button>
            <Button type="submit" variant="contained" color="success" disabled={resolveMutation.isPending}>
              {resolveMutation.isPending ? 'Resolving...' : 'Confirm Resolution'}
            </Button>
          </DialogActions>
        </Box>
      </Dialog>

      {/* Reopen Dialog */}
      <Dialog
        open={reopenOpen}
        onClose={() => {
          if (!reopenMutation.isPending) setReopenOpen(false);
        }}
        fullWidth
        maxWidth="sm"
      >
        <DialogTitle>Reopen Incident {inc?.number}</DialogTitle>
        <Box
          component="form"
          onSubmit={(e: FormEvent) => {
            e.preventDefault();
            if (!reopenReason.trim()) return;
            reopenMutation.mutate();
          }}
        >
          <DialogContent dividers>
            <Stack spacing={2}>
              <ApiErrorAlert error={reopenMutation.error} />
              <Alert severity="warning">
                Reopening returns this Resolved incident to In Progress in ServiceNow, resumes applicable SLAs, and
                records your reason in Activity &amp; Comments.
              </Alert>
              <TextField
                label="Reason"
                placeholder="Explain why the resolution did not resolve the issue..."
                value={reopenReason}
                onChange={(e) => setReopenReason(e.target.value)}
                required
                multiline
                minRows={3}
                slotProps={{ htmlInput: { maxLength: 2000 } }}
                fullWidth
              />
            </Stack>
          </DialogContent>
          <DialogActions>
            <Button onClick={() => setReopenOpen(false)} disabled={reopenMutation.isPending}>
              Cancel
            </Button>
            <Button
              type="submit"
              variant="contained"
              color="warning"
              disabled={reopenMutation.isPending || !reopenReason.trim()}
            >
              {reopenMutation.isPending ? 'Reopening...' : 'Confirm Reopen'}
            </Button>
          </DialogActions>
        </Box>
      </Dialog>

      {/* Reassign Dialog */}
      <Dialog open={reassignOpen} onClose={() => setReassignOpen(false)} fullWidth maxWidth="xs">
        <DialogTitle>Reassign Support Group</DialogTitle>
        <Box
          component="form"
          onSubmit={(e: FormEvent) => {
            e.preventDefault();
            reassignMutation.mutate();
          }}
        >
          <DialogContent dividers>
            <Stack spacing={2}>
              <ApiErrorAlert error={reassignMutation.error} />
              <Alert severity="info">
                Reassignment updates ServiceNow directly; ServiceNow business rules notify the receiving group.
              </Alert>
              <TextField
                select
                label="Target Group"
                value={newGroupSysId}
                onChange={(e) => setNewGroupSysId(e.target.value)}
                required
                fullWidth
              >
                {supportTeams.map((t) => (
                  <MenuItem key={t.id} value={t.snGroupSysId ?? t.id ?? ''}>
                    {t.name}
                  </MenuItem>
                ))}
              </TextField>
            </Stack>
          </DialogContent>
          <DialogActions>
            <Button onClick={() => setReassignOpen(false)}>Cancel</Button>
            <Button type="submit" variant="contained" disabled={reassignMutation.isPending || !newGroupSysId}>
              Reassign
            </Button>
          </DialogActions>
        </Box>
      </Dialog>

      {/* Edit Dialog */}
      <Dialog open={editOpen} onClose={() => setEditOpen(false)} fullWidth maxWidth="sm">
        <DialogTitle>Update Incident</DialogTitle>
        <Box
          component="form"
          onSubmit={(e: FormEvent) => {
            e.preventDefault();
            editMutation.mutate();
          }}
        >
          <DialogContent dividers>
            <Stack spacing={2}>
              <ApiErrorAlert error={editMutation.error} />
              <Stack direction={{ xs: 'column', sm: 'row' }} spacing={2}>
                <TextField
                  select
                  label="State (validated by ServiceNow)"
                  value={editState}
                  onChange={(e) => setEditState(e.target.value)}
                  fullWidth
                >
                  {(stateChoices.length
                    ? stateChoices
                    : [
                        { value: '1', label: 'New' },
                        { value: '2', label: 'In Progress' },
                        { value: '3', label: 'On Hold' },
                        { value: '6', label: 'Resolved' },
                        { value: '7', label: 'Closed' },
                      ]
                  ).map((s) => (
                    <MenuItem key={s.value} value={s.value ?? ''}>
                      {s.label}
                    </MenuItem>
                  ))}
                </TextField>
                <TextField
                  select
                  label="Assigned Engineer"
                  value={editAssigneeSysId}
                  onChange={(e) => setEditAssigneeSysId(e.target.value)}
                  fullWidth
                >
                  <MenuItem value="">Unassigned</MenuItem>
                  {supportUsers.map((u) => (
                    <MenuItem key={u.id} value={u.id ?? ''}>
                      {u.fullName} ({u.group})
                    </MenuItem>
                  ))}
                </TextField>
              </Stack>
              <TextField
                select
                label="Category"
                value={editCategory}
                onChange={(e) => {
                  setEditCategory(e.target.value);
                  setEditSubcategory('');
                }}
                fullWidth
              >
                <MenuItem value="">
                  <em>Select a category...</em>
                </MenuItem>
                {editCategory &&
                  !categories.some((c) => c.value === editCategory) && (
                    <MenuItem value={editCategory}>
                      {inc?.category || editCategory}
                    </MenuItem>
                  )}
                {categories.map((c) => (
                  <MenuItem key={c.value} value={c.value ?? ''}>
                    {c.label}
                  </MenuItem>
                ))}
              </TextField>
              <TextField
                select
                label="Subcategory"
                value={editSubcategory}
                onChange={(e) => setEditSubcategory(e.target.value)}
                disabled={!editCategory || editSubcategoriesQuery.isLoading || editSubcategories.length === 0}
                required={editNeedsSubcategory}
                helperText={
                  !editCategory
                    ? 'Select a Category first to load subcategories from ServiceNow.'
                    : editSubcategoriesQuery.isLoading
                      ? 'Loading subcategories live from ServiceNow...'
                      : editSubcategories.length === 0
                        ? 'No subcategories configured in ServiceNow for this category.'
                        : editNeedsSubcategory
                          ? 'Required by ServiceNow for this category.'
                          : 'Optional · Loaded live from ServiceNow (sys_choice).'
                }
                fullWidth
              >
                <MenuItem value="">
                  <em>{editNeedsSubcategory ? 'Select a subcategory...' : 'None (Optional)'}</em>
                </MenuItem>
                {editSubcategory &&
                  !editSubcategories.some((s) => s.value === editSubcategory) && (
                    <MenuItem value={editSubcategory}>
                      {inc?.subcategoryLabel || editSubcategory}
                    </MenuItem>
                  )}
                {editSubcategories.map((s) => (
                  <MenuItem key={s.value} value={s.value ?? ''}>
                    {s.label}
                  </MenuItem>
                ))}
              </TextField>
              <Stack direction="row" spacing={2}>
                <TextField
                  select
                  label="Impact"
                  value={editImpact}
                  onChange={(e) => setEditImpact(Number(e.target.value))}
                  fullWidth
                >
                  <MenuItem value={1}>1 · High</MenuItem>
                  <MenuItem value={2}>2 · Medium</MenuItem>
                  <MenuItem value={3}>3 · Low</MenuItem>
                </TextField>
                <TextField
                  select
                  label="Urgency"
                  value={editUrgency}
                  onChange={(e) => setEditUrgency(Number(e.target.value))}
                  fullWidth
                >
                  <MenuItem value={1}>1 · High</MenuItem>
                  <MenuItem value={2}>2 · Medium</MenuItem>
                  <MenuItem value={3}>3 · Low</MenuItem>
                </TextField>
              </Stack>
              <TextField
                label="Description"
                value={editDescription}
                onChange={(e) => setEditDescription(e.target.value)}
                multiline
                minRows={3}
                required
                fullWidth
              />
              {(editState === '6' || editState.toUpperCase() === 'RESOLVED') && (
                <>
                  <TextField
                    select
                    label="Resolution Code"
                    value={editResolutionCode || defaultCloseCode}
                    onChange={(e) => setEditResolutionCode(e.target.value)}
                    fullWidth
                  >
                    {(closeCodes.length ? closeCodes : [{ value: defaultCloseCode, label: defaultCloseCode }]).map((c) => (
                      <MenuItem key={c.value} value={c.value ?? ''}>
                        {c.label}
                      </MenuItem>
                    ))}
                  </TextField>
                  <TextField
                    label="Resolution Notes"
                    value={editResolutionNotes}
                    onChange={(e) => setEditResolutionNotes(e.target.value)}
                    required
                    multiline
                    minRows={2}
                    fullWidth
                  />
                </>
              )}
            </Stack>
          </DialogContent>
          <DialogActions>
            <Button onClick={() => setEditOpen(false)}>Cancel</Button>
            <Button
              type="submit"
              variant="contained"
              disabled={editMutation.isPending || !editCategory || (editNeedsSubcategory && !editSubcategory)}
            >
              Save & Sync Changes
            </Button>
          </DialogActions>
        </Box>
      </Dialog>

      {/* Declare Major Incident Dialog */}
      <Dialog open={majorOpen} onClose={() => setMajorOpen(false)} fullWidth maxWidth="sm">
        <DialogTitle>Declare Major Incident</DialogTitle>
        <Box
          component="form"
          onSubmit={(e: FormEvent) => {
            e.preventDefault();
            declareMajorMutation.mutate();
          }}
        >
          <DialogContent dividers>
            <Stack spacing={2}>
              <ApiErrorAlert error={declareMajorMutation.error} />
              <TextField
                label="War-Room Summary"
                value={miSummary}
                onChange={(e) => setMiSummary(e.target.value)}
                required
                fullWidth
              />
              <TextField
                label="Business Impact Summary"
                placeholder="Describe customer/business impact, affected regions, SLA risk..."
                value={miImpactSummary}
                onChange={(e) => setMiImpactSummary(e.target.value)}
                required
                multiline
                minRows={3}
                fullWidth
              />
              <TextField
                select
                label="Incident Commander"
                value={miCommanderSysId}
                onChange={(e) => setMiCommanderSysId(e.target.value)}
                fullWidth
              >
                <MenuItem value="">Assign to me</MenuItem>
                {supportUsers.map((u) => (
                  <MenuItem key={u.id} value={u.id ?? ''}>
                    {u.fullName} ({u.group})
                  </MenuItem>
                ))}
              </TextField>
            </Stack>
          </DialogContent>
          <DialogActions>
            <Button onClick={() => setMajorOpen(false)}>Cancel</Button>
            <Button type="submit" variant="contained" color="secondary" disabled={declareMajorMutation.isPending}>
              Declare Major Incident
            </Button>
          </DialogActions>
        </Box>
      </Dialog>

      {/* Propose Major Incident Dialog */}
      <Dialog open={proposeOpen} onClose={() => setProposeOpen(false)} fullWidth maxWidth="sm">
        <DialogTitle>Propose Major Incident · {inc?.number}</DialogTitle>
        <Box
          component="form"
          onSubmit={(e: FormEvent) => {
            e.preventDefault();
            proposeMajorMutation.mutate();
          }}
        >
          <DialogContent dividers>
            <Stack spacing={2}>
              <ApiErrorAlert error={proposeMajorMutation.error} />
              <Alert severity="info">
                Submitting a Major Incident proposal notifies Major Incident Managers in ServiceNow for approval.
              </Alert>
              <TextField
                label="Justification / Reason (include business impact)"
                placeholder="Explain outage scope, affected users/branches, revenue/SLA impact, and why escalation is required..."
                value={proposalReason}
                onChange={(e) => setProposalReason(e.target.value)}
                required
                multiline
                minRows={3}
                fullWidth
              />
            </Stack>
          </DialogContent>
          <DialogActions>
            <Button onClick={() => setProposeOpen(false)}>Cancel</Button>
            <Button
              type="submit"
              variant="contained"
              color="warning"
              disabled={proposeMajorMutation.isPending || !proposalReason.trim()}
            >
              {proposeMajorMutation.isPending ? 'Submitting...' : 'Submit Proposal'}
            </Button>
          </DialogActions>
        </Box>
      </Dialog>

      {/* Approve Major Incident Proposal Dialog */}
      <Dialog open={approveOpen} onClose={() => setApproveOpen(false)} fullWidth maxWidth="sm">
        <DialogTitle>Approve Major Incident Proposal · {inc?.number}</DialogTitle>
        <Box
          component="form"
          onSubmit={(e: FormEvent) => {
            e.preventDefault();
            approveProposalMutation.mutate();
          }}
        >
          <DialogContent dividers>
            <Stack spacing={2}>
              <ApiErrorAlert error={approveProposalMutation.error} />
              <Alert severity="warning">
                <Typography variant="body2">
                  Proposed by <strong>{inc?.majorProposedByName || userName(inc?.majorProposedBySysId)}</strong>
                </Typography>
                {inc?.majorProposalReason && (
                  <Typography variant="body2" sx={{ mt: 0.5 }}>
                    {inc.majorProposalReason}
                  </Typography>
                )}
              </Alert>
              <TextField
                label="Approval Comment (optional)"
                placeholder="Optional note for the war room & ServiceNow audit log..."
                value={approveComment}
                onChange={(e) => setApproveComment(e.target.value)}
                multiline
                minRows={2}
                fullWidth
              />
            </Stack>
          </DialogContent>
          <DialogActions>
            <Button onClick={() => setApproveOpen(false)}>Cancel</Button>
            <Button
              type="submit"
              variant="contained"
              color="success"
              disabled={approveProposalMutation.isPending}
            >
              {approveProposalMutation.isPending ? 'Declaring...' : 'Approve & Open War Room'}
            </Button>
          </DialogActions>
        </Box>
      </Dialog>

      {/* Reject Major Incident Proposal Dialog */}
      <Dialog open={rejectOpen} onClose={() => setRejectOpen(false)} fullWidth maxWidth="sm">
        <DialogTitle>Reject Major Incident Proposal · {inc?.number}</DialogTitle>
        <Box
          component="form"
          onSubmit={(e: FormEvent) => {
            e.preventDefault();
            rejectProposalMutation.mutate();
          }}
        >
          <DialogContent dividers>
            <Stack spacing={2}>
              <ApiErrorAlert error={rejectProposalMutation.error} />
              <Alert severity="info">
                Rejecting returns {inc?.number} to In Progress as a normal incident and displays your reason to the engineer.
              </Alert>
              <TextField
                label="Rejection Comment"
                placeholder="Explain why this does not qualify as a Major Incident or suggested next steps..."
                value={rejectComment}
                onChange={(e) => setRejectComment(e.target.value)}
                required
                multiline
                minRows={3}
                fullWidth
              />
            </Stack>
          </DialogContent>
          <DialogActions>
            <Button onClick={() => setRejectOpen(false)}>Cancel</Button>
            <Button
              type="submit"
              variant="contained"
              color="error"
              disabled={rejectProposalMutation.isPending || !rejectComment.trim()}
            >
              {rejectProposalMutation.isPending ? 'Rejecting...' : 'Reject Proposal'}
            </Button>
          </DialogActions>
        </Box>
      </Dialog>
    </Box>
  );
}

function MetaRow({ label, value, mono = false }: { label: string; value: string; mono?: boolean }) {
  return (
    <Stack direction="row" spacing={2} sx={{ justifyContent: 'space-between' }}>
      <Typography variant="body2" color="text.secondary">
        {label}
      </Typography>
      <Typography
        variant="body2"
        sx={{
          fontWeight: 600,
          textAlign: 'right',
          fontFamily: mono ? 'monospace' : 'inherit',
          wordBreak: 'break-all',
        }}
      >
        {value}
      </Typography>
    </Stack>
  );
}
