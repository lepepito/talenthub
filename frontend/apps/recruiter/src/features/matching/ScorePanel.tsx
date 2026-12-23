import CancelRounded from '@mui/icons-material/CancelRounded';
import CheckCircleRounded from '@mui/icons-material/CheckCircleRounded';
import EditOutlined from '@mui/icons-material/EditOutlined';
import HelpOutlineRounded from '@mui/icons-material/HelpOutlineRounded';
import TonalityRounded from '@mui/icons-material/TonalityRounded';
import Alert from '@mui/material/Alert';
import Box from '@mui/material/Box';
import Button from '@mui/material/Button';
import Chip from '@mui/material/Chip';
import IconButton from '@mui/material/IconButton';
import LinearProgress from '@mui/material/LinearProgress';
import TextField from '@mui/material/TextField';
import ToggleButton from '@mui/material/ToggleButton';
import ToggleButtonGroup from '@mui/material/ToggleButtonGroup';
import Tooltip from '@mui/material/Tooltip';
import Typography from '@mui/material/Typography';
import { useState, type FormEvent } from 'react';
import { useTranslation } from 'react-i18next';
import { api, useCorrectScoreMutation, useScoreQuery } from '../../api/api';
import { errorMessage } from '../../api/errors';
import type { ApplicationDetail, Criterion, Offer } from '../../api/types';
import { formatNumber } from '../../i18n/format';
import { useToast } from '../../ui/Toast';
import { criterionDetail, criterionLabel } from './format';

interface Props {
  application: ApplicationDetail;
  offer: Offer | undefined;
  canWrite: boolean;
}

/** Le score et ce qui le compose, critère par critère ; le recruteur peut juger autrement. */
export function ScorePanel({ application, offer, canWrite }: Props) {
  const { t } = useTranslation();
  const cv = api.endpoints.cvAnalysis.useQueryState(application.id);
  const known = api.endpoints.score.useQueryState(application.id);
  // Le score suit la lecture du CV de quelques instants : on le redemande tant qu'il manque.
  const waiting = Boolean(application.cvDocumentId) && !known.data && cv.data?.status !== 'FAILED';
  const { currentData: score, error } = useScoreQuery(application.id, {
    skip: !application.cvDocumentId,
    pollingInterval: waiting ? 2500 : 0,
  });

  return (
    <Box component="section" aria-labelledby="score-title" sx={{ mt: 2.5 }}>
      {/* Le score lui-même est en tête de la fiche ; ici, ce qui le compose. */}
      <Typography id="score-title" variant="h3">
        {t('score.title')}
      </Typography>
      <Typography variant="body2" color="text.secondary">
        {t('score.hint')}
      </Typography>

      {!application.cvDocumentId && (
        <Typography variant="body2" sx={{ mt: 1.5 }}>
          {t('score.noCv')}
        </Typography>
      )}
      {application.cvDocumentId && !score && (
        <Typography variant="body2" color="text.secondary" sx={{ mt: 1.5 }}>
          {error && 'status' in error && error.status !== 404 ? errorMessage(error, t) : t('score.pending')}
        </Typography>
      )}
      {waiting && !score && <LinearProgress sx={{ mt: 1 }} aria-label={t('common.loading')} />}

      {score && (
        <Box component="ul" sx={{ listStyle: 'none', m: 0, mt: 1.5, p: 0 }}>
          {score.criteria.map((criterion) => (
            <CriterionRow
              key={`${application.id}-${criterion.key}`}
              application={application}
              offer={offer}
              criterion={criterion}
              canWrite={canWrite}
            />
          ))}
        </Box>
      )}
    </Box>
  );
}

function StatusIcon({ ratio }: { ratio: number | null }) {
  const { t } = useTranslation();
  if (ratio === null) return <HelpOutlineRounded fontSize="small" color="disabled" titleAccess={t('score.status.unknown')} />;
  if (ratio >= 1) return <CheckCircleRounded fontSize="small" color="success" titleAccess={t('score.status.met')} />;
  if (ratio > 0) return <TonalityRounded fontSize="small" color="warning" titleAccess={t('score.status.partial')} />;
  return <CancelRounded fontSize="small" color="error" titleAccess={t('score.status.unmet')} />;
}

function CriterionRow({ application, offer, criterion, canWrite }: Props & { criterion: Criterion }) {
  const { t, i18n } = useTranslation();
  const [editing, setEditing] = useState(false);
  const label = criterionLabel(criterion, i18n.language, t);
  const number = (value: number) => formatNumber(value, i18n.language);

  return (
    <Box component="li" sx={{ display: 'grid', gridTemplateColumns: '20px minmax(0, 1fr) auto', columnGap: 1.5, py: 1.25, borderTop: 1, borderColor: 'divider' }}>
      <Box sx={{ pt: 0.25 }}>
        <StatusIcon ratio={criterion.ratio} />
      </Box>
      <Box>
        <Box sx={{ display: 'flex', flexWrap: 'wrap', alignItems: 'center', gap: 1 }}>
          <Typography variant="body2" sx={{ fontWeight: 650 }}>
            <bdi>{label}</bdi>
          </Typography>
          {criterion.required && <Chip size="small" variant="outlined" label={t('score.required')} />}
        </Box>
        <Typography variant="body2" color="text.secondary">
          {criterionDetail(criterion, offer, i18n.language, t)}
        </Typography>
        {criterion.correction && (
          <Typography variant="body2" color="primary">
            {criterion.correction.byName
              ? t('score.correctedBy', { name: criterion.correction.byName })
              : t('score.corrected')}
            {criterion.correction.note && (
              <>
                {' : '}
                <bdi>{criterion.correction.note}</bdi>
              </>
            )}
          </Typography>
        )}
      </Box>
      <Box sx={{ display: 'flex', alignItems: 'flex-start', gap: 0.5 }}>
        <Typography variant="body2" sx={{ whiteSpace: 'nowrap' }}>
          {criterion.points === null || criterion.maxPoints === null ? (
            <Box component="span" sx={{ color: 'text.secondary' }}>
              {t('score.notCounted')}
            </Box>
          ) : (
            <Box component="span" title={t('score.points', { points: number(criterion.points), max: number(criterion.maxPoints) })}>
              <bdi dir="ltr">
                {number(criterion.points)} / {number(criterion.maxPoints)}
              </bdi>
            </Box>
          )}
        </Typography>
        {canWrite && (
          <Tooltip title={t('score.adjust')}>
            <IconButton
              size="small"
              onClick={() => setEditing((open) => !open)}
              aria-expanded={editing}
              aria-label={t('score.adjustOf', { criterion: label })}
              sx={{ mt: -0.5 }}
            >
              <EditOutlined fontSize="small" />
            </IconButton>
          </Tooltip>
        )}
      </Box>
      {editing && (
        <Box sx={{ gridColumn: '2 / -1' }}>
          <CorrectionForm application={application} criterion={criterion} onDone={() => setEditing(false)} />
        </Box>
      )}
    </Box>
  );
}

function CorrectionForm({ application, criterion, onDone }: { application: ApplicationDetail; criterion: Criterion; onDone: () => void }) {
  const { t } = useTranslation();
  const toast = useToast();
  const [correct, { isLoading, error }] = useCorrectScoreMutation();
  const [ratio, setRatio] = useState<number | null>(criterion.ratio);
  const [note, setNote] = useState(criterion.correction?.note ?? '');

  const send = async (value: number | null) => {
    const result = await correct({
      offerId: application.offerId,
      id: application.id,
      criterion: criterion.key,
      ratio: value,
      note,
    });
    if (result.error) return;
    toast(t('score.saved'));
    onDone();
  };

  const submit = (event: FormEvent) => {
    event.preventDefault();
    if (ratio !== null) void send(ratio);
  };

  return (
    <Box component="form" onSubmit={submit} sx={{ display: 'grid', gap: 1, mt: 1, justifyItems: 'start' }}>
      {error && <Alert severity="error">{errorMessage(error, t)}</Alert>}
      <ToggleButtonGroup
        exclusive
        size="small"
        value={ratio}
        onChange={(_, value: number | null) => setRatio(value)}
        aria-label={t('score.judgement')}
      >
        <ToggleButton value={1}>{t('score.met')}</ToggleButton>
        <ToggleButton value={0.5}>{t('score.partial')}</ToggleButton>
        <ToggleButton value={0}>{t('score.unmet')}</ToggleButton>
      </ToggleButtonGroup>
      <TextField label={t('score.note')} value={note} onChange={(e) => setNote(e.target.value)} slotProps={{ htmlInput: { maxLength: 500 } }} />
      <Box sx={{ display: 'flex', flexWrap: 'wrap', gap: 1 }}>
        <Button type="submit" size="small" variant="contained" loading={isLoading} disabled={ratio === null}>
          {t('score.save')}
        </Button>
        {criterion.correction && (
          <Button size="small" disabled={isLoading} onClick={() => void send(null)}>
            {t('score.reset')}
          </Button>
        )}
        <Button size="small" color="secondary" onClick={onDone}>
          {t('common.cancel')}
        </Button>
      </Box>
    </Box>
  );
}
