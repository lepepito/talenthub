import Alert from '@mui/material/Alert';
import Box from '@mui/material/Box';
import LinearProgress from '@mui/material/LinearProgress';
import Typography from '@mui/material/Typography';
import { useTranslation } from 'react-i18next';
import { api, useApplicationInterviewsQuery } from '../../api/api';
import { errorMessage } from '../../api/errors';
import { InterviewCard } from './InterviewCard';
import { refreshWhileWriting } from './refresh';

/** Les entretiens d'une candidature, les annulés à la fin. */
export function ApplicationInterviews({ applicationId, canWrite }: { applicationId: string; canWrite: boolean }) {
  const { t } = useTranslation();
  const known = api.endpoints.applicationInterviews.useQueryState(applicationId);
  const { currentData: interviews, error } = useApplicationInterviewsQuery(applicationId, {
    pollingInterval: refreshWhileWriting(known.data),
  });
  if (error) return <Alert severity="error" sx={{ mt: 2 }}>{errorMessage(error, t)}</Alert>;
  if (!interviews) return <LinearProgress aria-label={t('common.loading')} sx={{ mt: 2 }} />;
  const ordered = [...interviews].sort((a, b) => Number(a.status === 'CANCELLED') - Number(b.status === 'CANCELLED'));
  return (
    <Box sx={{ display: 'grid', gap: 2, mt: 2 }}>
      {!ordered.length && (
        <Typography variant="body2" color="text.secondary">
          {t('interviews.none')}
        </Typography>
      )}
      {ordered.map((interview) => (
        <InterviewCard key={interview.id} interview={interview} canWrite={canWrite} />
      ))}
    </Box>
  );
}
