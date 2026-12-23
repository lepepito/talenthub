import CheckCircleOutlined from '@mui/icons-material/CheckCircleOutlined';
import ErrorOutlineRounded from '@mui/icons-material/ErrorOutlineRounded';
import Box from '@mui/material/Box';
import Typography from '@mui/material/Typography';
import type { ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import type { DashboardKpis } from '../../api/types';
import { formatDelta, formatMoney, formatNumber, formatPercent } from '../../i18n/format';
import { Highlight } from '../../ui/Highlight';
import { percent, TARGET_DAYS, TARGET_TOP_THIRD } from './period';

/**
 * Le délai d'embauche est le chiffre qui compte : il occupe la grande case. Les autres tiennent
 * dans des cases égales, séparées par des filets.
 */
export function Kpis({ kpis, previous, costs }: { kpis: DashboardKpis; previous: DashboardKpis; costs: boolean }) {
  const { t, i18n } = useTranslation();
  const language = i18n.language;
  const number = (value: number | null) => (value == null ? '—' : formatNumber(value, language));
  const days = (value: number | null) => (value == null ? '—' : t('dashboard.daysShort', { value: number(value) }));
  const topThird = percent(kpis.topThirdHits, kpis.topThirdTotal);
  // Rien à comparer quand la période précédente est vide : un « +145 » n'apprendrait rien.
  const before = previous.received > 0 || previous.hired > 0 ? previous : null;

  return (
    <Box
      component="dl"
      sx={{
        m: 0,
        display: 'grid',
        gap: '1px',
        bgcolor: 'divider',
        border: 1,
        borderColor: 'divider',
        borderRadius: 1,
        overflow: 'hidden',
        gridTemplateColumns: { xs: '1fr 1fr', md: 'minmax(260px, 1.5fr) repeat(3, minmax(0, 1fr))' },
      }}
    >
      <Hero kpis={kpis} previous={before} showFromApplication={costs} />
      <Tile
        label={t('dashboard.kpis.received')}
        value={number(kpis.received)}
        delta={<Delta current={kpis.received} previous={before?.received ?? null} />}
      />
      <Tile
        label={t('dashboard.kpis.hired')}
        value={number(kpis.hired)}
        delta={<Delta current={kpis.hired} previous={before?.hired ?? null} />}
      />
      <Tile
        label={t('dashboard.kpis.topThird')}
        value={topThird == null ? '—' : formatPercent(topThird / 100, i18n.language)}
        note={
          topThird == null
            ? t('dashboard.kpis.topThirdNone')
            : t('dashboard.kpis.topThirdHint', {
                hits: kpis.topThirdHits,
                total: kpis.topThirdTotal,
                target: TARGET_TOP_THIRD,
              })
        }
      />
      <Tile
        label={t('dashboard.kpis.firstResponse')}
        value={days(kpis.firstResponseDays)}
        delta={<Delta current={kpis.firstResponseDays} previous={before?.firstResponseDays ?? null} lowerIsBetter />}
        note={t('dashboard.kpis.firstResponseHint')}
      />
      <Tile
        label={t('dashboard.kpis.unanswered')}
        value={number(kpis.unanswered)}
        note={t('dashboard.kpis.unansweredHint')}
      />
      {costs ? (
        <Tile
          label={t('dashboard.kpis.costPerHire')}
          value={kpis.costPerHire == null ? '—' : formatMoney(kpis.costPerHire, 'MAD', language)}
          delta={
            <Delta current={kpis.costPerHire} previous={before?.costPerHire ?? null} lowerIsBetter currency="MAD" />
          }
          note={t('dashboard.kpis.cost', { amount: formatMoney(kpis.cost ?? 0, 'MAD', language) })}
        />
      ) : (
        <Tile
          label={t('dashboard.kpis.fromApplication')}
          value={days(kpis.daysFromApplication)}
          delta={
            <Delta current={kpis.daysFromApplication} previous={before?.daysFromApplication ?? null} lowerIsBetter />
          }
          note={t('dashboard.kpis.fromApplicationHint')}
        />
      )}
    </Box>
  );
}

function Hero({
  kpis,
  previous,
  showFromApplication,
}: {
  kpis: DashboardKpis;
  previous: DashboardKpis | null;
  showFromApplication: boolean;
}) {
  const { t, i18n } = useTranslation();
  const value = kpis.daysToHire;
  const over = value == null ? 0 : Math.round((value - TARGET_DAYS) * 10) / 10;

  return (
    <Box
      sx={{ bgcolor: 'background.paper', p: 2.5, gridColumn: { xs: '1 / -1', md: 'auto' }, gridRow: { md: 'span 2' } }}
    >
      <Typography component="dt" variant="h3">
        {t('dashboard.hero.title')}
      </Typography>
      <Box component="dd" sx={{ m: 0 }}>
        <Typography variant="body2" color="textSecondary">
          {t('dashboard.hero.hint')}
        </Typography>
        {value == null ? (
          <Typography sx={{ mt: 3 }}>{t('dashboard.hero.none')}</Typography>
        ) : (
          <>
            <Box sx={{ display: 'flex', alignItems: 'baseline', gap: 1, mt: 2, mb: 1 }}>
              <Typography component="span" sx={{ fontSize: '3.5rem', fontWeight: 800, lineHeight: 1 }}>
                <Highlight delay={150}>{formatNumber(value, i18n.language)}</Highlight>
              </Typography>
              <Typography component="span" variant="h2" color="textSecondary">
                {t('dashboard.hero.unit', { count: value })}
              </Typography>
            </Box>
            <Delta current={value} previous={previous?.daysToHire ?? null} lowerIsBetter />
            <Box sx={{ display: 'flex', gap: 0.75, alignItems: 'flex-start', mt: 1.5 }}>
              {over <= 0 ? (
                <CheckCircleOutlined fontSize="small" color="success" />
              ) : (
                <ErrorOutlineRounded fontSize="small" color="warning" />
              )}
              <Typography variant="body2">
                {over <= 0
                  ? t('dashboard.hero.reached', { days: TARGET_DAYS })
                  : t('dashboard.hero.over', { value: formatNumber(over, i18n.language), days: TARGET_DAYS })}
              </Typography>
            </Box>
            {showFromApplication && kpis.daysFromApplication != null && (
              <Typography variant="body2" color="textSecondary" sx={{ mt: 1 }}>
                {t('dashboard.hero.fromApplication', {
                  value: formatNumber(kpis.daysFromApplication, i18n.language),
                })}
              </Typography>
            )}
          </>
        )}
      </Box>
    </Box>
  );
}

function Tile({ label, value, delta, note }: { label: string; value: string; delta?: ReactNode; note?: string }) {
  return (
    <Box sx={{ bgcolor: 'background.paper', p: 2, display: 'grid', alignContent: 'start', gap: 0.5 }}>
      <Typography component="dt" variant="body2" sx={{ fontWeight: 650 }}>
        {label}
      </Typography>
      <Box component="dd" sx={{ m: 0 }}>
        <Typography component="p" sx={{ fontSize: '1.75rem', fontWeight: 750, lineHeight: 1.25 }}>
          {value}
        </Typography>
        {delta}
        {note && (
          <Typography variant="body2" color="textSecondary">
            {note}
          </Typography>
        )}
      </Box>
    </Box>
  );
}

function Delta({
  current,
  previous,
  lowerIsBetter,
  currency,
}: {
  current: number | null;
  previous: number | null;
  lowerIsBetter?: boolean;
  currency?: string;
}) {
  const { t, i18n } = useTranslation();
  if (current == null || previous == null) return null;
  const difference = Math.round((current - previous) * 10) / 10;
  if (difference === 0) {
    return (
      <Typography variant="body2" color="textSecondary">
        {t('dashboard.deltaSame')}
      </Typography>
    );
  }
  const better = lowerIsBetter ? difference < 0 : difference > 0;
  return (
    <Typography variant="body2" color={better ? 'success' : 'error'}>
      {t('dashboard.delta', { value: formatDelta(difference, i18n.language, currency) })}
    </Typography>
  );
}
