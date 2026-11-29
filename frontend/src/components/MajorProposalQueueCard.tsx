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
  Paper,
  Stack,
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableRow,
  TextField,
  Typography,
} from '@mui/material';
import { Check, Flame, X } from 'lucide-react';
import { incidentApi, unwrap } from '../api/client';
import { useAuth } from '../auth/AuthContext';
import { useDirectory } from '../hooks/useDirectory';
import { ApiErrorAlert } from './ApiErrorAlert';
import { formatDateTime } from '../utils/format';

interface ReviewTarget {
  number: string;
  mode: 'approve' | 'reject';
  proposer?: string;
  reason?: string;
}

export function MajorProposalQueueCard({
  title = 'Major Incident Proposals',
  showQueueLink = false,
  pageSize = 15,
}: {
  title?: string;
  showQueueLink?: boolean;
  pageSize?: number;
}) {
  const navigate = useNavigate();
  const queryClient = useQueryClient();
  const { user, isMajorIncidentManager } = useAuth();
  const { userName } = useDirectory();

  const [reviewTarget, setReviewTarget] = useState<ReviewTarget | null>(null);
  const [reviewComment, setReviewComment] = useState('');

  const proposalsQuery = useQuery({
    queryKey: ['major-proposals', pageSize],
    refetchInterval: 5000,
    enabled: isMajorIncidentManager,
    queryFn: () =>
      unwrap(incidentApi.GET('/api/incidents/major-proposals', { params: { query: { page: 0, size: pageSize } } })),
  });

  const invalidateAll = () => {
    void queryClient.invalidateQueries({ queryKey: ['major-proposals'] });
    void queryClient.invalidateQueries({ queryKey: ['major-incidents'] });
    void queryClient.invalidateQueries({ queryKey: ['incidents'] });
    void queryClient.invalidateQueries({ queryKey: ['dashboard'] });
  };

  const approveMutation = useMutation({
    mutationFn: ({ number, comment }: { number: string; comment?: string }) =>
      unwrap(
        incidentApi.POST('/api/incidents/{number}/major-proposal/approve', {
          params: { path: { number } },
          body: { comment: comment?.trim() || undefined },
        }),
      ),
    onSuccess: (updated) => {
      setReviewTarget(null);
      setReviewComment('');
      invalidateAll();
      const targetId = updated.snSysId ?? updated.id;
      if (targetId) navigate(`/major-incidents/${targetId}`);
    },
  });

  const rejectMutation = useMutation({
    mutationFn: ({ number, comment }: { number: string; comment: string }) =>
      unwrap(
        incidentApi.POST('/api/incidents/{number}/major-proposal/reject', {
          params: { path: { number } },
          body: { comment: comment.trim() },
        }),
      ),
    onSuccess: () => {
      setReviewTarget(null);
      setReviewComment('');
      invalidateAll();
    },
  });

  if (!isMajorIncidentManager) {
    return null;
  }

  const proposals = proposalsQuery.data?.items ?? [];
  const totalCount = proposalsQuery.data?.total ?? proposals.length;

  return (
    <>
      <Paper sx={{ overflow: 'hidden', mb: 3, border: proposals.length > 0 ? '1px solid #fdba74' : undefined }}>
        <Stack
          direction="row"
          sx={{
            justifyContent: 'space-between',
            alignItems: 'center',
            px: 3,
            py: 2,
            bgcolor: proposals.length > 0 ? '#fffbeb' : '#f8fafc',
            borderBottom: '1px solid #e2e8f0',
          }}
        >
          <Stack direction="row" spacing={1.25} sx={{ alignItems: 'center' }}>
            <Flame size={20} color="#d97706" />
            <Typography variant="h6">{title}</Typography>
            <Chip
              size="small"
              color={proposals.length > 0 ? 'warning' : 'default'}
              label={`${totalCount} Pending`}
            />
          </Stack>
          {showQueueLink && (
            <Button size="small" onClick={() => navigate('/major-incidents')}>
              Open Review Queue
            </Button>
          )}
        </Stack>

        {proposalsQuery.isLoading && <LinearProgress />}
        <ApiErrorAlert error={proposalsQuery.error} />

        <Box sx={{ overflowX: 'auto' }}>
          <Table size="small">
            <TableHead>
              <TableRow>
                <TableCell>Incident #</TableCell>
                <TableCell>Summary</TableCell>
                <TableCell>Proposed By</TableCell>
                <TableCell>Justification / Business Impact</TableCell>
                <TableCell>Proposed At</TableCell>
                <TableCell align="right">Review</TableCell>
              </TableRow>
            </TableHead>
            <TableBody>
              {proposals.map((p) => {
                const isSelf =
                  Boolean(p.majorProposedBySysId) &&
                  (p.majorProposedBySysId === user?.snUserSysId || p.majorProposedBySysId === user?.id);
                const num = p.number ?? p.id ?? '';
                const proposer = p.majorProposedByName || userName(p.majorProposedBySysId);
                return (
                  <TableRow key={p.id} hover>
                    <TableCell
                      sx={{ fontWeight: 700, color: 'primary.main', cursor: 'pointer', whiteSpace: 'nowrap' }}
                      onClick={() => navigate(`/incidents/${p.id}`)}
                    >
                      {p.number}
                    </TableCell>
                    <TableCell
                      sx={{ maxWidth: 220, overflow: 'hidden', textOverflow: 'ellipsis', whiteSpace: 'nowrap', cursor: 'pointer' }}
                      onClick={() => navigate(`/incidents/${p.id}`)}
                    >
                      {p.shortDescription}
                    </TableCell>
                    <TableCell>{proposer}</TableCell>
                    <TableCell sx={{ maxWidth: 300, overflow: 'hidden', textOverflow: 'ellipsis', whiteSpace: 'nowrap' }}>
                      {p.majorProposalReason || '—'}
                    </TableCell>
                    <TableCell sx={{ whiteSpace: 'nowrap' }}>{formatDateTime(p.majorProposedAt)}</TableCell>
                    <TableCell align="right" sx={{ whiteSpace: 'nowrap' }}>
                      <Stack direction="row" spacing={1} sx={{ justifyContent: 'flex-end' }}>
                        <Button
                          size="small"
                          variant="contained"
                          color="success"
                          startIcon={<Check size={14} />}
                          disabled={isSelf}
                          title={isSelf ? 'Proposers cannot approve their own proposal.' : undefined}
                          onClick={() => {
                            approveMutation.reset();
                            setReviewComment('');
                            setReviewTarget({
                              number: num,
                              mode: 'approve',
                              proposer,
                              reason: p.majorProposalReason ?? undefined,
                            });
                          }}
                        >
                          Approve
                        </Button>
                        <Button
                          size="small"
                          variant="outlined"
                          color="error"
                          startIcon={<X size={14} />}
                          onClick={() => {
                            rejectMutation.reset();
                            setReviewComment('');
                            setReviewTarget({
                              number: num,
                              mode: 'reject',
                              proposer,
                              reason: p.majorProposalReason ?? undefined,
                            });
                          }}
                        >
                          Reject
                        </Button>
                      </Stack>
                    </TableCell>
                  </TableRow>
                );
              })}
              {!proposalsQuery.isLoading && proposals.length === 0 && (
                <TableRow>
                  <TableCell colSpan={6} align="center" sx={{ py: 3, color: 'text.secondary' }}>
                    No pending Major Incident proposals awaiting review.
                  </TableCell>
                </TableRow>
              )}
            </TableBody>
          </Table>
        </Box>
      </Paper>

      <Dialog open={Boolean(reviewTarget)} onClose={() => setReviewTarget(null)} fullWidth maxWidth="sm">
        <DialogTitle>
          {reviewTarget?.mode === 'approve'
            ? `Approve Major Incident Proposal · ${reviewTarget.number}`
            : `Reject Major Incident Proposal · ${reviewTarget?.number}`}
        </DialogTitle>
        <Box
          component="form"
          onSubmit={(e: FormEvent) => {
            e.preventDefault();
            if (!reviewTarget) return;
            if (reviewTarget.mode === 'approve') {
              approveMutation.mutate({ number: reviewTarget.number, comment: reviewComment });
            } else {
              rejectMutation.mutate({ number: reviewTarget.number, comment: reviewComment });
            }
          }}
        >
          <DialogContent dividers>
            <Stack spacing={2}>
              <ApiErrorAlert error={approveMutation.error ?? rejectMutation.error} />
              {reviewTarget?.reason && (
                <Alert severity="info">
                  <strong>{reviewTarget.proposer}:</strong> {reviewTarget.reason}
                </Alert>
              )}
              <TextField
                label={reviewTarget?.mode === 'approve' ? 'Approval Comment (optional)' : 'Rejection Comment'}
                value={reviewComment}
                onChange={(e) => setReviewComment(e.target.value)}
                required={reviewTarget?.mode === 'reject'}
                multiline
                minRows={3}
                fullWidth
              />
            </Stack>
          </DialogContent>
          <DialogActions>
            <Button onClick={() => setReviewTarget(null)}>Cancel</Button>
            <Button
              type="submit"
              variant="contained"
              color={reviewTarget?.mode === 'approve' ? 'success' : 'error'}
              disabled={
                approveMutation.isPending ||
                rejectMutation.isPending ||
                (reviewTarget?.mode === 'reject' && !reviewComment.trim())
              }
            >
              {reviewTarget?.mode === 'approve' ? 'Approve & Open War Room' : 'Reject Proposal'}
            </Button>
          </DialogActions>
        </Box>
      </Dialog>
    </>
  );
}
