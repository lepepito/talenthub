import Alert from '@mui/material/Alert';
import Box from '@mui/material/Box';
import LinearProgress from '@mui/material/LinearProgress';
import MenuItem from '@mui/material/MenuItem';
import TextField from '@mui/material/TextField';
import Typography from '@mui/material/Typography';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { useApplicationEvaluationsQuery } from '../../api/api';
import { errorMessage } from '../../api/errors';
import { comma } from '../interviews/format';
import { StageView } from './StageView';

/** L'onglet « Avis » de la fiche : l'étape actuelle d'abord, les autres au choix. */
export function EvaluationsPanel({ applicationId, canWrite }: { applicationId: string; canWrite: boolean }) {
  const { t, i18n } = useTranslation();
  const { currentData, error } = useApplicationEvaluationsQuery(applicationId, { refetchOnMountOrArgChange: true });
  const [chosen, setChosen] = useState<string | null>(null);

  if (error) return <Alert severity="error" sx={{ mt: 2 }}>{errorMessage(error, t)}</Alert>;
  if (!currentData) return <LinearProgress aria-label={t('common.loading')} sx={{ mt: 2 }} />;

  const { stages } = currentData;
  const stage = stages.find((s) => s.stageId === chosen) ?? stages.find((s) => s.current) ?? stages[0];
  if (!stage) {
    return (
      <Typography variant="body2" color="text.secondary" sx={{ mt: 2 }}>
        {t('evaluations.none')}
      </Typography>
    );
  }

  return (
    <Box sx={{ mt: 2, display: 'grid', gap: 2.5 }}>
      <TextField select label={t('evaluations.stage')} value={stage.stageId} onChange={(e) => setChosen(e.target.value)}>
        {stages.map((item) => {
          const count = item.evaluators.filter((e) => e.submitted).length;
          return (
            <MenuItem key={item.stageId} value={item.stageId} sx={{ whiteSpace: 'normal' }}>
              <bdi>{item.stageName}</bdi>
              <Typography component="span" variant="body2" color="text.secondary" sx={{ marginInlineStart: 1.5 }}>
                {[item.current && t('evaluations.current'), count > 0 && t('evaluations.count', { count })]
                  .filter(Boolean)
                  .join(comma(i18n.language))}
              </Typography>
            </MenuItem>
          );
        })}
      </TextField>
      <StageView
        key={stage.stageId}
        applicationId={applicationId}
        candidateName={`${currentData.firstName} ${currentData.lastName}`}
        stage={stage}
        canWrite={canWrite}
      />
    </Box>
  );
}
