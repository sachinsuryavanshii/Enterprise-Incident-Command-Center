import { Chip, type ChipProps } from '@mui/material';
import { Cloud, CloudOff, AlertTriangle } from 'lucide-react';

type ChipColors = NonNullable<ChipProps['color']>;

export function IncidentStateChip({ state, label }: { state?: string | null; label?: string | null }) {
  const map: Record<string, { label: string; color: ChipColors }> = {
    NEW: { label: 'New', color: 'info' },
    IN_PROGRESS: { label: 'In Progress', color: 'warning' },
    ON_HOLD: { label: 'On Hold', color: 'secondary' },
    RESOLVED: { label: 'Resolved', color: 'success' },
    CLOSED: { label: 'Closed', color: 'default' },
    CANCELLED: { label: 'Cancelled', color: 'error' },
  };
  const key = state?.toUpperCase() ?? '';
  const cfg = (key && map[key]) || { label: label ?? state ?? 'Unknown', color: 'default' as ChipColors };
  return <Chip size="small" label={label || cfg.label} color={cfg.color} variant="outlined" />;
}

export function PriorityChip({ priority }: { priority?: number | null }) {
  const map: Record<number, { label: string; bg: string; fg: string; border: string }> = {
    1: { label: 'P1 Critical', bg: '#fef2f2', fg: '#b91c1c', border: '#fecaca' },
    2: { label: 'P2 High', bg: '#fff7ed', fg: '#c2410c', border: '#fed7aa' },
    3: { label: 'P3 Moderate', bg: '#fefce8', fg: '#a16207', border: '#fde047' },
    4: { label: 'P4 Low', bg: '#f0f9ff', fg: '#0369a1', border: '#bae6fd' },
    5: { label: 'P5 Planning', bg: '#f8fafc', fg: '#475569', border: '#cbd5e1' },
  };
  const cfg = (priority != null && map[priority]) || {
    label: priority != null ? `P${priority}` : '—',
    bg: '#f8fafc',
    fg: '#475569',
    border: '#cbd5e1',
  };
  return (
    <Chip
      size="small"
      label={cfg.label}
      sx={{ bgcolor: cfg.bg, color: cfg.fg, border: `1px solid ${cfg.border}` }}
    />
  );
}

export function SyncStatusChip({ status }: { status?: string | null; number?: string | null }) {
  if (status === 'SYNCED') {
    return (
      <Chip
        size="small"
        icon={<Cloud size={14} />}
        label="Synced"
        sx={{ bgcolor: '#ecfdf5', color: '#047857', border: '1px solid #a7f3d0' }}
      />
    );
  }
  if (status === 'SYNC_FAILED') {
    return (
      <Chip
        size="small"
        icon={<AlertTriangle size={14} />}
        label="Sync Failed"
        sx={{ bgcolor: '#fef2f2', color: '#b91c1c', border: '1px solid #fecaca' }}
      />
    );
  }
  return (
    <Chip
      size="small"
      icon={<CloudOff size={14} />}
      label="Local Only"
      sx={{ bgcolor: '#f8fafc', color: '#64748b', border: '1px solid #e2e8f0' }}
    />
  );
}

export function MajorIncidentStatusChip({
  status,
  majorIncidentNumber,
}: {
  status?: string | null;
  majorIncidentNumber?: string | null;
}) {
  const map: Record<string, { label: string; color: ChipColors }> = {
    PROPOSED: { label: 'Major Incident Proposed', color: 'warning' },
    DECLARED: { label: 'Declared', color: 'error' },
    MITIGATING: { label: 'Mitigating', color: 'warning' },
    RESOLVED: { label: 'Resolved', color: 'success' },
    CLOSED: { label: 'Closed', color: 'default' },
  };
  const key = status?.toUpperCase() ?? '';
  const cfg = (key && map[key]) || { label: status ?? 'Unknown', color: 'default' as ChipColors };
  const text = majorIncidentNumber && key !== 'PROPOSED' ? `${majorIncidentNumber} · ${cfg.label}` : cfg.label;
  return <Chip size="small" label={text} color={cfg.color} />;
}

export function MajorIncidentProposalBadge({
  majorIncidentState,
  majorIncidentNumber,
  onClick,
}: {
  majorIncidentState?: string | null;
  majorIncidentNumber?: string | null;
  onClick?: () => void;
}) {
  if (!majorIncidentState) return null;
  const upper = majorIncidentState.toUpperCase();
  const isProposed = upper === 'PROPOSED';
  const label = isProposed
    ? 'Major Incident Proposed'
    : majorIncidentNumber
      ? `${majorIncidentNumber} · ${upper}`
      : `Major Incident: ${upper}`;
  return (
    <Chip
      size="small"
      color={isProposed ? 'warning' : 'error'}
      label={label}
      onClick={onClick}
      sx={onClick ? { cursor: 'pointer', fontWeight: 600 } : { fontWeight: 600 }}
    />
  );
}

export function ProblemStatusChip({ status }: { status?: string | null }) {
  const key = status?.trim().toUpperCase() ?? '';
  const map: Record<string, { label: string; color: ChipColors }> = {
    NEW: { label: 'New', color: 'info' },
    DRAFT: { label: 'Draft', color: 'info' },
    ASSESS: { label: 'Assess', color: 'info' },
    'ROOT CAUSE ANALYSIS': { label: 'Root Cause Analysis', color: 'warning' },
    SUBMITTED: { label: 'Submitted', color: 'warning' },
    'FIX IN PROGRESS': { label: 'Fix in Progress', color: 'primary' },
    RESOLVED: { label: 'Resolved', color: 'success' },
    CLOSED: { label: 'Closed', color: 'default' },
  };
  const cfg = (key && map[key]) || { label: status ?? 'Unknown', color: 'default' as ChipColors };
  return <Chip size="small" label={cfg.label} color={cfg.color} variant="outlined" />;
}

export function ActionStatusChip({ status }: { status?: string | null }) {
  const upper = status?.trim().toUpperCase() ?? '';
  const isDone = upper === 'DONE' || upper === 'CLOSED' || upper === 'COMPLETE';
  const isWip = upper.includes('PROGRESS');
  return (
    <Chip
      size="small"
      label={status || (isDone ? 'Closed' : 'New')}
      color={isDone ? 'success' : isWip ? 'info' : 'warning'}
      variant={isDone ? 'filled' : 'outlined'}
    />
  );
}

export function RoleChip({ group, roles }: { group?: string | null; roles?: string[] | null }) {
  const label = group || (roles && roles.length ? roles.join(', ') : 'User');
  const isAdmin = group === 'Administration_ICC';
  const isEmployee = group === 'Employee_ICC';
  const color: ChipColors = isAdmin ? 'secondary' : isEmployee ? 'default' : 'primary';
  return <Chip size="small" label={label} color={color} />;
}
