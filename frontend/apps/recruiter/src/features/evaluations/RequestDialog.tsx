import Alert from '@mui/material/Alert';
import Box from '@mui/material/Box';
import Button from '@mui/material/Button';
import Checkbox from '@mui/material/Checkbox';
import Dialog from '@mui/material/Dialog';
import DialogActions from '@mui/material/DialogActions';
import DialogContent from '@mui/material/DialogContent';
import DialogTitle from '@mui/material/DialogTitle';
import FormControlLabel from '@mui/material/FormControlLabel';
import LinearProgress from '@mui/material/LinearProgress';
import Typography from '@mui/material/Typography';
import { useId, useState } from 'react';
import { useTranslation } from 'react-i18next';
import { useRequestEvaluationsMutation, useUsersQuery } from '../../api/api';
import { errorMessage } from '../../api/errors';
import type { StageEvaluations } from '../../api/types';
import { useToast } from '../../ui/Toast';

const MAX = 10;

export function RequestDialog({
  applicationId,
  candidateName,
  stage,
  onClose,
}: {
  applicationId: string;
  candidateName: string;
  stage: StageEvaluations;
  onClose: () => void;
}) {
  const { t } = useTranslation();
  const titleId = useId();
  const toast = useToast();
  const { data: users } = useUsersQuery();
  const [chosen, setChosen] = useState<string[]>([]);
  const [request, { isLoading, error }] = useRequestEvaluationsMutation();
  const known = new Map(stage.evaluators.map((e) => [e.userId, e]));

  const send = async () => {
    const result = await request({ applicationId, stageId: stage.stageId, userIds: chosen });
    if (result.error) return;
    toast(t('evaluations.requestDialog.sent'));
    onClose();
  };

  return (
    <Dialog open onClose={onClose} aria-labelledby={titleId} maxWidth="xs" fullWidth>
      <DialogTitle id={titleId}>{t('evaluations.request')}</DialogTitle>
      <DialogContent>
        <Typography color="text.secondary" sx={{ mb: 2 }}>
          {t('evaluations.requestDialog.text', { name: candidateName, stage: stage.stageName })}
        </Typography>
        {!users && <LinearProgress aria-label={t('common.loading')} />}
        <Box sx={{ display: 'grid', gap: 0.5 }}>
          {users
            ?.filter((u) => u.active && u.role !== 'SERVICE_ADMIN')
            .map((user) => {
              const state = known.get(user.id);
              const checked = chosen.includes(user.id);
              return (
                <FormControlLabel
                  key={user.id}
                  disabled={state?.submitted || (!checked && chosen.length >= MAX)}
                  sx={{ alignItems: 'flex-start', m: 0 }}
                  control={
                    <Checkbox
                      size="small"
                      checked={checked}
                      onChange={() =>
                        setChosen((ids) => (checked ? ids.filter((id) => id !== user.id) : [...ids, user.id]))
                      }
                    />
                  }
                  label={
                    <Box sx={{ py: 0.75 }}>
                      <Typography variant="body2">
                        <bdi>{user.fullName}</bdi>
                      </Typography>
                      <Typography variant="body2" color="text.secondary">
                        {state?.submitted
                          ? t('evaluations.requestDialog.alreadySubmitted')
                          : state?.requested
                            ? t('evaluations.requestDialog.remind')
                            : t(`roles.${user.role}`)}
                      </Typography>
                    </Box>
                  }
                />
              );
            })}
        </Box>
        {chosen.length >= MAX && (
          <Typography variant="body2" color="text.secondary">
            {t('evaluations.requestDialog.max')}
          </Typography>
        )}
        {error !== undefined && <Alert severity="error">{errorMessage(error, t)}</Alert>}
      </DialogContent>
      <DialogActions sx={{ px: 3, pb: 2 }}>
        <Button color="secondary" onClick={onClose}>
          {t('common.cancel')}
        </Button>
        <Button variant="contained" loading={isLoading} disabled={!chosen.length} onClick={() => void send()}>
          {t('evaluations.requestDialog.send')}
        </Button>
      </DialogActions>
    </Dialog>
  );
}
