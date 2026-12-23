import Alert from '@mui/material/Alert';
import Box from '@mui/material/Box';
import Button from '@mui/material/Button';
import LinearProgress from '@mui/material/LinearProgress';
import Typography from '@mui/material/Typography';
import { useTranslation } from 'react-i18next';
import { Link } from 'react-router';
import { api, useInterviewsQuery } from '../../api/api';
import { errorMessage } from '../../api/errors';
import type { Interview } from '../../api/types';
import { useAppSelector } from '../../app/store';
import { PageHeader } from '../../ui/PageHeader';
import { InterviewCard } from './InterviewCard';
import { refreshWhileWriting } from './refresh';

const start = (interview: Interview) =>
  interview.startsAt ?? interview.slots.find((slot) => slot.status === 'OFFERED')?.start ?? interview.createdAt;

/** Tous les entretiens en cours : ceux qui demandent une décision d'abord. */
export function InterviewsPage() {
  const { t } = useTranslation();
  const canWrite = useAppSelector((s) => s.auth.user?.role !== 'HIRING_MANAGER');
  const known = api.endpoints.interviews.useQueryState(undefined);
  const { data: interviews, error } = useInterviewsQuery(undefined, {
    refetchOnMountOrArgChange: true,
    pollingInterval: refreshWhileWriting(known.data),
  });

  const sorted = [...(interviews ?? [])].sort((a, b) => start(a).localeCompare(start(b)));
  const groups = [
    { key: 'attention', items: sorted.filter((i) => i.attention) },
    { key: 'confirmed', items: sorted.filter((i) => !i.attention && i.status === 'CONFIRMED') },
    { key: 'proposed', items: sorted.filter((i) => !i.attention && i.status === 'PROPOSED') },
  ].filter((group) => group.items.length);

  return (
    <Box sx={{ maxWidth: 820 }}>
      <PageHeader
        title={t('interviews.page.title')}
        description={t('interviews.page.intro')}
        actions={
          <Button component={Link} to="/agenda" variant="outlined" color="secondary">
            {t('nav.agenda')}
          </Button>
        }
      />
      {error && <Alert severity="error">{errorMessage(error, t)}</Alert>}
      {!interviews && !error && <LinearProgress aria-label={t('common.loading')} />}
      {interviews && !interviews.length && (
        <Box sx={{ borderTop: 1, borderColor: 'divider', py: 4 }}>
          <Typography variant="h2">{t('interviews.page.emptyTitle')}</Typography>
          <Typography color="text.secondary" sx={{ mt: 0.5, mb: 2 }}>
            {t('interviews.page.emptyText')}
          </Typography>
          <Button component={Link} to="/offres" variant="contained">
            {t('interviews.page.toOffers')}
          </Button>
        </Box>
      )}
      {groups.map((group) => (
        <Box component="section" key={group.key} sx={{ mb: 4 }}>
          <Typography variant="h2" sx={{ mb: 1.5 }}>
            {t(`interviews.page.groups.${group.key}`)}
          </Typography>
          <Box sx={{ display: 'grid', gap: 1.5 }}>
            {group.items.map((interview) => (
              <InterviewCard key={interview.id} interview={interview} canWrite={canWrite} showCandidate />
            ))}
          </Box>
        </Box>
      ))}
    </Box>
  );
}
