import CloseRounded from '@mui/icons-material/CloseRounded';
import Alert from '@mui/material/Alert';
import Box from '@mui/material/Box';
import Button from '@mui/material/Button';
import Dialog from '@mui/material/Dialog';
import DialogActions from '@mui/material/DialogActions';
import DialogContent from '@mui/material/DialogContent';
import DialogTitle from '@mui/material/DialogTitle';
import IconButton from '@mui/material/IconButton';
import { useTheme } from '@mui/material/styles';
import TextField from '@mui/material/TextField';
import ToggleButton from '@mui/material/ToggleButton';
import ToggleButtonGroup from '@mui/material/ToggleButtonGroup';
import Typography from '@mui/material/Typography';
import useMediaQuery from '@mui/material/useMediaQuery';
import { useId, useState, type FormEvent } from 'react';
import { useTranslation } from 'react-i18next';
import { useSaveEvaluationMutation } from '../../api/api';
import { errorMessage } from '../../api/errors';
import type { StageEvaluations } from '../../api/types';
import { useToast } from '../../ui/Toast';
import { draftOf, isComplete, RECOMMENDATIONS, SCALE, toInput, type Draft } from './rating';

const choice = {
  '& .MuiToggleButton-root': { px: 0.5, lineHeight: 1.3, fontSize: '0.8125rem', textTransform: 'none' },
  '& .MuiToggleButton-root.Mui-selected, & .MuiToggleButton-root.Mui-selected:hover': {
    bgcolor: 'secondary.main',
    color: 'secondary.contrastText',
  },
} as const;

interface Props {
  applicationId: string;
  candidateName: string;
  stage: StageEvaluations;
  onClose: (submitted: boolean) => void;
}

/** Ma grille pour une étape. Fermer sans envoyer garde ce qui est saisi en brouillon. */
export function EvaluationDialog({ applicationId, candidateName, stage, onClose }: Props) {
  const { t } = useTranslation();
  const titleId = useId();
  const formId = useId();
  const theme = useTheme();
  const small = useMediaQuery(theme.breakpoints.down('sm'));
  const toast = useToast();
  const [initial] = useState(() => draftOf(stage));
  const [draft, setDraft] = useState<Draft>(initial);
  // Une note déjà écrite reste visible ; les autres champs ne s'ouvrent qu'à la demande.
  const [noted, setNoted] = useState(
    () => new Set(Object.entries(initial.ratings).filter(([, r]) => r.note).map(([id]) => id)),
  );
  const [save, { isLoading, error }] = useSaveEvaluationMutation();
  const dirty = JSON.stringify(draft) !== JSON.stringify(initial);

  const rate = (id: string, changes: Partial<Draft['ratings'][string]>) =>
    setDraft((d) => ({ ...d, ratings: { ...d.ratings, [id]: { ...d.ratings[id]!, ...changes } } }));
  const send = (submit: boolean) =>
    save({ applicationId, stageId: stage.stageId, submit, sheet: toInput(draft) });

  const submit = async (event: FormEvent) => {
    event.preventDefault();
    const result = await send(true);
    if (result.error) return;
    toast(t('evaluations.sent'));
    onClose(true);
  };
  const keep = () => {
    if (dirty) {
      void send(false).then((r) => toast(r.error ? errorMessage(r.error, t) : t('evaluations.draftSaved')));
    }
    onClose(false);
  };

  return (
    <Dialog open onClose={isLoading ? undefined : keep} aria-labelledby={titleId} maxWidth="sm" fullWidth fullScreen={small}>
      <DialogTitle id={titleId} component="div" sx={{ display: 'flex', alignItems: 'flex-start', gap: 2 }}>
        <Box sx={{ flex: 1, minWidth: 0 }}>
          <Typography variant="h2">
            <bdi>{t('evaluations.form.title', { name: candidateName })}</bdi>
          </Typography>
          <Typography variant="body2" color="text.secondary">
            <bdi>{stage.stageName}</bdi>
          </Typography>
        </Box>
        <IconButton onClick={keep} aria-label={t('common.close')} disabled={isLoading}>
          <CloseRounded />
        </IconButton>
      </DialogTitle>

      <DialogContent dividers>
        <Box component="form" id={formId} onSubmit={(e) => void submit(e)} noValidate>
          {stage.criteria.map((criterion, index) => {
            const rating = draft.ratings[criterion.id]!;
            const labelId = `${formId}-${criterion.id}`;
            return (
              <Box
                key={criterion.id}
                sx={{ pb: 2, pt: index ? 2 : 0, borderTop: index ? 1 : 0, borderColor: 'divider', display: 'grid', gap: 1 }}
              >
                <Box sx={{ display: 'flex', flexWrap: 'wrap', alignItems: 'baseline', columnGap: 1 }}>
                  <Typography id={labelId} variant="subtitle2" sx={{ flex: 1 }}>
                    <bdi>{criterion.label}</bdi>
                  </Typography>
                  <Typography variant="body2" color="text.secondary">
                    {t('evaluations.form.weight', { weight: criterion.weight })}
                  </Typography>
                </Box>
                <ToggleButtonGroup
                  exclusive
                  fullWidth
                  size="small"
                  value={rating.score}
                  onChange={(_, value: number | null) => rate(criterion.id, { score: value })}
                  aria-labelledby={labelId}
                  sx={choice}
                >
                  {SCALE.map((score) => (
                    <ToggleButton key={score} value={score}>
                      {t(`evaluations.scale.${score}`)}
                    </ToggleButton>
                  ))}
                </ToggleButtonGroup>
                {noted.has(criterion.id) ? (
                  <TextField
                    label={t('evaluations.form.note', { criterion: criterion.label })}
                    value={rating.note}
                    onChange={(e) => rate(criterion.id, { note: e.target.value })}
                    multiline
                    slotProps={{ htmlInput: { maxLength: 500, dir: 'auto' } }}
                  />
                ) : (
                  <Button
                    size="small"
                    onClick={() => setNoted((ids) => new Set(ids).add(criterion.id))}
                    sx={{ justifySelf: 'start', minWidth: 0 }}
                  >
                    {t('evaluations.form.addNote')}
                  </Button>
                )}
              </Box>
            );
          })}

          <Box sx={{ borderTop: 2, borderColor: 'secondary.main', pt: 2, display: 'grid', gap: 1.5 }}>
            <Typography id={`${formId}-overall`} variant="h3">
              {t('evaluations.form.overall')}
            </Typography>
            <ToggleButtonGroup
              exclusive
              fullWidth
              size="small"
              orientation={small ? 'vertical' : 'horizontal'}
              value={draft.recommendation}
              onChange={(_, value: Draft['recommendation']) => setDraft((d) => ({ ...d, recommendation: value }))}
              aria-labelledby={`${formId}-overall`}
              sx={choice}
            >
              {RECOMMENDATIONS.map((value) => (
                <ToggleButton key={value} value={value}>
                  {t(`evaluations.recommendations.${value}`)}
                </ToggleButton>
              ))}
            </ToggleButtonGroup>
            <TextField
              label={t('evaluations.form.comment')}
              helperText={t('evaluations.form.commentHint')}
              value={draft.comment}
              onChange={(e) => setDraft((d) => ({ ...d, comment: e.target.value }))}
              multiline
              minRows={3}
              slotProps={{ htmlInput: { maxLength: 4000, dir: 'auto' } }}
            />
            {error !== undefined && <Alert severity="error">{errorMessage(error, t)}</Alert>}
          </Box>
        </Box>
      </DialogContent>

      <DialogActions sx={{ px: 3, py: 2, flexWrap: 'wrap', gap: 1 }}>
        <Typography variant="body2" color="text.secondary" sx={{ flex: '1 1 200px' }}>
          {t('evaluations.form.final')}
        </Typography>
        <Button color="secondary" disabled={isLoading || !dirty} onClick={keep}>
          {t('evaluations.form.saveDraft')}
        </Button>
        <Button type="submit" form={formId} variant="contained" loading={isLoading} disabled={!isComplete(draft)}>
          {t('evaluations.form.submit')}
        </Button>
      </DialogActions>
    </Dialog>
  );
}
