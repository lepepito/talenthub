import AddRounded from '@mui/icons-material/AddRounded';
import DeleteOutlineRounded from '@mui/icons-material/DeleteOutlineRounded';
import Alert from '@mui/material/Alert';
import Box from '@mui/material/Box';
import Button from '@mui/material/Button';
import Dialog from '@mui/material/Dialog';
import DialogActions from '@mui/material/DialogActions';
import DialogContent from '@mui/material/DialogContent';
import DialogTitle from '@mui/material/DialogTitle';
import IconButton from '@mui/material/IconButton';
import LinearProgress from '@mui/material/LinearProgress';
import MenuItem from '@mui/material/MenuItem';
import TextField from '@mui/material/TextField';
import Typography from '@mui/material/Typography';
import { useId, useState, type FormEvent } from 'react';
import { useTranslation } from 'react-i18next';
import { useSaveScorecardMutation, useScorecardQuery } from '../../api/api';
import { errorMessage } from '../../api/errors';
import type { ScorecardCriterionInput, Scorecard } from '../../api/types';
import { useToast } from '../../ui/Toast';

const MAX = 10;
const WEIGHTS = [1, 2, 3, 4, 5];

interface Props {
  offerId: string;
  stage: { id: string; name: string };
  readOnly: boolean;
  onClose: () => void;
}

/** La grille d'une étape du pipeline : ses critères et leur poids. */
export function ScorecardDialog(props: Props) {
  const { t } = useTranslation();
  const titleId = useId();
  const { currentData: scorecard, error } = useScorecardQuery({ offerId: props.offerId, stageId: props.stage.id });

  return (
    <Dialog open onClose={props.onClose} aria-labelledby={titleId} maxWidth="sm" fullWidth>
      <DialogTitle id={titleId}>
        <bdi>{t('evaluations.grid.title', { stage: props.stage.name })}</bdi>
      </DialogTitle>
      {scorecard ? (
        <Editor scorecard={scorecard} {...props} />
      ) : (
        <DialogContent>
          {error ? <Alert severity="error">{errorMessage(error, t)}</Alert> : <LinearProgress aria-label={t('common.loading')} />}
        </DialogContent>
      )}
    </Dialog>
  );
}

type Row = ScorecardCriterionInput & { key: string };

function Editor({ scorecard, offerId, stage, readOnly, onClose }: Props & { scorecard: Scorecard }) {
  const { t } = useTranslation();
  const toast = useToast();
  const [rows, setRows] = useState<Row[]>(() =>
    scorecard.criteria.map((c) => ({ key: c.id, id: c.id, label: c.label, weight: c.weight })),
  );
  const [save, { isLoading, error }] = useSaveScorecardMutation();

  const patch = (key: string, changes: Partial<Row>) =>
    setRows((current) => current.map((row) => (row.key === key ? { ...row, ...changes } : row)));

  const submit = async (event: FormEvent) => {
    event.preventDefault();
    const criteria = rows.map(({ id, label, weight }) => ({ id, label: label.trim(), weight }));
    const result = await save({ offerId, stageId: stage.id, criteria });
    if (result.error) return;
    toast(t('evaluations.grid.saved'));
    onClose();
  };

  return (
    <Box component="form" onSubmit={(e) => void submit(e)} noValidate sx={{ display: 'contents' }}>
      <DialogContent sx={{ display: 'grid', gap: 2 }}>
        <Typography color="text.secondary">{t('evaluations.grid.text')}</Typography>
        {!scorecard.configured && !readOnly && <Alert severity="info">{t('evaluations.grid.suggested')}</Alert>}
        <Box component="ul" sx={{ listStyle: 'none', m: 0, p: 0, display: 'grid', gap: 1.5 }}>
          {rows.map((row, index) => (
            <Box component="li" key={row.key} sx={{ display: 'flex', gap: 1, alignItems: 'center' }}>
              <TextField
                label={t('evaluations.grid.criterion', { number: index + 1 })}
                value={row.label}
                onChange={(e) => patch(row.key, { label: e.target.value })}
                disabled={readOnly}
                slotProps={{ htmlInput: { maxLength: 80, dir: 'auto' } }}
              />
              <TextField
                select
                label={t('evaluations.grid.weight')}
                value={row.weight}
                onChange={(e) => patch(row.key, { weight: Number(e.target.value) })}
                disabled={readOnly}
                sx={{ width: 96, flexShrink: 0 }}
              >
                {WEIGHTS.map((weight) => (
                  <MenuItem key={weight} value={weight}>
                    {weight}
                  </MenuItem>
                ))}
              </TextField>
              {!readOnly && (
                <IconButton
                  size="small"
                  disabled={rows.length === 1}
                  onClick={() => setRows((current) => current.filter((r) => r.key !== row.key))}
                  aria-label={t('evaluations.grid.remove', { name: row.label || index + 1 })}
                >
                  <DeleteOutlineRounded fontSize="small" />
                </IconButton>
              )}
            </Box>
          ))}
        </Box>
        {!readOnly && (
          <Button
            startIcon={<AddRounded />}
            disabled={rows.length >= MAX}
            onClick={() => setRows((current) => [...current, { key: crypto.randomUUID(), id: null, label: '', weight: 3 }])}
            sx={{ justifySelf: 'start' }}
          >
            {t('evaluations.grid.add')}
          </Button>
        )}
        {error !== undefined && <Alert severity="error">{errorMessage(error, t)}</Alert>}
      </DialogContent>
      <DialogActions sx={{ px: 3, pb: 2 }}>
        <Button color="secondary" onClick={onClose}>
          {t(readOnly ? 'common.close' : 'common.cancel')}
        </Button>
        {!readOnly && (
          <Button type="submit" variant="contained" loading={isLoading} disabled={rows.some((r) => !r.label.trim())}>
            {t('evaluations.grid.save')}
          </Button>
        )}
      </DialogActions>
    </Box>
  );
}
