import { useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { useQuery } from '@tanstack/react-query';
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
import { CheckCircle2, Clock, Flame, LayoutGrid, Plus, RefreshCw, Ticket } from 'lucide-react';
import { incidentApi, unwrap } from '../../api/client';
import { useAuth } from '../../auth/AuthContext';
import { useDirectory } from '../../hooks/useDirectory';
import { PageHeader } from '../../components/PageHeader';
import { ApiErrorAlert } from '../../components/ApiErrorAlert';
import { HorizontalBarChart, KpiCard } from '../../components/Charts';
import { IncidentStateChip, PriorityChip, SyncStatusChip } from '../../components/StatusChips';
import { CreateIncidentDialog } from '../incidents/CreateIncidentDialog';
import { formatDateTime } from '../../utils/format';

export function EmployeeDashboard() {
  const { user } = useAuth();
  const { teamName, userName } = useDirectory();
  const navigate = useNavigate();
  const [createOpen, setCreateOpen] = useState(false);

  const summaryQuery = useQuery({
    queryKey: ['incident-summary', 'mine'],
    refetchInterval: 8000,
    queryFn: () => unwrap(incidentApi.GET('/api/incidents/summary', { params: { query: { scope: 'mine' } } })),
  });

  const myIncidentsQuery = useQuery({
    queryKey: ['incidents', 'mine', 'employee-dash'],
    refetchInterval: 8000,
    queryFn: () =>
      unwrap(incidentApi.GET('/api/incidents', { params: { query: { scope: 'mine', page: 0, size: 10 } } })),
  });

  const summary = summaryQuery.data;
  const items = myIncidentsQuery.data?.items ?? [];

  return (
    <Box>
      <PageHeader
        title={`Welcome, ${user?.fullName ?? user?.email}`}
        subtitle="Create incidents, submit Service Catalog requests, and view read-only status updates synchronized with ServiceNow."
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
                void myIncidentsQuery.refetch();
              }}
            >
              Refresh
            </Button>
            <Button variant="outlined" startIcon={<LayoutGrid size={16} />} onClick={() => navigate('/catalog')}>
              Service Catalog
            </Button>
            <Button variant="contained" startIcon={<Plus size={16} />} onClick={() => setCreateOpen(true)}>
              Report New Incident
            </Button>
          </>
        }
      />

      {(myIncidentsQuery.isLoading || summaryQuery.isLoading) && <LinearProgress sx={{ mb: 2 }} />}
      <ApiErrorAlert error={myIncidentsQuery.error ?? summaryQuery.error} />

      <Grid container spacing={2.5} sx={{ mb: 3 }}>
        <Grid size={{ xs: 12, sm: 6, lg: 3 }}>
          <KpiCard
            label="My Total Incidents"
            value={summary?.total ?? items.length}
            subtitle="Reported by you"
            icon={<Ticket size={22} />}
            accentColor="#1e40af"
          />
        </Grid>
        <Grid size={{ xs: 12, sm: 6, lg: 3 }}>
          <KpiCard
            label="Open / Active"
            value={summary?.openCount ?? 0}
            subtitle="New or in progress"
            icon={<Clock size={22} />}
            accentColor="#d97706"
          />
        </Grid>
        <Grid size={{ xs: 12, sm: 6, lg: 3 }}>
          <KpiCard
            label="Resolved & Closed"
            value={summary?.resolvedCount ?? 0}
            subtitle="Completed tickets"
            icon={<CheckCircle2 size={22} />}
            accentColor="#059669"
          />
        </Grid>
        <Grid size={{ xs: 12, sm: 6, lg: 3 }}>
          <KpiCard
            label="High Priority (P1–P2)"
            value={summary?.highPriorityCount ?? 0}
            subtitle="Active critical/high"
            icon={<Flame size={22} />}
            accentColor="#dc2626"
          />
        </Grid>
      </Grid>

      <Grid container spacing={2.5} sx={{ mb: 3 }}>
        <Grid size={{ xs: 12, md: 5 }}>
          <Paper sx={{ p: 3, height: '100%' }}>
            <Typography variant="h6" sx={{ mb: 2 }}>
              My Tickets by Status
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
        <Grid size={{ xs: 12, md: 7 }}>
          <Paper
            sx={{
              p: 3,
              height: '100%',
              display: 'flex',
              flexDirection: 'column',
              justifyContent: 'space-between',
              background: 'linear-gradient(135deg, #eff6ff 0%, #ffffff 100%)',
            }}
          >
            <Box>
              <Typography variant="h6" sx={{ mb: 1 }}>
                Self-Service & Service Catalog
              </Typography>
              <Typography variant="body2" color="text.secondary" sx={{ mb: 2.5, lineHeight: 1.6 }}>
                Submit requests through the IT Service Catalog or report an incident directly. Your ticket receives a
                single unified INC number synchronized across ICC and ServiceNow.
              </Typography>
            </Box>
            <Stack direction="row" spacing={1.5} useFlexGap sx={{ flexWrap: 'wrap' }}>
              <Button variant="contained" startIcon={<Plus size={16} />} onClick={() => setCreateOpen(true)}>
                Report Incident
              </Button>
              <Button variant="outlined" startIcon={<LayoutGrid size={16} />} onClick={() => navigate('/catalog')}>
                Browse Catalog
              </Button>
              <Button variant="text" onClick={() => navigate('/incidents')}>
                My Incidents
              </Button>
            </Stack>
          </Paper>
        </Grid>
      </Grid>

      <Paper sx={{ overflow: 'hidden' }}>
        <Stack direction="row" sx={{ justifyContent: 'space-between', alignItems: 'center', px: 3, py: 2 }}>
          <Typography variant="h6">My Recent Incidents</Typography>
          <Button size="small" onClick={() => navigate('/incidents')}>
            View all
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
                <TableCell>Assigned Group</TableCell>
                <TableCell>Assignee</TableCell>
                <TableCell>Sync Status</TableCell>
                <TableCell>Updated</TableCell>
              </TableRow>
            </TableHead>
            <TableBody>
              {items.slice(0, 10).map((row) => (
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
                  <TableCell>{row.assignedGroupName || teamName(row.assignedGroupSysId)}</TableCell>
                  <TableCell>{row.assignedToName || userName(row.assignedToSysId)}</TableCell>
                  <TableCell>
                    <SyncStatusChip status={row.syncStatus} />
                  </TableCell>
                  <TableCell sx={{ whiteSpace: 'nowrap' }}>{formatDateTime(row.updatedAt)}</TableCell>
                </TableRow>
              ))}
              {!myIncidentsQuery.isLoading && items.length === 0 && (
                <TableRow>
                  <TableCell colSpan={10} align="center" sx={{ py: 4, color: 'text.secondary' }}>
                    You have not reported any incidents yet.
                  </TableCell>
                </TableRow>
              )}
            </TableBody>
          </Table>
        </Box>
      </Paper>

      <CreateIncidentDialog
        open={createOpen}
        onClose={() => setCreateOpen(false)}
        onCreated={(id) => {
          setCreateOpen(false);
          navigate(`/incidents/${id}`);
        }}
      />
    </Box>
  );
}
