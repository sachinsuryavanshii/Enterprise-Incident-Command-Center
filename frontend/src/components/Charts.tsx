import { useState, type ReactNode } from 'react';
import { Box, Paper, Stack, Typography } from '@mui/material';

export function KpiCard({
  label,
  value,
  subtitle,
  icon,
  accentColor = '#1e40af',
}: {
  label: string;
  value: number | string;
  subtitle?: string;
  icon: ReactNode;
  accentColor?: string;
}) {
  return (
    <Paper sx={{ p: 2.5, height: '100%', position: 'relative', overflow: 'hidden' }}>
      <Box
        sx={{
          position: 'absolute',
          top: 0,
          left: 0,
          width: 4,
          height: '100%',
          bgcolor: accentColor,
        }}
      />
      <Stack direction="row" spacing={2} sx={{ justifyContent: 'space-between', alignItems: 'flex-start' }}>
        <Box>
          <Typography
            variant="caption"
            color="text.secondary"
            sx={{ fontWeight: 600, textTransform: 'uppercase', letterSpacing: '0.04em' }}
          >
            {label}
          </Typography>
          <Typography variant="h4" sx={{ mt: 0.75, fontVariantNumeric: 'tabular-nums' }}>
            {value}
          </Typography>
          {subtitle && (
            <Typography variant="caption" color="text.secondary" sx={{ display: 'block', mt: 0.5 }}>
              {subtitle}
            </Typography>
          )}
        </Box>
        <Box
          sx={{
            p: 1.25,
            borderRadius: 2,
            bgcolor: `${accentColor}14`,
            color: accentColor,
            display: 'flex',
            alignItems: 'center',
            justifyContent: 'center',
          }}
        >
          {icon}
        </Box>
      </Stack>
    </Paper>
  );
}

export interface TrendPoint {
  date: string;
  created: number;
  resolved: number;
}

export function TrendAreaChart({ data }: { data: TrendPoint[] }) {
  const [hoverIdx, setHoverIdx] = useState<number | null>(null);

  if (!data.length) {
    return (
      <Box sx={{ py: 6, textAlign: 'center' }}>
        <Typography color="text.secondary">No trend data available.</Typography>
      </Box>
    );
  }

  const width = 680;
  const height = 240;
  const padL = 36;
  const padR = 16;
  const padT = 18;
  const padB = 34;
  const innerW = width - padL - padR;
  const innerH = height - padT - padB;

  const maxVal = Math.max(4, ...data.flatMap((d) => [d.created, d.resolved]));
  const yMax = Math.ceil(maxVal * 1.15);

  const xFor = (i: number) =>
    data.length === 1 ? padL + innerW / 2 : padL + (i / (data.length - 1)) * innerW;
  const yFor = (v: number) => padT + innerH - (v / yMax) * innerH;

  const createdPoints = data.map((d, i) => `${xFor(i)},${yFor(d.created)}`).join(' ');
  const resolvedPoints = data.map((d, i) => `${xFor(i)},${yFor(d.resolved)}`).join(' ');
  const createdArea = `${padL},${padT + innerH} ${createdPoints} ${xFor(data.length - 1)},${padT + innerH}`;
  const resolvedArea = `${padL},${padT + innerH} ${resolvedPoints} ${xFor(data.length - 1)},${padT + innerH}`;

  const yTicks = [0, Math.round(yMax / 2), yMax];
  const labelStep = data.length > 14 ? 4 : data.length > 8 ? 2 : 1;

  return (
    <Box sx={{ position: 'relative', width: '100%' }}>
      <Stack direction="row" spacing={3} sx={{ mb: 1.5, alignItems: 'center' }}>
        <Stack direction="row" spacing={1} sx={{ alignItems: 'center' }}>
          <Box sx={{ width: 12, height: 12, borderRadius: 1, bgcolor: '#2563eb' }} />
          <Typography variant="caption" sx={{ fontWeight: 600 }}>Created</Typography>
        </Stack>
        <Stack direction="row" spacing={1} sx={{ alignItems: 'center' }}>
          <Box sx={{ width: 12, height: 12, borderRadius: 1, bgcolor: '#059669' }} />
          <Typography variant="caption" sx={{ fontWeight: 600 }}>Resolved</Typography>
        </Stack>
        {hoverIdx !== null && data[hoverIdx] && (
          <Typography variant="caption" color="text.secondary" sx={{ ml: 'auto !important', fontWeight: 600 }}>
            {data[hoverIdx].date}: Created {data[hoverIdx].created} · Resolved {data[hoverIdx].resolved}
          </Typography>
        )}
      </Stack>

      <Box component="svg" viewBox={`0 0 ${width} ${height}`} sx={{ width: '100%', height: 'auto', display: 'block' }}>
        <defs>
          <linearGradient id="iccCreatedGrad" x1="0" y1="0" x2="0" y2="1">
            <stop offset="0%" stopColor="#2563eb" stopOpacity="0.22" />
            <stop offset="100%" stopColor="#2563eb" stopOpacity="0.01" />
          </linearGradient>
          <linearGradient id="iccResolvedGrad" x1="0" y1="0" x2="0" y2="1">
            <stop offset="0%" stopColor="#059669" stopOpacity="0.20" />
            <stop offset="100%" stopColor="#059669" stopOpacity="0.01" />
          </linearGradient>
        </defs>

        {yTicks.map((tick) => {
          const y = yFor(tick);
          return (
            <g key={tick}>
              <line x1={padL} y1={y} x2={width - padR} y2={y} stroke="#e2e8f0" strokeDasharray="3 3" />
              <text x={padL - 8} y={y + 4} textAnchor="end" fontSize="11" fill="#64748b">
                {tick}
              </text>
            </g>
          );
        })}

        <polygon points={createdArea} fill="url(#iccCreatedGrad)" />
        <polygon points={resolvedArea} fill="url(#iccResolvedGrad)" />

        <polyline fill="none" stroke="#2563eb" strokeWidth="2.5" strokeLinejoin="round" points={createdPoints} />
        <polyline fill="none" stroke="#059669" strokeWidth="2.5" strokeLinejoin="round" points={resolvedPoints} />

        {data.map((d, i) => {
          const x = xFor(i);
          const showLabel = i % labelStep === 0 || i === data.length - 1;
          const shortDate = d.date.length >= 10 ? d.date.slice(5) : d.date;
          const isHover = hoverIdx === i;
          return (
            <g
              key={d.date}
              onMouseEnter={() => setHoverIdx(i)}
              onMouseLeave={() => setHoverIdx(null)}
              style={{ cursor: 'pointer' }}
            >
              {isHover && (
                <line x1={x} y1={padT} x2={x} y2={padT + innerH} stroke="#94a3b8" strokeDasharray="2 2" />
              )}
              <circle cx={x} cy={yFor(d.created)} r={isHover ? 5 : 3.2} fill="#2563eb" stroke="#fff" strokeWidth="1.5" />
              <circle cx={x} cy={yFor(d.resolved)} r={isHover ? 5 : 3.2} fill="#059669" stroke="#fff" strokeWidth="1.5" />
              <rect x={x - 14} y={padT} width={28} height={innerH + 10} fill="transparent" />
              {showLabel && (
                <text x={x} y={height - 10} textAnchor="middle" fontSize="10.5" fill="#64748b">
                  {shortDate}
                </text>
              )}
            </g>
          );
        })}
      </Box>
    </Box>
  );
}

export interface BarItem {
  label: string;
  value: number;
  color: string;
}

export function HorizontalBarChart({ items }: { items: BarItem[] }) {
  const max = Math.max(1, ...items.map((i) => i.value));
  const total = items.reduce((acc, i) => acc + i.value, 0);

  return (
    <Stack spacing={1.75}>
      {items.map((item) => {
        const pct = Math.round((item.value / max) * 100);
        const share = total > 0 ? Math.round((item.value / total) * 100) : 0;
        return (
          <Box key={item.label}>
            <Stack direction="row" sx={{ justifyContent: 'space-between', mb: 0.5 }}>
              <Typography variant="body2" sx={{ fontWeight: 600 }}>
                {item.label}
              </Typography>
              <Typography variant="body2" color="text.secondary" sx={{ fontVariantNumeric: 'tabular-nums' }}>
                {item.value} ({share}%)
              </Typography>
            </Stack>
            <Box sx={{ height: 9, borderRadius: 5, bgcolor: '#f1f5f9', overflow: 'hidden' }}>
              <Box
                sx={{
                  height: '100%',
                  width: `${pct}%`,
                  bgcolor: item.color,
                  borderRadius: 5,
                  transition: 'width 300ms ease',
                }}
              />
            </Box>
          </Box>
        );
      })}
    </Stack>
  );
}

export function PriorityDonutChart({ items }: { items: BarItem[] }) {
  const total = items.reduce((acc, i) => acc + i.value, 0);
  const size = 160;
  const strokeWidth = 22;
  const radius = (size - strokeWidth) / 2;
  const circumference = 2 * Math.PI * radius;

  let offset = 0;

  return (
    <Stack direction={{ xs: 'column', sm: 'row' }} spacing={3} sx={{ alignItems: 'center' }}>
      <Box sx={{ position: 'relative', width: size, height: size, flexShrink: 0 }}>
        <svg width={size} height={size} viewBox={`0 0 ${size} ${size}`}>
          <circle
            cx={size / 2}
            cy={size / 2}
            r={radius}
            fill="none"
            stroke="#f1f5f9"
            strokeWidth={strokeWidth}
          />
          {total > 0 &&
            items.map((item) => {
              if (item.value <= 0) return null;
              const segLen = (item.value / total) * circumference;
              const dashArray = `${segLen} ${circumference - segLen}`;
              const dashOffset = -offset;
              offset += segLen;
              return (
                <circle
                  key={item.label}
                  cx={size / 2}
                  cy={size / 2}
                  r={radius}
                  fill="none"
                  stroke={item.color}
                  strokeWidth={strokeWidth}
                  strokeDasharray={dashArray}
                  strokeDashoffset={dashOffset}
                  transform={`rotate(-90 ${size / 2} ${size / 2})`}
                />
              );
            })}
        </svg>
        <Box
          sx={{
            position: 'absolute',
            inset: 0,
            display: 'flex',
            flexDirection: 'column',
            alignItems: 'center',
            justifyContent: 'center',
          }}
        >
          <Typography variant="h5" sx={{ fontWeight: 700, lineHeight: 1.1 }}>
            {total}
          </Typography>
          <Typography variant="caption" color="text.secondary">
            Total
          </Typography>
        </Box>
      </Box>

      <Stack spacing={1} sx={{ flex: 1, width: '100%' }}>
        {items.map((item) => (
          <Stack key={item.label} direction="row" sx={{ alignItems: 'center', justifyContent: 'space-between' }}>
            <Stack direction="row" spacing={1} sx={{ alignItems: 'center' }}>
              <Box sx={{ width: 10, height: 10, borderRadius: '50%', bgcolor: item.color }} />
              <Typography variant="body2" sx={{ fontWeight: 500 }}>
                {item.label}
              </Typography>
            </Stack>
            <Typography variant="body2" sx={{ fontWeight: 700, fontVariantNumeric: 'tabular-nums' }}>
              {item.value}
            </Typography>
          </Stack>
        ))}
      </Stack>
    </Stack>
  );
}
