import { useState, type FormEvent } from 'react';
import { useNavigate } from 'react-router-dom';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import {
  Box,
  Button,
  Chip,
  Dialog,
  DialogActions,
  DialogContent,
  DialogTitle,
  Grid,
  LinearProgress,
  MenuItem,
  Paper,
  Stack,
  TextField,
  Typography,
} from '@mui/material';
import { Clock, LayoutGrid, Send, Users } from 'lucide-react';
import { incidentApi, unwrap } from '../../api/client';
import type { components } from '../../api/generated/incident';
import { useIncidentMetadata, useIncidentSubcategories } from '../../hooks/useIncidentChoices';
import { PageHeader } from '../../components/PageHeader';
import { ApiErrorAlert } from '../../components/ApiErrorAlert';

type CatalogItem = components['schemas']['CatalogItemResponse'];

export function CatalogPage() {
  const navigate = useNavigate();
  const queryClient = useQueryClient();

  const [selectedItem, setSelectedItem] = useState<CatalogItem | null>(null);
  const [shortDescription, setShortDescription] = useState('');
  const [details, setDetails] = useState('');
  const [catalogCategory, setCatalogCategory] = useState('');
  const [catalogSubcategory, setCatalogSubcategory] = useState('');
  const [impact, setImpact] = useState(2);
  const [urgency, setUrgency] = useState(2);

  const catalogQuery = useQuery({
    queryKey: ['catalog', 'items'],
    queryFn: () => unwrap(incidentApi.GET('/api/catalog/items')),
  });

  const metadataQuery = useIncidentMetadata(selectedItem != null);
  const subcategoriesQuery = useIncidentSubcategories(catalogCategory, selectedItem != null);
  const categories = metadataQuery.data?.categories ?? [];
  const subcategories = subcategoriesQuery.data?.subcategories ?? [];
  const subcategoryRequired = Boolean(
    subcategoriesQuery.data?.required ?? metadataQuery.data?.subcategoryRequired,
  );
  const needsSubcategory = subcategoryRequired && subcategories.length > 0;

  const submitMutation = useMutation({
    mutationFn: () => {
      if (!selectedItem?.id) throw new Error('No catalog item selected');
      return unwrap(
        incidentApi.POST('/api/catalog/items/{itemId}/request', {
          params: { path: { itemId: selectedItem.id } },
          body: {
            shortDescription: shortDescription.trim(),
            details: details.trim(),
            category: catalogCategory || selectedItem.category,
            subcategory: catalogSubcategory || undefined,
            impact,
            urgency,
          },
        }),
      );
    },
    onSuccess: (created) => {
      void queryClient.invalidateQueries({ queryKey: ['incidents'] });
      void queryClient.invalidateQueries({ queryKey: ['incident-summary'] });
      void queryClient.invalidateQueries({ queryKey: ['dashboard'] });
      setSelectedItem(null);
      setShortDescription('');
      setDetails('');
      setCatalogCategory('');
      setCatalogSubcategory('');
      if (created.id) {
        navigate(`/incidents/${created.id}`);
      }
    },
  });

  const openItem = (item: CatalogItem) => {
    const matchedCat = categories.find(
      (c) =>
        c.value?.toLowerCase() === item.category?.toLowerCase() ||
        c.label?.toLowerCase() === item.category?.toLowerCase(),
    );
    setSelectedItem(item);
    setShortDescription(item.title ?? '');
    setDetails('');
    setCatalogCategory(matchedCat?.value ?? item.category ?? '');
    setCatalogSubcategory('');
    setImpact(2);
    setUrgency(2);
  };

  const items = catalogQuery.data ?? [];

  return (
    <Box>
      <PageHeader
        title="IT Service Catalog"
        subtitle="Request services powered live by ServiceNow record producers (sc_cat_item_producer)."
      />

      {catalogQuery.isLoading && <LinearProgress sx={{ mb: 2 }} />}
      <ApiErrorAlert error={catalogQuery.error} />

      <Grid container spacing={2.5}>
        {items.map((item) => (
          <Grid key={item.id} size={{ xs: 12, sm: 6, lg: 4 }}>
            <Paper
              sx={{
                p: 3,
                height: '100%',
                display: 'flex',
                flexDirection: 'column',
                justifyContent: 'space-between',
                gap: 2,
              }}
            >
              <Box>
                <Stack direction="row" spacing={1} sx={{ alignItems: 'center', justifyContent: 'space-between', mb: 1.5 }}>
                  <Chip size="small" label={item.category} color="primary" variant="outlined" />
                  <Stack direction="row" spacing={0.5} sx={{ alignItems: 'center', color: 'text.secondary' }}>
                    <Clock size={14} />
                    <Typography variant="caption">
                      {item.itemType === 'RECORD_PRODUCER' ? 'Record Producer' : item.snTable ?? 'incident'}
                    </Typography>
                  </Stack>
                </Stack>
                <Stack direction="row" spacing={1} sx={{ alignItems: 'center', mb: 1 }}>
                  <LayoutGrid size={18} color="#1e40af" />
                  <Typography variant="h6" sx={{ fontSize: '1.02rem' }}>
                    {item.title}
                  </Typography>
                </Stack>
                <Typography variant="body2" color="text.secondary" sx={{ lineHeight: 1.6 }}>
                  {item.summary}
                </Typography>
              </Box>

              <Stack direction="row" sx={{ alignItems: 'center', justifyContent: 'space-between', pt: 1.5, borderTop: '1px solid #f1f5f9' }}>
                <Stack direction="row" spacing={0.75} sx={{ alignItems: 'center', color: 'text.secondary' }}>
                  <Users size={14} />
                  <Typography variant="caption" sx={{ fontWeight: 600 }}>
                    Auto-routed in ServiceNow
                  </Typography>
                </Stack>
                <Button size="small" variant="contained" onClick={() => openItem(item)}>
                  Request Support
                </Button>
              </Stack>
            </Paper>
          </Grid>
        ))}
      </Grid>

      <Dialog open={selectedItem != null} onClose={() => setSelectedItem(null)} fullWidth maxWidth="sm">
        <DialogTitle>Catalog Request · {selectedItem?.title}</DialogTitle>
        <Box
          component="form"
          onSubmit={(e: FormEvent) => {
            e.preventDefault();
            submitMutation.mutate();
          }}
        >
          <DialogContent dividers>
            <Stack spacing={2}>
              <ApiErrorAlert error={submitMutation.error} />
              <TextField
                label="Summary"
                value={shortDescription}
                onChange={(e) => setShortDescription(e.target.value)}
                required
                slotProps={{ htmlInput: { maxLength: 160 } }}
                fullWidth
              />
              <TextField
                label="Request / Issue Details"
                placeholder="Describe symptoms, affected workstation or application, and urgency..."
                value={details}
                onChange={(e) => setDetails(e.target.value)}
                required
                multiline
                minRows={3}
                slotProps={{ htmlInput: { maxLength: 4000 } }}
                fullWidth
              />
              <TextField
                select
                label="Category (auto-routed in ServiceNow)"
                value={catalogCategory}
                onChange={(e) => {
                  setCatalogCategory(e.target.value);
                  setCatalogSubcategory('');
                }}
                required
                disabled={metadataQuery.isLoading}
                fullWidth
              >
                <MenuItem value="">
                  <em>Select a category...</em>
                </MenuItem>
                {catalogCategory &&
                  !categories.some((c) => c.value === catalogCategory) && (
                    <MenuItem value={catalogCategory}>{catalogCategory}</MenuItem>
                  )}
                {categories.map((c) => (
                  <MenuItem key={c.value} value={c.value ?? ''}>
                    {c.label}
                  </MenuItem>
                ))}
              </TextField>
              <TextField
                select
                label="Subcategory"
                value={catalogSubcategory}
                onChange={(e) => setCatalogSubcategory(e.target.value)}
                disabled={!catalogCategory || subcategoriesQuery.isLoading || subcategories.length === 0}
                required={needsSubcategory}
                helperText={
                  !catalogCategory
                    ? 'Select a Category first to load subcategories from ServiceNow.'
                    : subcategoriesQuery.isLoading
                      ? 'Loading subcategories live from ServiceNow...'
                      : subcategories.length === 0
                        ? 'No subcategories configured in ServiceNow for this category.'
                        : needsSubcategory
                          ? 'Required by ServiceNow for this category.'
                          : 'Optional · Loaded live from ServiceNow choice list.'
                }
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
            </Stack>
          </DialogContent>
          <DialogActions>
            <Button onClick={() => setSelectedItem(null)} disabled={submitMutation.isPending}>
              Cancel
            </Button>
            <Button
              type="submit"
              variant="contained"
              endIcon={<Send size={15} />}
              disabled={
                submitMutation.isPending ||
                !shortDescription.trim() ||
                !details.trim() ||
                !catalogCategory ||
                (needsSubcategory && !catalogSubcategory)
              }
            >
              {submitMutation.isPending ? 'Submitting...' : 'Submit Request'}
            </Button>
          </DialogActions>
        </Box>
      </Dialog>
    </Box>
  );
}
