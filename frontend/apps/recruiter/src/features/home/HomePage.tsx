import CheckCircleRounded from '@mui/icons-material/CheckCircleRounded';
import RadioButtonUncheckedRounded from '@mui/icons-material/RadioButtonUncheckedRounded';
import Box from '@mui/material/Box';
import Button from '@mui/material/Button';
import Typography from '@mui/material/Typography';
import { useTranslation } from 'react-i18next';
import { Link } from 'react-router';
import { useOffersQuery, useUsersQuery } from '../../api/api';
import { useAppSelector } from '../../app/store';
import { PageHeader } from '../../ui/PageHeader';
import { BillingAlert } from '../billing/BillingAlert';
import { ApprovalsBlock, GradingBlock, MentionsBlock, RemindersBlock, VotesBlock } from './Followups';

export function HomePage() {
  const { t } = useTranslation();
  const user = useAppSelector((s) => s.auth.user);
  const company = useAppSelector((s) => s.auth.company);
  const support = useAppSelector((s) => Boolean(s.auth.support));
  const { data: users = [] } = useUsersQuery();
  const isAdmin = user?.role === 'COMPANY_ADMIN';
  const canWrite = user?.role !== 'HIRING_MANAGER';
  const { data: published } = useOffersQuery({ page: 0, size: 1, status: 'PUBLISHED' });
  const firstName = user?.fullName.split(' ')[0] ?? '';

  const steps = [
    { key: 'team' as const, to: '/equipe', done: users.length > 1, visible: isAdmin },
    { key: 'company' as const, to: '/entreprise', done: Boolean(company?.careerIntro), visible: isAdmin },
    { key: 'offer' as const, to: '/offres/nouvelle', done: (published?.totalElements ?? 0) > 0, visible: canWrite },
  ].filter((step) => step.visible);

  return (
    <>
      <PageHeader
        title={support ? (company?.name ?? '') : t('home.greeting', { name: firstName })}
        description={support ? t('home.supportIntro') : isAdmin ? t('home.intro') : undefined}
      />
      {isAdmin && <BillingAlert />}
      <ApprovalsBlock />
      <VotesBlock />
      <GradingBlock />
      <MentionsBlock />
      <RemindersBlock />
      {steps.length > 0 && (
        <Box component="ul" sx={{ listStyle: 'none', m: 0, p: 0, maxWidth: 760, borderTop: 1, borderColor: 'divider' }}>
          {steps.map((step) => (
            <Box
              component="li"
              key={step.key}
              sx={{
                display: 'flex',
                flexWrap: 'wrap',
                alignItems: 'center',
                gap: 2,
                py: 2.5,
                borderBottom: 1,
                borderColor: 'divider',
              }}
            >
              {step.done ? (
                <CheckCircleRounded color="success" titleAccess={t('home.done')} />
              ) : (
                <RadioButtonUncheckedRounded sx={{ color: 'text.secondary' }} />
              )}
              <Box sx={{ flex: '1 1 260px' }}>
                <Typography variant="h3" component="h2">
                  {t(`home.${step.key}.title`)}
                </Typography>
                <Typography color="textSecondary" variant="body2">
                  {t(`home.${step.key}.text`)}
                </Typography>
              </Box>
              {!support && (
                <Button component={Link} to={step.to} variant={step.done ? 'text' : 'contained'}>
                  {t(`home.${step.key}.action`)}
                </Button>
              )}
            </Box>
          ))}
        </Box>
      )}
    </>
  );
}
