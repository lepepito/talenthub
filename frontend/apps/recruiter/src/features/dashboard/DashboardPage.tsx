import Alert from '@mui/material/Alert';
import Box from '@mui/material/Box';
import LinearProgress from '@mui/material/LinearProgress';
import MenuItem from '@mui/material/MenuItem';
import Tab from '@mui/material/Tab';
import Tabs from '@mui/material/Tabs';
import TextField from '@mui/material/TextField';
import ToggleButton from '@mui/material/ToggleButton';
import ToggleButtonGroup from '@mui/material/ToggleButtonGroup';
import { useTranslation } from 'react-i18next';
import { useSearchParams } from 'react-router';
import { useDashboardQuery, useOffersQuery } from '../../api/api';
import { errorMessage } from '../../api/errors';
import { useAppSelector } from '../../app/store';
import { formatDate } from '../../i18n/format';
import { PageHeader } from '../../ui/PageHeader';
import { Section } from '../../ui/Section';
import { ActivityChart } from './ActivityChart';
import { EquityView } from './EquityView';
import { Expenses } from './Expenses';
import { Kpis } from './Kpis';
import { PERIODS, periodRange } from './period';
import { Funnel, SourceTable, StageTable, TeamTable } from './Tables';

export function DashboardPage() {
  const { t, i18n } = useTranslation();
  const manager = useAppSelector((s) => s.auth.user?.role === 'HIRING_MANAGER');
  const timeZone = useAppSelector((s) => s.auth.company?.timezone);
  // Les filtres vivent dans l'adresse : on peut partager la vue ou y revenir.
  const [params, setParams] = useSearchParams();
  const period = PERIODS.find((p) => p === params.get('periode')) ?? '90';
  const offerId = params.get('offre') ?? undefined;
  const admin = useAppSelector((s) => s.auth.user?.role === 'COMPANY_ADMIN');
  const equity = admin && params.get('vue') === 'equite';

  const { data: offers } = useOffersQuery({ page: 0, size: 100 });
  const { data, isFetching, error } = useDashboardQuery(
    { ...periodRange(period, timeZone), ...(offerId && { offerId }) },
    { refetchOnMountOrArgChange: true, skip: equity },
  );

  const update = (name: string, value: string) =>
    setParams(
      (current) => {
        if (value) current.set(name, value);
        else current.delete(name);
        return current;
      },
      { replace: true },
    );

  return (
    <Box sx={{ maxWidth: 1100 }}>
      <PageHeader
        title={t('dashboard.title')}
        description={
          data && !equity
            ? t(manager ? 'dashboard.introManager' : 'dashboard.intro', {
                from: formatDate(data.from, i18n.language),
                to: formatDate(data.to, i18n.language),
              })
            : undefined
        }
      />
      {admin && (
        <Tabs
          value={equity ? 'equity' : 'activity'}
          onChange={(_, value: string) => update('vue', value === 'equity' ? 'equite' : '')}
          aria-label={t('dashboard.views.label')}
          sx={{ mb: 3, borderBottom: 1, borderColor: 'divider' }}
        >
          <Tab value="activity" label={t('dashboard.views.activity')} />
          <Tab value="equity" label={t('dashboard.views.equity')} />
        </Tabs>
      )}
      {/* Une seule rangée de filtres, qui porte sur toute la page. */}
      <Box sx={{ display: 'flex', flexWrap: 'wrap', gap: 2, alignItems: 'center', mb: 2 }}>
        <ToggleButtonGroup
          exclusive
          size="small"
          value={period}
          // Le contrôle d'équité porte sur toutes les candidatures, pour ne pas découper de petits groupes.
          sx={{ display: equity ? 'none' : undefined, bgcolor: 'background.paper' }}
          onChange={(_, value: string | null) => value && update('periode', value === '90' ? '' : value)}
          aria-label={t('dashboard.period')}
        >
          {PERIODS.map((p) => (
            <ToggleButton key={p} value={p} sx={{ px: 2, textTransform: 'none' }}>
              {t(`dashboard.periods.${p}`)}
            </ToggleButton>
          ))}
        </ToggleButtonGroup>
        <TextField
          select
          label={t('dashboard.offer')}
          value={offers?.items.some((o) => o.id === offerId) ? offerId : ''}
          onChange={(e) => update('offre', e.target.value)}
          sx={{ width: { xs: '100%', sm: 320 } }}
          slotProps={{ select: { displayEmpty: true }, inputLabel: { shrink: true } }}
        >
          <MenuItem value="">{t('dashboard.allOffers')}</MenuItem>
          {offers?.items.map((offer) => (
            <MenuItem key={offer.id} value={offer.id}>
              <bdi>{offer.title}</bdi>
            </MenuItem>
          ))}
        </TextField>
      </Box>
      {equity ? (
        <EquityView offerId={offers?.items.some((o) => o.id === offerId) ? offerId : undefined} />
      ) : (
        <Box sx={{ height: 4, mb: 1 }}>{isFetching && <LinearProgress aria-label={t('common.loading')} />}</Box>
      )}
      {!equity && error && <Alert severity="error">{errorMessage(error, t)}</Alert>}

      {data && !error && !equity && (
        <Box sx={{ opacity: isFetching ? 0.6 : 1, transition: 'opacity 150ms' }}>
          <Box sx={{ mb: 3 }}>
            <Kpis kpis={data.kpis} previous={data.previous} costs={!manager} />
          </Box>
          <Section title={t('dashboard.funnel.title')} hint={t('dashboard.funnel.hint')}>
            <Funnel steps={data.funnel} />
          </Section>
          <Section title={t('dashboard.stages.title')} hint={t('dashboard.stages.hint')}>
            <StageTable stages={data.stages} />
          </Section>
          <Section title={t('dashboard.activity.title')}>
            <ActivityChart points={data.activity} bucket={data.bucket} />
          </Section>
          <Section title={t('dashboard.sources.title')} hint={t('dashboard.sources.hint')}>
            <SourceTable sources={data.sources} costs={!manager} />
          </Section>
          {data.recruiters && (
            <Section title={t('dashboard.team.title')} hint={t('dashboard.team.hint')}>
              <TeamTable members={data.recruiters} />
            </Section>
          )}
          {!manager && (
            <Section
              title={t('dashboard.expenses.title')}
              hint={t(offerId ? 'dashboard.expenses.offerHint' : 'dashboard.expenses.hint')}
            >
              <Expenses from={data.from} to={data.to} offerId={offerId} offers={offers?.items ?? []} />
            </Section>
          )}
        </Box>
      )}
    </Box>
  );
}
