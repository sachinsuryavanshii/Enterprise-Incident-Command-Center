import { useQuery } from '@tanstack/react-query';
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
import { CheckCircle2, RefreshCw, Shield, Users } from 'lucide-react';
import { assignmentApi, unwrap } from '../../api/client';
import { PageHeader } from '../../components/PageHeader';
import { ApiErrorAlert } from '../../components/ApiErrorAlert';
import { formatDateTime } from '../../utils/format';

export function UsersGroupsPage() {
  const usersQuery = useQuery({
    queryKey: ['admin', 'users'],
    refetchInterval: 30000,
    queryFn: () => unwrap(assignmentApi.GET('/api/admin/users')),
  });

  const groupsQuery = useQuery({
    queryKey: ['admin', 'groups'],
    refetchInterval: 30000,
    queryFn: () => unwrap(assignmentApi.GET('/api/admin/groups')),
  });

  const rolesQuery = useQuery({
    queryKey: ['admin', 'roles'],
    refetchInterval: 30000,
    queryFn: () => unwrap(assignmentApi.GET('/api/admin/roles')),
  });

  const complianceQuery = useQuery({
    queryKey: ['admin', 'compliance'],
    refetchInterval: 30000,
    queryFn: () => unwrap(assignmentApi.GET('/api/admin/compliance')),
  });

  const loading = usersQuery.isLoading || groupsQuery.isLoading || rolesQuery.isLoading || complianceQuery.isLoading;
  const users = usersQuery.data ?? [];
  const groups = groupsQuery.data ?? [];
  const roles = rolesQuery.data ?? [];
  const compliance = complianceQuery.data;

  const handleRefresh = async () => {
    await Promise.all([
      unwrap(assignmentApi.GET('/api/admin/compliance', { params: { query: { refresh: true } } })),
      usersQuery.refetch(),
      groupsQuery.refetch(),
      rolesQuery.refetch(),
      complianceQuery.refetch(),
    ]);
  };

  return (
    <Box>
      <PageHeader
        title="Users, Groups & Roles Directory"
        subtitle="Authoritative RBAC directory queried live from ServiceNow (sys_user, sys_user_group, sys_group_has_role)."
        actions={
          <Button
            variant="outlined"
            startIcon={<RefreshCw size={16} />}
            onClick={() => void handleRefresh()}
          >
            Refresh from ServiceNow
          </Button>
        }
      />

      {loading && <LinearProgress sx={{ mb: 2 }} />}
      <ApiErrorAlert error={usersQuery.error ?? groupsQuery.error ?? rolesQuery.error ?? complianceQuery.error} />

      {compliance && (
        <Alert
          severity={compliance.compliant ? 'success' : 'error'}
          icon={compliance.compliant ? <CheckCircle2 size={20} /> : undefined}
          sx={{ mb: 3 }}
        >
          {compliance.compliant
            ? `Guideline 7 Compliance Passed (${compliance.checkedUsers} users, ${compliance.checkedGroups} groups verified in ${compliance.source} · Last checked ${formatDateTime(compliance.checkedAt)})`
            : `Guideline 7 Violations — Users without group: ${(compliance.usersWithoutGroup ?? []).join(', ') || 'None'} · Groups without role: ${(compliance.groupsWithoutRole ?? []).join(', ') || 'None'}`}
        </Alert>
      )}

      <Stack spacing={3}>
        <Paper sx={{ overflow: 'hidden' }}>
          <Stack direction="row" spacing={1} sx={{ alignItems: 'center', px: 3, py: 2 }}>
            <Users size={18} color="#1e40af" />
            <Typography variant="h6">ICC Users ({users.length})</Typography>
          </Stack>
          <Box sx={{ overflowX: 'auto' }}>
            <Table size="small">
              <TableHead>
                <TableRow>
                  <TableCell>Name</TableCell>
                  <TableCell>Email</TableCell>
                  <TableCell>Group</TableCell>
                  <TableCell>Roles</TableCell>
                  <TableCell>ServiceNow User sys_id</TableCell>
                  <TableCell>Compliance</TableCell>
                </TableRow>
              </TableHead>
              <TableBody>
                {users.map((u) => (
                  <TableRow key={u.id} hover>
                    <TableCell sx={{ fontWeight: 600 }}>{u.fullName}</TableCell>
                    <TableCell>{u.email}</TableCell>
                    <TableCell>
                      <Chip size="small" label={(u.groups ?? []).join(', ') || u.group || 'No Group'} color="primary" variant="outlined" />
                    </TableCell>
                    <TableCell>
                      <Stack direction="row" spacing={0.5} useFlexGap sx={{ flexWrap: 'wrap' }}>
                        {(u.roles ?? []).map((r) => (
                          <Chip key={r} size="small" label={r} />
                        ))}
                      </Stack>
                    </TableCell>
                    <TableCell sx={{ fontFamily: 'monospace', fontSize: '0.75rem' }}>
                      {u.snUserSysId ?? '—'}
                    </TableCell>
                    <TableCell>
                      <Chip
                        size="small"
                        label={u.groupCompliant ? 'Compliant' : 'Violation'}
                        color={u.groupCompliant ? 'success' : 'error'}
                        variant="outlined"
                      />
                    </TableCell>
                  </TableRow>
                ))}
              </TableBody>
            </Table>
          </Box>
        </Paper>

        <Grid container spacing={2.5}>
          <Grid size={{ xs: 12, lg: 7 }}>
            <Paper sx={{ overflow: 'hidden', height: '100%' }}>
              <Stack direction="row" spacing={1} sx={{ alignItems: 'center', px: 3, py: 2 }}>
                <Users size={18} color="#059669" />
                <Typography variant="h6">Groups ({groups.length})</Typography>
              </Stack>
              <Box sx={{ overflowX: 'auto' }}>
                <Table size="small">
                  <TableHead>
                    <TableRow>
                      <TableCell>Group Name</TableCell>
                      <TableCell>Assigned Roles</TableCell>
                      <TableCell>Type</TableCell>
                      <TableCell>ServiceNow Group sys_id</TableCell>
                    </TableRow>
                  </TableHead>
                  <TableBody>
                    {groups.map((g) => (
                      <TableRow key={g.id} hover>
                        <TableCell sx={{ fontWeight: 600 }}>{g.name}</TableCell>
                        <TableCell>
                          <Stack direction="row" spacing={0.5} useFlexGap sx={{ flexWrap: 'wrap' }}>
                            {(g.roles ?? []).map((r) => (
                              <Chip key={r} size="small" label={r} />
                            ))}
                            {!(g.roles?.length) && <Chip size="small" label="No Roles" color="error" variant="outlined" />}
                          </Stack>
                        </TableCell>
                        <TableCell>
                          <Chip
                            size="small"
                            label={g.supportGroup ? 'Support Group' : 'Self-Service'}
                            variant="outlined"
                          />
                        </TableCell>
                        <TableCell sx={{ fontFamily: 'monospace', fontSize: '0.75rem' }}>
                          {g.snGroupSysId ?? '—'}
                        </TableCell>
                      </TableRow>
                    ))}
                  </TableBody>
                </Table>
              </Box>
            </Paper>
          </Grid>

          <Grid size={{ xs: 12, lg: 5 }}>
            <Paper sx={{ overflow: 'hidden', height: '100%' }}>
              <Stack direction="row" spacing={1} sx={{ alignItems: 'center', px: 3, py: 2 }}>
                <Shield size={18} color="#d97706" />
                <Typography variant="h6">Roles ({roles.length})</Typography>
              </Stack>
              <Box sx={{ overflowX: 'auto' }}>
                <Table size="small">
                  <TableHead>
                    <TableRow>
                      <TableCell>Role</TableCell>
                      <TableCell>Description</TableCell>
                    </TableRow>
                  </TableHead>
                  <TableBody>
                    {roles.map((r) => (
                      <TableRow key={r.id} hover>
                        <TableCell sx={{ fontWeight: 600 }}>{r.name}</TableCell>
                        <TableCell>{r.description}</TableCell>
                      </TableRow>
                    ))}
                  </TableBody>
                </Table>
              </Box>
            </Paper>
          </Grid>
        </Grid>
      </Stack>
    </Box>
  );
}
