import { useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import {
  Box,
  Button,
  Chip,
  LinearProgress,
  Paper,
  Tab,
  Table,
  TableBody,
  TableCell,
  TableHead,
  TablePagination,
  TableRow,
  Tabs,
} from '@mui/material';
import { RefreshCw } from 'lucide-react';
import { assignmentApi, incidentApi, majorIncidentApi, rcaApi, unwrap } from '../../api/client';
import { useDirectory } from '../../hooks/useDirectory';
import { PageHeader } from '../../components/PageHeader';
import { ApiErrorAlert } from '../../components/ApiErrorAlert';
import { formatDateTime } from '../../utils/format';

type AuditServiceTab = 'incident' | 'major-incident' | 'rca' | 'assignment';

export function AuditTrailsPage() {
  const { userName } = useDirectory();
  const [tab, setTab] = useState<AuditServiceTab>('incident');
  const [page, setPage] = useState(0);
  const [size, setSize] = useState(15);

  const auditQuery = useQuery({
    queryKey: ['audit', tab, page, size],
    refetchInterval: 10000,
    queryFn: () => {
      const q = { params: { query: { page, size } } };
      switch (tab) {
        case 'incident':
          return unwrap(incidentApi.GET('/api/incidents/audit', q));
        case 'major-incident':
          return unwrap(majorIncidentApi.GET('/api/major-incidents/audit', q));
        case 'rca':
          return unwrap(rcaApi.GET('/api/problems/audit', q));
        case 'assignment':
          return unwrap(assignmentApi.GET('/api/assignment/audit', q));
      }
    },
  });

  const rows = auditQuery.data?.items ?? [];
  const total = auditQuery.data?.total ?? 0;

  return (
    <Box>
      <PageHeader
        title="System Audit Trails"
        subtitle="Immutable cross-service audit logs with actor attribution and request correlation IDs."
        actions={
          <Button variant="outlined" startIcon={<RefreshCw size={16} />} onClick={() => void auditQuery.refetch()}>
            Refresh
          </Button>
        }
      />

      <ApiErrorAlert error={auditQuery.error} />

      <Paper sx={{ mb: 2.5 }}>
        <Tabs
          value={tab}
          onChange={(_, v) => {
            setTab(v);
            setPage(0);
          }}
          sx={{ px: 2 }}
        >
          <Tab value="incident" label="Incident & ServiceNow" />
          <Tab value="major-incident" label="Major Incident" />
          <Tab value="rca" label="RCA & Problems" />
          <Tab value="assignment" label="Assignment" />
        </Tabs>
      </Paper>

      <Paper sx={{ overflow: 'hidden' }}>
        {auditQuery.isLoading && <LinearProgress />}
        <Box sx={{ overflowX: 'auto' }}>
          <Table size="small">
            <TableHead>
              <TableRow>
                <TableCell>Timestamp</TableCell>
                <TableCell>Actor</TableCell>
                <TableCell>Action</TableCell>
                <TableCell>Entity</TableCell>
                <TableCell>Details</TableCell>
                <TableCell>Correlation ID</TableCell>
              </TableRow>
            </TableHead>
            <TableBody>
              {rows.map((row) => (
                <TableRow key={row.id} hover>
                  <TableCell sx={{ whiteSpace: 'nowrap' }}>{formatDateTime(row.createdAt)}</TableCell>
                  <TableCell>{row.actorSysId ? userName(row.actorSysId) : 'System'}</TableCell>
                  <TableCell>
                    <Chip
                      size="small"
                      label={row.action}
                      color={
                        row.action?.includes('FAILED') || row.action?.includes('VIOLATION')
                          ? 'error'
                          : row.action?.includes('SERVICENOW')
                          ? 'success'
                          : 'default'
                      }
                      variant="outlined"
                    />
                  </TableCell>
                  <TableCell sx={{ whiteSpace: 'nowrap' }}>
                    {row.entityType} {row.entityRef ? `· ${row.entityRef}` : ''}
                  </TableCell>
                  <TableCell sx={{ maxWidth: 320, wordBreak: 'break-word' }}>{row.details ?? '—'}</TableCell>
                  <TableCell sx={{ fontFamily: 'monospace', fontSize: '0.75rem' }}>
                    {row.correlationId ?? '—'}
                  </TableCell>
                </TableRow>
              ))}
              {!auditQuery.isLoading && rows.length === 0 && (
                <TableRow>
                  <TableCell colSpan={6} align="center" sx={{ py: 5, color: 'text.secondary' }}>
                    No audit events recorded for this service yet.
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
          rowsPerPageOptions={[15, 25, 50]}
        />
      </Paper>
    </Box>
  );
}
