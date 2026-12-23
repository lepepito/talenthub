import Alert from '@mui/material/Alert';
import Box from '@mui/material/Box';
import Button from '@mui/material/Button';
import Dialog from '@mui/material/Dialog';
import DialogActions from '@mui/material/DialogActions';
import DialogContent from '@mui/material/DialogContent';
import DialogTitle from '@mui/material/DialogTitle';
import LinearProgress from '@mui/material/LinearProgress';
import { useTheme } from '@mui/material/styles';
import Typography from '@mui/material/Typography';
import useMediaQuery from '@mui/material/useMediaQuery';
import { useId, useState } from 'react';
import { useTranslation } from 'react-i18next';
import { Link, useSearchParams } from 'react-router';
import { useApplicationEvaluationsQuery, usePendingEvaluationsQuery } from '../../api/api';
import { errorMessage } from '../../api/errors';
import type { PendingEvaluation } from '../../api/types';
import { useAppSelector } from '../../app/store';
import { formatDateTime } from '../../i18n/format';
import { PageHeader } from '../../ui/PageHeader';
import { EvaluationDialog } from './EvaluationDialog';
import { StageView } from './StageView';

/** Les avis qu'on attend de moi. Le lien reçu par e-mail ouvre directement le bon formulaire. */
export function EvaluationsPage() {
  const { t } = useTranslation();
  const [params, setParams] = useSearchParams();
  const { data: pending, error } = usePendingEvaluationsQuery(undefined, { refetchOnMountOrArgChange: true });
  const applicationId = params.get('candidature');
  const stageId = params.get('etape');

  return (
    <Box sx={{ maxWidth: 820 }}>
      <PageHeader title={t('evaluations.page.title')} description={t('evaluations.page.intro')} />
      {error && <Alert severity="error">{errorMessage(error, t)}</Alert>}
      {!pending && !error && <LinearProgress aria-label={t('common.loading')} />}
      {pending && !pending.length && (
        <Box sx={{ borderTop: 1, borderColor: 'divider', py: 4 }}>
          <Typography variant="h2">{t('evaluations.page.emptyTitle')}</Typography>
          <Typography color="text.secondary" sx={{ mt: 0.5 }}>
            {t('evaluations.page.emptyText')}
          </Typography>
        </Box>
      )}
      {!!pending?.length && (
        <Box component="ul" sx={{ listStyle: 'none', m: 0, p: 0 }}>
          {pending.map((item) => (
            <Row
              key={`${item.applicationId}-${item.stageId}`}
              item={item}
              onEvaluate={() => setParams({ candidature: item.applicationId, etape: item.stageId })}
            />
          ))}
        </Box>
      )}
      {applicationId && stageId && (
        <Answer
          key={`${applicationId}-${stageId}`}
          applicationId={applicationId}
          stageId={stageId}
          onClose={() => setParams({}, { replace: true })}
        />
      )}
    </Box>
  );
}

function Row({ item, onEvaluate }: { item: PendingEvaluation; onEvaluate: () => void }) {
  const { t, i18n } = useTranslation();
  const timeZone = useAppSelector((s) => s.auth.company?.timezone);
  const reason = [
    item.interviewAt && t('evaluations.page.interviewOn', { date: formatDateTime(item.interviewAt, i18n.language, timeZone) }),
    item.requestedBy && t('evaluations.page.requestedBy', { name: item.requestedBy }),
    item.draft && t('evaluations.page.draft'),
  ].filter(Boolean);

  return (
    <Box component="li" sx={{ display: 'flex', flexWrap: 'wrap', alignItems: 'center', gap: 2, py: 2, borderTop: 1, borderColor: 'divider' }}>
      <Box sx={{ flex: '1 1 300px', minWidth: 0 }}>
        <Typography variant="h3">
          <bdi>
            {item.firstName} {item.lastName}
          </bdi>
        </Typography>
        <Typography variant="body2">
          <bdi>{item.offerTitle}</bdi>, <bdi>{item.stageName}</bdi>
        </Typography>
        <Typography variant="body2" color="text.secondary">
          {reason.join('. ')}
        </Typography>
      </Box>
      <Box sx={{ display: 'flex', gap: 1 }}>
        {item.canOpen && (
          <Button component={Link} to={`/offres/${item.offerId}?candidature=${item.applicationId}`} color="secondary">
            {t('evaluations.page.openFile')}
          </Button>
        )}
        <Button variant="contained" onClick={onEvaluate}>
          {t('evaluations.page.evaluate')}
        </Button>
      </Box>
    </Box>
  );
}

/** Le formulaire ; après l'envoi (ou si c'est déjà fait), la comparaison des avis. */
function Answer({ applicationId, stageId, onClose }: { applicationId: string; stageId: string; onClose: () => void }) {
  const { t } = useTranslation();
  const titleId = useId();
  const theme = useTheme();
  const small = useMediaQuery(theme.breakpoints.down('sm'));
  const canWrite = useAppSelector((s) => s.auth.user?.role !== 'HIRING_MANAGER');
  const { currentData, error } = useApplicationEvaluationsQuery(applicationId, { refetchOnMountOrArgChange: true });
  const stage = currentData?.stages.find((s) => s.stageId === stageId);
  const [editing, setEditing] = useState<boolean | null>(null);
  // Décidé à l'arrivée des données : l'envoi ne doit pas remplacer le formulaire sous la main.
  if (editing === null && stage) setEditing(stage.canEvaluate);
  const name = currentData ? `${currentData.firstName} ${currentData.lastName}` : '';

  if (stage && editing) {
    return (
      <EvaluationDialog
        applicationId={applicationId}
        candidateName={name}
        stage={stage}
        onClose={(submitted) => (submitted ? setEditing(false) : onClose())}
      />
    );
  }
  return (
    <Dialog open onClose={onClose} aria-labelledby={titleId} maxWidth="sm" fullWidth fullScreen={small}>
      <DialogTitle id={titleId} component="div">
        <Typography variant="h2">
          <bdi>{name}</bdi>
        </Typography>
        {stage && (
          <Typography variant="body2" color="text.secondary">
            <bdi>{currentData?.offerTitle}</bdi>, <bdi>{stage.stageName}</bdi>
          </Typography>
        )}
      </DialogTitle>
      <DialogContent dividers>
        {error && <Alert severity="error">{errorMessage(error, t)}</Alert>}
        {!currentData && !error && <LinearProgress aria-label={t('common.loading')} />}
        {currentData && !stage && <Alert severity="info">{t('evaluations.none')}</Alert>}
        {stage && <StageView applicationId={applicationId} candidateName={name} stage={stage} canWrite={canWrite} />}
      </DialogContent>
      <DialogActions sx={{ px: 3, py: 2 }}>
        <Button onClick={onClose}>{t('common.close')}</Button>
      </DialogActions>
    </Dialog>
  );
}
