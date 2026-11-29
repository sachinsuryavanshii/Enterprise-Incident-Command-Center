import { useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { useQuery } from '@tanstack/react-query';
import {
  Box,
  Button,
  Chip,
  InputAdornment,
  LinearProgress,
  MenuItem,
  Paper,
  Stack,
  Tab,
  Table,
  TableBody,
  TableCell,
  TableHead,
  TablePagination,
  TableRow,
  Tabs,
  TextField,
} from '@mui/material';
import { Plus, RefreshCw, Search } from 'lucide-react';
import { incidentApi, unwrap } from '../../api/client';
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
import { CreateIncidentDialog } from './CreateIncidentDialog';
import { formatDateTime } from '../../utils/format';

export function IncidentsPage() {
  const { isAdmin, isItil, isEmployee, canCreateIncident } = useAuth();
  const { teamName, userName } = useDirectory();
  const navigate = useNavigate();

  const defaultScope = isAdmin ? 'all' : isItil ? 'team' : 'mine';
  const [scope, setScope] = useState<'mine' | 'team' | 'all'>(defaultScope);
  const [stateFilter, setStateFilter] = useState<string>('');
  const [categoryFilter, setCategoryFilter] = useState<string>('');
  const [subcategoryFilter, setSubcategoryFilter] = useState<string>('');
  const [searchInput, setSearchInput] = useState('');
  const [page, setPage] = useState(0);
  const [size, setSize] = useState(10);
  const [createOpen, setCreateOpen] = useState(false);

  const metadataQuery = useIncidentMetadata();
  const filterSubcategoriesQuery = useIncidentSubcategories(categoryFilter);

  const listQuery = useQuery({
    queryKey: ['incidents', scope, stateFilter, categoryFilter, subcategoryFilter, searchInput, page, size],
    refetchInterval: 8000,
    queryFn: () =>
      unwrap(
        incidentApi.GET('/api/incidents', {
          params: {
            query: {
              scope,
              state: stateFilter || undefined,
              category: categoryFilter || undefined,
              subcategory: subcategoryFilter || undefined,
              q: searchInput.trim() || undefined,
              page,
              size,
            },
          },
        }),
      ),
  });

  const rows = listQuery.data?.items ?? [];
  const total = listQuery.data?.total ?? 0;
  const latestSync = rows[0]?.lastSyncedAt ?? (listQuery.dataUpdatedAt ? new Date(listQuery.dataUpdatedAt).toISOString() : undefined);
  const categories = metadataQuery.data?.categories ?? [];
  const filterSubcategories = filterSubcategoriesQuery.data?.subcategories ?? [];
  const stateChoices = metadataQuery.data?.states ?? [
    { value: '1', label: 'New' },
    { value: '2', label: 'In Progress' },
    { value: '3', label: 'On Hold' },
    { value: '6', label: 'Resolved' },
    { value: '7', label: 'Closed' },
  ];

  return (
    <Box>
      <PageHeader
        title="Incident Management"
        subtitle={
          isEmployee
            ? 'View your own reported incidents (read-only after creation).'
            : 'Search, triage, assign, and synchronize operational incidents live with ServiceNow.'
        }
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
            {canCreateIncident && (
              <Button variant="contained" startIcon={<Plus size={16} />} onClick={() => setCreateOpen(true)}>
                Report Incident
              </Button>
            )}
          </>
        }
      />

      <ApiErrorAlert error={listQuery.error} />

      <Paper sx={{ mb: 2.5 }}>
        <Tabs
          value={scope}
          onChange={(_, val) => {
            setScope(val);
            setPage(0);
          }}
          sx={{ px: 2, borderBottom: '1px solid #e2e8f0' }}
        >
          {isAdmin && <Tab value="all" label="All Incidents" />}
          {isItil && <Tab value="team" label="My Group Queue" />}
          <Tab value="mine" label="My Reported" />
        </Tabs>

        <Stack direction={{ xs: 'column', sm: 'row' }} spacing={2} sx={{ p: 2 }}>
          <TextField
            size="small"
            placeholder="Search by INC number or description..."
            value={searchInput}
            onChange={(e) => {
              setSearchInput(e.target.value);
              setPage(0);
            }}
            sx={{ flex: 1 }}
            slotProps={{
              input: {
                startAdornment: (
                  <InputAdornment position="start">
                    <Search size={16} color="#64748b" />
                  </InputAdornment>
                ),
              },
            }}
          />
          <TextField
            select
            size="small"
            label="Category"
            value={categoryFilter}
            onChange={(e) => {
              setCategoryFilter(e.target.value);
              setSubcategoryFilter('');
              setPage(0);
            }}
            sx={{ minWidth: 180 }}
          >
            <MenuItem value="">All Categories</MenuItem>
            {categories.map((c) => (
              <MenuItem key={c.value} value={c.value ?? ''}>
                {c.label}
              </MenuItem>
            ))}
          </TextField>
          <TextField
            select
            size="small"
            label="Subcategory"
            value={subcategoryFilter}
            onChange={(e) => {
              setSubcategoryFilter(e.target.value);
              setPage(0);
            }}
            disabled={!categoryFilter || filterSubcategoriesQuery.isLoading || filterSubcategories.length === 0}
            sx={{ minWidth: 180 }}
          >
            <MenuItem value="">All Subcategories</MenuItem>
            {filterSubcategories.map((s) => (
              <MenuItem key={s.value} value={s.value ?? ''}>
                {s.label}
              </MenuItem>
            ))}
          </TextField>
          <TextField
            select
            size="small"
            label="State"
            value={stateFilter}
            onChange={(e) => {
              setStateFilter(e.target.value);
              setPage(0);
            }}
            sx={{ minWidth: 180 }}
          >
            <MenuItem value="">All States</MenuItem>
            {stateChoices.map((s) => (
              <MenuItem key={s.value} value={s.value ?? ''}>
                {s.label}
              </MenuItem>
            ))}
          </TextField>
        </Stack>
      </Paper>

      <Paper sx={{ overflow: 'hidden' }}>
        {listQuery.isLoading && <LinearProgress />}
        <Box sx={{ overflowX: 'auto' }}>
          <Table>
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
                <TableCell>Last Synced</TableCell>
                <TableCell>Updated</TableCell>
              </TableRow>
            </TableHead>
            <TableBody>
              {rows.map((row) => (
                <TableRow
                  key={row.id}
                  hover
                  onClick={() => navigate(`/incidents/${row.id}`)}
                  sx={{ cursor: 'pointer' }}
                >
                  <TableCell sx={{ fontWeight: 700, whiteSpace: 'nowrap', color: 'primary.main' }}>
                    {row.number}
                  </TableCell>
                  <TableCell sx={{ maxWidth: 260, overflow: 'hidden', textOverflow: 'ellipsis', whiteSpace: 'nowrap' }}>
                    {row.shortDescription}
                  </TableCell>
                  <TableCell>{row.category || '—'}</TableCell>
                  <TableCell>{row.subcategoryLabel || row.subcategory || '—'}</TableCell>
                  <TableCell>
                    <PriorityChip priority={row.priority} />
                  </TableCell>
                  <TableCell>
                    <Stack direction="row" spacing={0.75} sx={{ alignItems: 'center', flexWrap: 'wrap' }}>
                      <IncidentStateChip state={row.state} label={row.stateLabel} />
                      <MajorIncidentProposalBadge
                        majorIncidentState={row.majorIncidentState}
                        majorIncidentNumber={row.majorIncidentNumber}
                      />
                    </Stack>
                  </TableCell>
                  <TableCell>{row.assignedGroupName || teamName(row.assignedGroupSysId)}</TableCell>
                  <TableCell>{row.assignedToName || userName(row.assignedToSysId)}</TableCell>
                  <TableCell>
                    <SyncStatusChip status={row.syncStatus} />
                  </TableCell>
                  <TableCell sx={{ whiteSpace: 'nowrap' }}>{formatDateTime(row.lastSyncedAt)}</TableCell>
                  <TableCell sx={{ whiteSpace: 'nowrap' }}>{formatDateTime(row.updatedAt)}</TableCell>
                </TableRow>
              ))}
              {!listQuery.isLoading && rows.length === 0 && (
                <TableRow>
                  <TableCell colSpan={11} align="center" sx={{ py: 5, color: 'text.secondary' }}>
                    No incidents match the current filter.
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
