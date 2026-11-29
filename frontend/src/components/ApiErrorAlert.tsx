import { Alert, AlertTitle } from '@mui/material';
import { ApiError } from '../api/errors';

export function ApiErrorAlert({ error, title }: { error: unknown; title?: string }) {
  if (!error) return null;
  const apiError = error instanceof ApiError ? error : null;
  const message = apiError?.message ?? (error instanceof Error ? error.message : String(error));
  const severity = apiError?.isUnavailable ? 'warning' : 'error';

  return (
    <Alert severity={severity} sx={{ borderRadius: 2 }}>
      {title && <AlertTitle>{title}</AlertTitle>}
      {message}
      {apiError?.correlationId ? ` (Ref: ${apiError.correlationId})` : ''}
    </Alert>
  );
}
