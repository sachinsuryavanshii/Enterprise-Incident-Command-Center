import { useState, type ReactNode } from 'react';
import { useLocation, useNavigate } from 'react-router-dom';
import {
  AppBar,
  Avatar,
  Box,
  Button,
  Divider,
  Drawer,
  IconButton,
  List,
  ListItemButton,
  ListItemIcon,
  ListItemText,
  Stack,
  Toolbar,
  Tooltip,
  Typography,
} from '@mui/material';
import {
  Activity,
  AlertOctagon,
  CloudCog,
  FileSearch,
  LayoutDashboard,
  LayoutGrid,
  LogOut,
  Menu,
  Plus,
  ScrollText,
  ShieldCheck,
  Ticket,
  Users,
} from 'lucide-react';
import { useAuth } from '../auth/AuthContext';
import { RoleChip } from '../components/StatusChips';
import { CreateIncidentDialog } from '../pages/incidents/CreateIncidentDialog';

const DRAWER_WIDTH = 264;

interface NavItem {
  label: string;
  path: string;
  icon: ReactNode;
  visible: boolean;
  section: string;
}

export function AppShell({ children }: { children: ReactNode }) {
  const {
    user,
    logout,
    isAdmin,
    isItil,
    isMajorIncidentManager,
    isProblemManager,
    canUseCatalog,
    canCreateIncident,
    hasRole,
    roles,
  } = useAuth();
  const location = useLocation();
  const navigate = useNavigate();
  const [mobileOpen, setMobileOpen] = useState(false);
  const [createOpen, setCreateOpen] = useState(false);

  const navItems: NavItem[] = [
    {
      label: 'Dashboard',
      path: '/dashboard',
      icon: <LayoutDashboard size={18} />,
      visible: true,
      section: 'Workspace',
    },
    {
      label: 'Service Catalog',
      path: '/catalog',
      icon: <LayoutGrid size={18} />,
      visible: canUseCatalog,
      section: 'Workspace',
    },
    {
      label: 'Incidents',
      path: '/incidents',
      icon: <Ticket size={18} />,
      visible: isItil || hasRole('sn_incident_read'),
      section: 'Workspace',
    },
    {
      label: 'Major Incidents',
      path: '/major-incidents',
      icon: <AlertOctagon size={18} />,
      visible: isMajorIncidentManager,
      section: 'Operations',
    },
    {
      label: 'RCA & Problems',
      path: '/problems',
      icon: <FileSearch size={18} />,
      visible: isProblemManager || isItil,
      section: 'Operations',
    },
    {
      label: 'ServiceNow Sync',
      path: '/servicenow',
      icon: <CloudCog size={18} />,
      visible: isItil,
      section: 'Integrations',
    },
    {
      label: 'Users & Groups',
      path: '/admin/users-groups',
      icon: <Users size={18} />,
      visible: isAdmin,
      section: 'Administration',
    },
    {
      label: 'Audit Trails',
      path: '/admin/audit',
      icon: <ScrollText size={18} />,
      visible: isAdmin,
      section: 'Administration',
    },
  ];

  const visibleItems = navItems.filter((item) => item.visible);

  const grouped = visibleItems.reduce<Record<string, NavItem[]>>((acc, item) => {
    acc[item.section] = acc[item.section] ?? [];
    acc[item.section].push(item);
    return acc;
  }, {});

  const handleNav = (path: string) => {
    navigate(path);
    setMobileOpen(false);
  };

  const initials = (user?.fullName ?? user?.email ?? 'U')
    .split(/\s+/)
    .map((p) => p[0])
    .join('')
    .slice(0, 2)
    .toUpperCase();

  const groupDisplay = user?.group ?? (user?.groups?.join(', ') || '—');
  const rolesDisplay = roles.length > 0 ? roles.join(', ') : '—';

  const drawerContent = (
    <Box
      sx={{
        height: '100%',
        display: 'flex',
        flexDirection: 'column',
        bgcolor: '#0f172a',
        color: '#e2e8f0',
      }}
    >
      <Box sx={{ px: 2.5, py: 2.25 }}>
        <Stack direction="row" spacing={1.5} sx={{ alignItems: 'center' }}>
          <Box
            sx={{
              width: 38,
              height: 38,
              borderRadius: 2,
              bgcolor: '#2563eb',
              display: 'flex',
              alignItems: 'center',
              justifyContent: 'center',
              color: '#fff',
              boxShadow: '0 4px 12px rgba(37, 99, 235, 0.35)',
            }}
          >
            <Activity size={20} />
          </Box>
          <Box>
            <Typography variant="subtitle1" sx={{ color: '#fff', lineHeight: 1.2, fontWeight: 700 }}>
              ICC Command
            </Typography>
            <Typography variant="caption" sx={{ color: '#94a3b8' }}>
              Incident & ServiceNow Hub
            </Typography>
          </Box>
        </Stack>
      </Box>

      <Divider sx={{ borderColor: 'rgba(148, 163, 184, 0.16)' }} />

      <Box sx={{ flex: 1, overflowY: 'auto', px: 1.5, py: 2 }}>
        {Object.entries(grouped).map(([section, items]) => (
          <Box key={section} sx={{ mb: 2.25 }}>
            <Typography
              variant="caption"
              sx={{
                px: 1.5,
                mb: 0.75,
                display: 'block',
                color: '#64748b',
                fontWeight: 700,
                textTransform: 'uppercase',
                letterSpacing: '0.07em',
                fontSize: '0.68rem',
              }}
            >
              {section}
            </Typography>
            <List disablePadding>
              {items.map((item) => {
                const active =
                  location.pathname === item.path ||
                  (item.path !== '/dashboard' && location.pathname.startsWith(item.path + '/'));
                return (
                  <ListItemButton
                    key={item.path}
                    onClick={() => handleNav(item.path)}
                    selected={active}
                    sx={{
                      borderRadius: 2,
                      mb: 0.5,
                      color: active ? '#ffffff' : '#cbd5e1',
                      bgcolor: active ? 'rgba(37, 99, 235, 0.22) !important' : 'transparent',
                      '&:hover': {
                        bgcolor: 'rgba(148, 163, 184, 0.12)',
                      },
                    }}
                  >
                    <ListItemIcon sx={{ minWidth: 34, color: active ? '#60a5fa' : '#94a3b8' }}>
                      {item.icon}
                    </ListItemIcon>
                    <ListItemText
                      primary={item.label}
                      slotProps={{
                        primary: { sx: { fontSize: '0.88rem', fontWeight: active ? 600 : 500 } },
                      }}
                    />
                  </ListItemButton>
                );
              })}
            </List>
          </Box>
        ))}
      </Box>

      <Divider sx={{ borderColor: 'rgba(148, 163, 184, 0.16)' }} />

      <Box sx={{ p: 2 }} data-testid="sidebar-user-footer">
        <Stack direction="row" spacing={1.5} sx={{ alignItems: 'flex-start' }}>
          <Avatar sx={{ width: 36, height: 36, bgcolor: '#1e3a8a', fontSize: '0.85rem', fontWeight: 700 }}>
            {initials}
          </Avatar>
          <Box sx={{ minWidth: 0, flex: 1 }}>
            <Typography variant="body2" noWrap sx={{ color: '#fff', fontWeight: 600 }}>
              {user?.fullName ?? user?.email}
            </Typography>
            <Typography variant="caption" noWrap sx={{ color: '#93c5fd', display: 'block', fontWeight: 600 }}>
              Group: {groupDisplay}
            </Typography>
            <Typography
              variant="caption"
              sx={{ color: '#94a3b8', display: 'block', lineHeight: 1.25, wordBreak: 'break-word' }}
            >
              Role: {rolesDisplay}
            </Typography>
          </Box>
        </Stack>
      </Box>
    </Box>
  );

  return (
    <Box sx={{ display: 'flex', minHeight: '100vh', bgcolor: 'background.default' }}>
      <Box component="nav" sx={{ width: { md: DRAWER_WIDTH }, flexShrink: { md: 0 } }}>
        <Drawer
          variant="temporary"
          open={mobileOpen}
          onClose={() => setMobileOpen(false)}
          ModalProps={{ keepMounted: true }}
          sx={{
            display: { xs: 'block', md: 'none' },
            '& .MuiDrawer-paper': { width: DRAWER_WIDTH, border: 'none' },
          }}
        >
          {drawerContent}
        </Drawer>
        <Drawer
          variant="permanent"
          open
          sx={{
            display: { xs: 'none', md: 'block' },
            '& .MuiDrawer-paper': { width: DRAWER_WIDTH, border: 'none' },
          }}
        >
          {drawerContent}
        </Drawer>
      </Box>

      <Box sx={{ flex: 1, minWidth: 0, display: 'flex', flexDirection: 'column' }}>
        <AppBar
          position="sticky"
          color="inherit"
          sx={{
            bgcolor: '#ffffff',
            borderBottom: '1px solid #e2e8f0',
            borderTop: 'none',
            borderLeft: 'none',
            borderRight: 'none',
          }}
        >
          <Toolbar sx={{ justifyContent: 'space-between', gap: 2 }}>
            <Stack direction="row" spacing={1.5} sx={{ alignItems: 'center' }}>
              <IconButton
                edge="start"
                onClick={() => setMobileOpen(true)}
                sx={{ display: { md: 'none' } }}
                aria-label="open navigation"
              >
                <Menu size={20} />
              </IconButton>
              <Stack direction="row" spacing={1} sx={{ alignItems: 'center' }}>
                <ShieldCheck size={18} color="#1e40af" />
                <Typography variant="subtitle2" color="text.secondary" sx={{ display: { xs: 'none', sm: 'block' } }}>
                  Enterprise Incident Command Center
                </Typography>
              </Stack>
            </Stack>

            <Stack direction="row" spacing={1.5} sx={{ alignItems: 'center' }}>
              {canCreateIncident && (
                <Button
                  variant="contained"
                  size="small"
                  startIcon={<Plus size={16} />}
                  onClick={() => setCreateOpen(true)}
                >
                  Report Incident
                </Button>
              )}
              <Box sx={{ display: { xs: 'none', sm: 'flex' }, alignItems: 'center', gap: 1 }}>
                <RoleChip group={user?.group} roles={user?.roles} />
              </Box>
              <Tooltip title="Sign out">
                <Button
                  size="small"
                  variant="outlined"
                  color="inherit"
                  startIcon={<LogOut size={15} />}
                  onClick={() => {
                    logout();
                    navigate('/login');
                  }}
                  sx={{ borderColor: '#cbd5e1', color: '#334155' }}
                >
                  Sign out
                </Button>
              </Tooltip>
            </Stack>
          </Toolbar>
        </AppBar>

        <Box component="main" sx={{ flex: 1, p: { xs: 2, sm: 3 }, maxWidth: 1440, width: '100%', mx: 'auto' }}>
          {children}
        </Box>
      </Box>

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
