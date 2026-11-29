import { useState, type FormEvent } from 'react';
import { useNavigate, useParams } from 'react-router-dom';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import {
  Box,
  Button,
  Chip,
  Grid,
  LinearProgress,
  Paper,
  Stack,
  Step,
  StepLabel,
  Stepper,
  TextField,
  Typography,
} from '@mui/material';
import { ArrowLeft, ArrowRight, Clock, FileSearch, Send } from 'lucide-react';
import { majorIncidentApi, unwrap } from '../../api/client';
import { useDirectory } from '../../hooks/useDirectory';
import { PageHeader } from '../../components/PageHeader';
import { ApiErrorAlert } from '../../components/ApiErrorAlert';
import { MajorIncidentStatusChip, SyncStatusChip } from '../../components/StatusChips';
import { formatDateTime } from '../../utils/format';

const STEPS = ['DECLARED', 'MITIGATING', 'RESOLVED', 'CLOSED'] as const;

export function MajorIncidentDetailPage() {
  const { id } = useParams();
  const miId = id ?? '';
  const navigate = useNavigate();
  const queryClient = useQueryClient();
  const { userName } = useDirectory();

  const [timelineText, setTimelineText] = useState('');

  const detailQuery = useQuery({
    queryKey: ['major-incident', miId],
    refetchInterval: 5000,
    queryFn: () => unwrap(majorIncidentApi.GET('/api/major-incidents/{id}', { params: { path: { id: miId } } })),
    enabled: miId.length > 0,
  });

  const refresh = () => {
    void queryClient.invalidateQueries({ queryKey: ['major-incident', miId] });
    void queryClient.invalidateQueries({ queryKey: ['major-incidents'] });
    void queryClient.invalidateQueries({ queryKey: ['incidents'] });
    void queryClient.invalidateQueries({ queryKey: ['dashboard'] });
  };

  const statusMutation = useMutation({
    mutationFn: (nextStatus: string) =>
      unwrap(
        majorIncidentApi.PATCH('/api/major-incidents/{id}/status', {
          params: { path: { id: miId } },
          body: { status: nextStatus },
        }),
      ),
    onSuccess: refresh,
  });

  const timelineMutation = useMutation({
    mutationFn: () =>
      unwrap(
        majorIncidentApi.POST('/api/major-incidents/{id}/timeline', {
          params: { path: { id: miId } },
          body: { text: timelineText.trim() },
        }),
      ),
    onSuccess: () => {
      setTimelineText('');
      refresh();
    },
  });

  const mi = detailQuery.data?.majorIncident;
  const timeline = detailQuery.data?.timeline ?? [];

  const currentIndex = mi?.status ? STEPS.indexOf(mi.status as (typeof STEPS)[number]) : 0;
  const allowedNext = mi?.allowedNextStatuses ?? [];

  return (
    <Box>
      <PageHeader
        breadcrumb={
          <Button size="small" startIcon={<ArrowLeft size={15} />} onClick={() => navigate('/major-incidents')} sx={{ px: 0 }}>
            Back to Major Incidents
          </Button>
        }
        title={
          mi
            ? `${mi.majorIncidentNumber ? `${mi.majorIncidentNumber} (${mi.incidentNumber})` : `Major Incident ${mi.incidentNumber}`} · ${mi.summary}`
            : `Major Incident ${id}`
        }
        subtitle={
          mi
            ? `Declared by ${mi.declaredByName || userName(mi.declaredBySysId)} · ${formatDateTime(mi.declaredAt)} · Last Synced: ${formatDateTime(mi.lastSyncedAt)}`
            : undefined
        }
        actions={
          mi && (
            <>
              <Button variant="outlined" onClick={() => navigate(`/incidents/${mi.incidentSysId ?? mi.incidentNumber}`)}>
                View Incident {mi.incidentNumber}
              </Button>
              {(mi.status === 'DECLARED' || mi.status === 'MITIGATING' || mi.status === 'RESOLVED' || mi.status === 'CLOSED') && (
                <Button
                  variant="outlined"
                  startIcon={<FileSearch size={16} />}
                  onClick={() =>
                    navigate(
                      `/problems?createFromMi=${encodeURIComponent(mi.incidentNumber ?? mi.id ?? '')}&inc=${encodeURIComponent(mi.incidentSysId ?? mi.id ?? '')}`,
                    )
                  }
                >
                  Create Problem & RCA
                </Button>
              )}
              {allowedNext.map((nextStatus) => (
                <Button
                  key={nextStatus}
                  variant="contained"
                  color={nextStatus === 'RESOLVED' ? 'success' : 'primary'}
                  endIcon={<ArrowRight size={16} />}
                  disabled={statusMutation.isPending}
                  onClick={() => statusMutation.mutate(nextStatus)}
                >
                  Move to {nextStatus}
                </Button>
              ))}
            </>
          )
        }
      />

      {detailQuery.isLoading && <LinearProgress sx={{ mb: 2 }} />}
      <ApiErrorAlert error={detailQuery.error ?? statusMutation.error ?? timelineMutation.error} />

      {mi && (
        <Stack spacing={2.5}>
          <Paper sx={{ p: 3 }}>
            <Typography variant="subtitle2" color="text.secondary" sx={{ mb: 2 }}>
              War-Room Lifecycle
            </Typography>
            <Stepper activeStep={currentIndex} alternativeLabel>
              {STEPS.map((label) => (
                <Step key={label}>
                  <StepLabel>{label}</StepLabel>
                </Step>
              ))}
            </Stepper>
          </Paper>

          <Grid container spacing={2.5}>
            <Grid size={{ xs: 12, lg: 8 }}>
              <Paper sx={{ p: 3 }}>
                <Stack direction="row" spacing={1} sx={{ alignItems: 'center', mb: 2 }}>
                  <Clock size={18} />
                  <Typography variant="h6">War-Room Timeline ({timeline.length})</Typography>
                </Stack>

                <Stack spacing={1.5} sx={{ mb: mi.status !== 'CLOSED' ? 3 : 0 }}>
                  {timeline.map((entry) => (
                    <Box
                      key={entry.id}
                      sx={{
                        p: 2,
                        borderRadius: 2,
                        bgcolor: entry.entryType === 'STATUS_CHANGE' ? '#eff6ff' : '#f8fafc',
                        border: `1px solid ${entry.entryType === 'STATUS_CHANGE' ? '#bfdbfe' : '#e2e8f0'}`,
                      }}
                    >
                      <Stack direction="row" sx={{ justifyContent: 'space-between', alignItems: 'center', mb: 0.5 }}>
                        <Stack direction="row" spacing={1} sx={{ alignItems: 'center' }}>
                          <Typography variant="subtitle2">{entry.authorName ?? 'ServiceNow'}</Typography>
                          <Chip size="small" label={entry.entryType} variant="outlined" />
                        </Stack>
                        <Typography variant="caption" color="text.secondary">
                          {formatDateTime(entry.createdAt)}
                        </Typography>
                      </Stack>
                      <Typography variant="body2" sx={{ whiteSpace: 'pre-wrap' }}>
                        {entry.text}
                      </Typography>
                    </Box>
                  ))}
                  {timeline.length === 0 && (
                    <Typography variant="body2" color="text.secondary">
                      No timeline updates yet.
                    </Typography>
                  )}
                </Stack>

                {mi.status !== 'CLOSED' && (
                  <Box
                    key={`warroom-form-${miId}`}
                    component="form"
                    onSubmit={(e: FormEvent) => {
                      e.preventDefault();
                      timelineMutation.mutate();
                    }}
                  >
                    <Stack direction={{ xs: 'column', sm: 'row' }} spacing={1.5}>
                      <TextField
                        size="small"
                        label="Post war-room timeline update..."
                        value={timelineText}
                        onChange={(e) => setTimelineText(e.target.value)}
                        required
                        fullWidth
                      />
                      <Button
                        type="submit"
                        variant="contained"
                        endIcon={<Send size={15} />}
                        disabled={timelineMutation.isPending || !timelineText.trim()}
                        sx={{ flexShrink: 0 }}
                      >
                        Post Update
                      </Button>
                    </Stack>
                  </Box>
                )}
              </Paper>
            </Grid>

            <Grid size={{ xs: 12, lg: 4 }}>
              <Paper sx={{ p: 3 }}>
                <Stack direction="row" sx={{ justifyContent: 'space-between', alignItems: 'center', mb: 2 }}>
                  <Typography variant="h6">Command Details</Typography>
                  <MajorIncidentStatusChip status={mi.status} />
                </Stack>
                <Stack spacing={1.5}>
                  {mi.majorIncidentNumber && (
                    <Stack direction="row" sx={{ justifyContent: 'space-between' }}>
                      <Typography variant="body2" color="text.secondary">Major Incident #</Typography>
                      <Typography variant="body2" sx={{ fontWeight: 700, color: 'error.main' }}>
                        {mi.majorIncidentNumber}
                      </Typography>
                    </Stack>
                  )}
                  <Box>
                    <Typography variant="caption" color="text.secondary">
                      Business Impact Summary
                    </Typography>
                    <Typography variant="body2" sx={{ mt: 0.5, whiteSpace: 'pre-wrap' }}>
                      {mi.impactSummary}
                    </Typography>
                  </Box>
                  {mi.proposedBySysId && (
                    <Stack direction="row" sx={{ justifyContent: 'space-between' }}>
                      <Typography variant="body2" color="text.secondary">Proposed By</Typography>
                      <Typography variant="body2" sx={{ fontWeight: 600 }}>
                        {mi.proposedByName || userName(mi.proposedBySysId)}
                      </Typography>
                    </Stack>
                  )}
                  <Stack direction="row" sx={{ justifyContent: 'space-between' }}>
                    <Typography variant="body2" color="text.secondary">Commander</Typography>
                    <Typography variant="body2" sx={{ fontWeight: 600 }}>
                      {mi.commanderName || userName(mi.commanderSysId)}
                    </Typography>
                  </Stack>
                  <Stack direction="row" sx={{ justifyContent: 'space-between' }}>
                    <Typography variant="body2" color="text.secondary">Declared By</Typography>
                    <Typography variant="body2" sx={{ fontWeight: 600 }}>
                      {mi.declaredByName || userName(mi.declaredBySysId)}
                    </Typography>
                  </Stack>
                  <Stack direction="row" sx={{ justifyContent: 'space-between' }}>
                    <Typography variant="body2" color="text.secondary">Linked Incident</Typography>
                    <Typography variant="body2" sx={{ fontWeight: 600 }}>{mi.incidentNumber}</Typography>
                  </Stack>
                  <Stack direction="row" sx={{ justifyContent: 'space-between', alignItems: 'center' }}>
                    <Typography variant="body2" color="text.secondary">ServiceNow Sync</Typography>
                    <SyncStatusChip status={mi.syncStatus} />
                  </Stack>
                  <Stack direction="row" sx={{ justifyContent: 'space-between' }}>
                    <Typography variant="body2" color="text.secondary">Last Synced</Typography>
                    <Typography variant="body2" sx={{ fontWeight: 600 }}>{formatDateTime(mi.lastSyncedAt)}</Typography>
                  </Stack>
                  {mi.resolvedAt && (
                    <Stack direction="row" sx={{ justifyContent: 'space-between' }}>
                      <Typography variant="body2" color="text.secondary">Resolved At</Typography>
                      <Typography variant="body2" sx={{ fontWeight: 600 }}>{formatDateTime(mi.resolvedAt)}</Typography>
                    </Stack>
                  )}
                  {mi.closedAt && (
                    <Stack direction="row" sx={{ justifyContent: 'space-between' }}>
                      <Typography variant="body2" color="text.secondary">Closed At</Typography>
                      <Typography variant="body2" sx={{ fontWeight: 600 }}>{formatDateTime(mi.closedAt)}</Typography>
                    </Stack>
                  )}
                </Stack>
              </Paper>
            </Grid>
          </Grid>
        </Stack>
      )}
    </Box>
  );
}
