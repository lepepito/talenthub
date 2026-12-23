import CheckCircleRounded from '@mui/icons-material/CheckCircleRounded';
import ScheduleRounded from '@mui/icons-material/ScheduleRounded';
import Alert from '@mui/material/Alert';
import Box from '@mui/material/Box';
import Button from '@mui/material/Button';
import Typography from '@mui/material/Typography';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { useRevealEvaluationsMutation } from '../../api/api';
import { errorMessage } from '../../api/errors';
import type { StageEvaluations } from '../../api/types';
import { useAppSelector } from '../../app/store';
import { ConfirmDialog } from '../../ui/ConfirmDialog';
import { useToast } from '../../ui/Toast';
import { comma } from '../interviews/format';
import { Comparison } from './Comparison';
import { EvaluationDialog } from './EvaluationDialog';
import { RequestDialog } from './RequestDialog';

/** Une étape : qui est attendu, ce que je peux faire, et les avis quand je peux les voir. */
export function StageView({
  applicationId,
  candidateName,
  stage,
  canWrite,
}: {
  applicationId: string;
  candidateName: string;
  stage: StageEvaluations;
  canWrite: boolean;
}) {
  const { t, i18n } = useTranslation();
  const toast = useToast();
  const me = useAppSelector((s) => s.auth.user?.id);
  const [open, setOpen] = useState<'form' | 'request' | 'reveal' | null>(null);
  const [reveal] = useRevealEvaluationsMutation();
  const submitted = stage.mine?.submittedAt ? stage.mine : null;
  const sheets = stage.others ? [...(submitted ? [submitted] : []), ...stage.others] : [];
  const hidden = stage.others ? 0 : stage.evaluators.filter((e) => e.submitted && e.userId !== me).length;

  const showAll = async () => {
    const result = await reveal({ applicationId, stageId: stage.stageId });
    if (result.error) toast(errorMessage(result.error, t));
  };

  return (
    <Box sx={{ display: 'grid', gap: 2 }}>
      <Box>
        <Typography variant="h3" sx={{ mb: 0.5 }}>
          {t('evaluations.evaluators')}
        </Typography>
        {stage.evaluators.length === 0 ? (
          <Typography variant="body2" color="text.secondary">
            {t('evaluations.nobody')}
          </Typography>
        ) : (
          <Box component="ul" sx={{ listStyle: 'none', m: 0, p: 0 }}>
            {stage.evaluators.map((person) => (
              <Box component="li" key={person.userId} sx={{ display: 'flex', alignItems: 'center', gap: 1.5, py: 0.75, borderBottom: 1, borderColor: 'divider' }}>
                <Box sx={{ flex: 1, minWidth: 0 }}>
                  <Typography variant="body2" sx={{ fontWeight: 600 }}>
                    <bdi>{person.name}</bdi>
                  </Typography>
                  <Typography variant="body2" color="text.secondary">
                    {[person.interviewer && t('evaluations.interviewer'), person.requested && t('evaluations.asked')]
                      .filter(Boolean)
                      .join(comma(i18n.language))}
                  </Typography>
                </Box>
                <Box sx={{ display: 'flex', alignItems: 'center', gap: 0.5, color: person.submitted ? 'success.main' : 'text.secondary' }}>
                  {person.submitted ? <CheckCircleRounded fontSize="small" /> : <ScheduleRounded fontSize="small" />}
                  <Typography variant="body2">{t(person.submitted ? 'evaluations.submitted' : 'evaluations.waiting')}</Typography>
                </Box>
              </Box>
            ))}
          </Box>
        )}
      </Box>

      <Box sx={{ display: 'flex', flexWrap: 'wrap', gap: 1, alignItems: 'center' }}>
        {stage.canEvaluate && (
          <Button variant="contained" onClick={() => setOpen('form')}>
            {t(stage.mine ? 'evaluations.resume' : 'evaluations.give')}
          </Button>
        )}
        {canWrite && (
          <Button variant="outlined" color="secondary" onClick={() => setOpen('request')}>
            {t('evaluations.request')}
          </Button>
        )}
        {stage.canReveal && (
          <Button color="secondary" onClick={() => setOpen('reveal')}>
            {t('evaluations.reveal')}
          </Button>
        )}
      </Box>

      {hidden > 0 && (
        <Alert severity="info" icon={false}>
          {t('evaluations.hidden', { count: hidden })}
        </Alert>
      )}
      {stage.revealed && (
        <Alert severity="info" icon={false}>
          {t('evaluations.revealed')}
        </Alert>
      )}
      {sheets.length > 0 && <Comparison stage={stage} sheets={sheets} summary={stage.summary} me={me} />}

      {open === 'form' && (
        <EvaluationDialog
          applicationId={applicationId}
          candidateName={candidateName}
          stage={stage}
          onClose={() => setOpen(null)}
        />
      )}
      {open === 'request' && (
        <RequestDialog
          applicationId={applicationId}
          candidateName={candidateName}
          stage={stage}
          onClose={() => setOpen(null)}
        />
      )}
      {open === 'reveal' && (
        <ConfirmDialog
          title={t('evaluations.revealTitle')}
          text={t('evaluations.revealText')}
          action={t('evaluations.revealAction')}
          onConfirm={() => void showAll()}
          onClose={() => setOpen(null)}
        />
      )}
    </Box>
  );
}
