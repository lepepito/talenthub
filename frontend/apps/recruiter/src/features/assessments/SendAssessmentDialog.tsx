import Alert from '@mui/material/Alert';
import MenuItem from '@mui/material/MenuItem';
import TextField from '@mui/material/TextField';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { Link } from 'react-router';
import { useAssessmentsQuery, useSendAssessmentMutation } from '../../api/api';
import { comma } from '../../i18n/format';
import { FormDialog } from '../../ui/FormDialog';
import { useToast } from '../../ui/Toast';

const EXTRA_TIME = [0, 25, 50, 100];

export function SendAssessmentDialog({ applicationId, onClose }: { applicationId: string; onClose: () => void }) {
  const { t, i18n } = useTranslation();
  const toast = useToast();
  const { data: assessments } = useAssessmentsQuery();
  const [send, { isLoading, error }] = useSendAssessmentMutation();
  const [chosen, setChosen] = useState('');
  const [days, setDays] = useState('7');
  const [extra, setExtra] = useState(0);
  const validDays = /^\d+$/.test(days) && +days >= 1 && +days <= 30;

  const submit = async () => {
    const result = await send({ applicationId, assessmentId: chosen, validDays: +days, extraTimePercent: extra });
    if (!result.error) {
      toast(t('assessments.send.sent'));
      onClose();
    }
  };

  return (
    <FormDialog
      title={t('assessments.panel.send')}
      action={t('assessments.send.action')}
      loading={isLoading}
      disabled={!chosen || !validDays}
      error={error}
      onSubmit={() => void submit()}
      onClose={onClose}
    >
      {assessments?.length === 0 ? (
        <Alert severity="info">
          {t('assessments.send.noTests')} <Link to="/modeles?type=tests">{t('assessments.send.openLibrary')}</Link>
        </Alert>
      ) : (
        <>
          <TextField select label={t('assessments.send.test')} value={chosen} onChange={(e) => setChosen(e.target.value)}>
            {(assessments ?? []).map((assessment) => (
              <MenuItem key={assessment.id} value={assessment.id} sx={{ display: 'block', whiteSpace: 'normal' }}>
                <bdi>{assessment.title}</bdi>
                <span style={{ color: 'var(--muted, #585e72)' }}>
                  {comma(i18n.language)}
                  {t('assessments.minutes', { count: assessment.durationMinutes })}
                </span>
              </MenuItem>
            ))}
          </TextField>
          <TextField
            label={t('assessments.send.validDays')}
            value={days}
            error={!validDays}
            onChange={(e) => setDays(e.target.value.replace(/\D/g, '').slice(0, 2))}
            slotProps={{ htmlInput: { inputMode: 'numeric', dir: 'ltr' } }}
          />
          <TextField
            select
            label={t('assessments.send.extraTime')}
            helperText={t('assessments.send.extraTimeHint')}
            value={extra}
            onChange={(e) => setExtra(Number(e.target.value))}
          >
            {EXTRA_TIME.map((percent) => (
              <MenuItem key={percent} value={percent}>
                {percent === 0 ? t('assessments.send.none') : t('assessments.send.percent', { percent })}
              </MenuItem>
            ))}
          </TextField>
        </>
      )}
    </FormDialog>
  );
}
