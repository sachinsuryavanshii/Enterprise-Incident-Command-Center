import { useState, type FormEvent } from 'react';
import { useNavigate } from 'react-router-dom';
import {
  Alert,
  Box,
  Button,
  Chip,
  IconButton,
  InputAdornment,
  Paper,
  Stack,
  TextField,
  Typography,
} from '@mui/material';
import { Activity, Cloud, Eye, EyeOff, Lock, Mail, Shield } from 'lucide-react';
import { useAuth } from '../auth/AuthContext';
import { ApiError } from '../api/errors';

export function LoginPage() {
  const { login } = useAuth();
  const navigate = useNavigate();

  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [showPassword, setShowPassword] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  const handleSubmit = async (e: FormEvent) => {
    e.preventDefault();
    setError(null);
    setBusy(true);
    try {
      await login(email, password);
      navigate('/dashboard', { replace: true });
    } catch (err) {
      if (err instanceof ApiError) {
        setError(err.message);
      } else {
        setError('Unable to sign in. Verify that API Gateway and Assignment Service are running.');
      }
    } finally {
      setBusy(false);
    }
  };

  return (
    <Box
      sx={{
        minHeight: '100vh',
        display: 'grid',
        gridTemplateColumns: { xs: '1fr', md: '1.05fr 1fr' },
        bgcolor: '#f1f5f9',
      }}
    >
      {/* Left Hero Panel */}
      <Box
        sx={{
          display: { xs: 'none', md: 'flex' },
          flexDirection: 'column',
          justifyContent: 'space-between',
          p: 6,
          background: 'linear-gradient(145deg, #0f172a 0%, #1e3a8a 60%, #1d4ed8 100%)',
          color: '#ffffff',
        }}
      >
        <Stack direction="row" spacing={1.5} sx={{ alignItems: 'center' }}>
          <Box
            sx={{
              width: 42,
              height: 42,
              borderRadius: 2,
              bgcolor: 'rgba(255,255,255,0.16)',
              display: 'flex',
              alignItems: 'center',
              justifyContent: 'center',
            }}
          >
            <Activity size={22} />
          </Box>
          <Typography variant="h6" sx={{ fontWeight: 700 }}>
            ICC Command
          </Typography>
        </Stack>

        <Box sx={{ maxWidth: 480 }}>
          <Chip
            icon={<Cloud size={14} color="#93c5fd" />}
            label="Live ServiceNow Sync Enabled"
            size="small"
            sx={{
              mb: 3,
              bgcolor: 'rgba(59, 130, 246, 0.25)',
              color: '#dbeafe',
              border: '1px solid rgba(147, 197, 253, 0.35)',
            }}
          />
          <Typography variant="h3" sx={{ fontWeight: 800, lineHeight: 1.15, mb: 2.5 }}>
            Unified incident triage, war rooms & root cause analysis.
          </Typography>
          <Typography variant="body1" sx={{ color: 'rgba(226, 232, 240, 0.88)', mb: 4, lineHeight: 1.65 }}>
            Report outages, route across specialist resolution teams, coordinate high-severity incidents,
            and synchronize records in real time with ServiceNow.
          </Typography>

          <Stack spacing={1.5}>
            {[
              'Dedicated workspaces tailored to assigned groups and permissions',
              'Two-way incident, state, and comment synchronization with ServiceNow',
              'End-to-end ITIL lifecycle with unified ticket numbering',
            ].map((point) => (
              <Stack key={point} direction="row" spacing={1.5} sx={{ alignItems: 'center' }}>
                <Shield size={16} color="#60a5fa" />
                <Typography variant="body2" sx={{ color: '#e2e8f0' }}>
                  {point}
                </Typography>
              </Stack>
            ))}
          </Stack>
        </Box>

        <Typography variant="caption" sx={{ color: 'rgba(203, 213, 225, 0.7)' }}>
          Enterprise Incident Command Center · Spring Cloud · API Gateway (8080) · ServiceNow Table API
        </Typography>
      </Box>

      {/* Right Login Card */}
      <Box sx={{ display: 'flex', alignItems: 'center', justifyContent: 'center', p: { xs: 2.5, sm: 5 } }}>
        <Paper sx={{ width: '100%', maxWidth: 440, p: { xs: 3, sm: 4.5 }, boxShadow: '0 10px 30px rgba(15, 23, 42, 0.06)' }}>
          <Stack spacing={3}>
            <Box>
              <Typography variant="h4" sx={{ mb: 0.75 }}>
                Sign in
              </Typography>
              <Typography variant="body2" color="text.secondary">
                Sign in with your organization email and password.
              </Typography>
            </Box>

            {error && <Alert severity="error">{error}</Alert>}

            <Box component="form" onSubmit={handleSubmit} autoComplete="off">
              <Stack spacing={2.25}>
                <TextField
                  label="Email"
                  name="email"
                  type="email"
                  value={email}
                  onChange={(e) => setEmail(e.target.value)}
                  required
                  fullWidth
                  autoComplete="off"
                  slotProps={{
                    htmlInput: {
                      autoComplete: 'off',
                    },
                    input: {
                      startAdornment: (
                        <InputAdornment position="start">
                          <Mail size={18} color="#64748b" />
                        </InputAdornment>
                      ),
                    },
                  }}
                />
                <TextField
                  label="Password"
                  name="password"
                  type={showPassword ? 'text' : 'password'}
                  value={password}
                  onChange={(e) => setPassword(e.target.value)}
                  required
                  fullWidth
                  autoComplete="off"
                  slotProps={{
                    htmlInput: {
                      autoComplete: 'off',
                    },
                    input: {
                      startAdornment: (
                        <InputAdornment position="start">
                          <Lock size={18} color="#64748b" />
                        </InputAdornment>
                      ),
                      endAdornment: (
                        <InputAdornment position="end">
                          <IconButton
                            onClick={() => setShowPassword((s) => !s)}
                            edge="end"
                            size="small"
                            aria-label="toggle password visibility"
                          >
                            {showPassword ? <EyeOff size={18} /> : <Eye size={18} />}
                          </IconButton>
                        </InputAdornment>
                      ),
                    },
                  }}
                />
                <Button
                  type="submit"
                  variant="contained"
                  size="large"
                  disabled={busy || !email.trim() || !password}
                  sx={{ py: 1.25 }}
                >
                  {busy ? 'Signing in...' : 'Sign in'}
                </Button>
              </Stack>
            </Box>
          </Stack>
        </Paper>
      </Box>
    </Box>
  );
}
