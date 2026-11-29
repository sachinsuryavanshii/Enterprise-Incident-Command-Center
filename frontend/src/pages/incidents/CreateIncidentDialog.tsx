import { useEffect, useState, type FormEvent } from 'react';
import { useMutation, useQueryClient } from '@tanstack/react-query';
import {
  Alert,
  Box,
  Button,
  Dialog,
  DialogActions,
  DialogContent,
  DialogTitle,
  MenuItem,
  Stack,
  TextField,
  Typography,
} from '@mui/material';
import { incidentApi, unwrap } from '../../api/client';
import { ApiErrorAlert } from '../../components/ApiErrorAlert';
import { useIncidentMetadata, useIncidentSubcategories } from '../../hooks/useIncidentChoices';

export function CreateIncidentDialog({
  open,
  onClose,
  onCreated,
}: {
  open: boolean;
  onClose: () => void;
  onCreated: (id: string) => void;
}) {
  const queryClient = useQueryClient();
  const [shortDescription, setShortDescription] = useState('');
  const [description, setDescription] = useState('');
  const [category, setCategory] = useState('');
  const [subcategory, setSubcategory] = useState('');
  const [impact, setImpact] = useState(2);
  const [urgency, setUrgency] = useState(2);

  useEffect(() => {
    if (!open) {
      setShortDescription('');
      setDescription('');
      setCategory('');
      setSubcategory('');
      setImpact(2);
      setUrgency(2);
    }
  }, [open]);

  const metadataQuery = useIncidentMetadata(open);
  const subcategoriesQuery = useIncidentSubcategories(category, open);

  const categories = metadataQuery.data?.categories ?? [];
  const subcategories = subcategoriesQuery.data?.subcategories ?? [];
  const subcategoryRequired = Boolean(
    subcategoriesQuery.data?.required ?? metadataQuery.data?.subcategoryRequired,
  );
  const needsSubcategory = subcategoryRequired && subcategories.length > 0;

  const handleCategoryChange = (nextCategory: string) => {
    setCategory(nextCategory);
    setSubcategory('');
  };

  const mutation = useMutation({
    mutationFn: () =>
      unwrap(
        incidentApi.POST('/api/incidents', {
          body: {
            shortDescription: shortDescription.trim(),
            description: description.trim(),
            category,
            subcategory: subcategory || undefined,
            impact,
            urgency,
          },
        }),
      ),
    onSuccess: (created) => {
      void queryClient.invalidateQueries({ queryKey: ['incidents'] });
      void queryClient.invalidateQueries({ queryKey: ['incident-summary'] });
      void queryClient.invalidateQueries({ queryKey: ['dashboard'] });
      setShortDescription('');
      setDescription('');
      setCategory('');
      setSubcategory('');
      setImpact(2);
      setUrgency(2);
      if (created.id) {
        onCreated(created.id);
      } else {
        onClose();
      }
    },
  });

  const handleSubmit = (e: FormEvent) => {
    e.preventDefault();
    if (!category || (needsSubcategory && !subcategory)) return;
    mutation.mutate();
  };

  const subcategoryHelper = !category
    ? 'Select a Category first to load subcategories from ServiceNow.'
    : subcategoriesQuery.isLoading
      ? 'Loading subcategories live from ServiceNow...'
      : subcategoriesQuery.error
        ? 'Failed to load subcategories from ServiceNow.'
        : subcategories.length === 0
          ? 'No subcategories configured in ServiceNow for this category.'
          : needsSubcategory
            ? 'Required by ServiceNow for this category.'
            : 'Optional · Loaded live from ServiceNow choice list (sys_choice).';

  return (
    <Dialog open={open} onClose={onClose} fullWidth maxWidth="sm">
      <DialogTitle>Report New Incident</DialogTitle>
      <Box component="form" onSubmit={handleSubmit}>
        <DialogContent dividers>
          <Stack spacing={2.25}>
            <ApiErrorAlert error={mutation.error ?? subcategoriesQuery.error} />
            <TextField
              label="Short Description"
              placeholder="e.g. Core switch offline on floor 3"
              value={shortDescription}
              onChange={(e) => setShortDescription(e.target.value)}
              required
              slotProps={{ htmlInput: { maxLength: 160 } }}
              fullWidth
            />
            <TextField
              label="Detailed Description"
              placeholder="Describe affected users, systems, symptoms, and start time..."
              value={description}
              onChange={(e) => setDescription(e.target.value)}
              required
              multiline
              minRows={3}
              slotProps={{ htmlInput: { maxLength: 4000 } }}
              fullWidth
            />
            <TextField
              select
              label="Category (auto-routed by ServiceNow Assignment Rules)"
              value={category}
              onChange={(e) => handleCategoryChange(e.target.value)}
              required
              disabled={metadataQuery.isLoading}
              helperText={
                metadataQuery.isLoading ? 'Loading categories live from ServiceNow...' : undefined
              }
              fullWidth
            >
              <MenuItem value="">
                <em>Select a category...</em>
              </MenuItem>
              {categories.map((c) => (
                <MenuItem key={c.value} value={c.value ?? ''}>
                  {c.label}
                </MenuItem>
              ))}
            </TextField>

            <TextField
              select
              label="Subcategory"
              value={subcategory}
              onChange={(e) => setSubcategory(e.target.value)}
              disabled={!category || subcategoriesQuery.isLoading || subcategories.length === 0}
              required={needsSubcategory}
              helperText={subcategoryHelper}
              fullWidth
            >
              <MenuItem value="">
                <em>{needsSubcategory ? 'Select a subcategory...' : 'None (Optional)'}</em>
              </MenuItem>
              {subcategories.map((s) => (
                <MenuItem key={s.value} value={s.value ?? ''}>
                  {s.label}
                </MenuItem>
              ))}
            </TextField>

            <Stack direction={{ xs: 'column', sm: 'row' }} spacing={2}>
              <TextField
                select
                label="Impact"
                value={impact}
                onChange={(e) => setImpact(Number(e.target.value))}
                fullWidth
              >
                <MenuItem value={1}>1 · High (Enterprise / Team)</MenuItem>
                <MenuItem value={2}>2 · Medium (Department)</MenuItem>
                <MenuItem value={3}>3 · Low (Individual)</MenuItem>
              </TextField>
              <TextField
                select
                label="Urgency"
                value={urgency}
                onChange={(e) => setUrgency(Number(e.target.value))}
                fullWidth
              >
                <MenuItem value={1}>1 · High (Immediate)</MenuItem>
                <MenuItem value={2}>2 · Medium (Normal)</MenuItem>
                <MenuItem value={3}>3 · Low (Scheduled)</MenuItem>
              </TextField>
            </Stack>

            <Alert severity="info" icon={false} sx={{ py: 0.75 }}>
              <Typography variant="body2">
                Priority calculation (ServiceNow Data Lookup) and group auto-assignment run live in ServiceNow when created.
              </Typography>
            </Alert>
          </Stack>
        </DialogContent>
        <DialogActions sx={{ px: 3, py: 2 }}>
          <Button onClick={onClose} disabled={mutation.isPending}>
            Cancel
          </Button>
          <Button
            type="submit"
            variant="contained"
            disabled={
              mutation.isPending ||
              !shortDescription.trim() ||
              !description.trim() ||
              !category ||
              (needsSubcategory && !subcategory)
            }
          >
            {mutation.isPending ? 'Creating & Syncing...' : 'Create Incident'}
          </Button>
        </DialogActions>
      </Box>
    </Dialog>
  );
}
