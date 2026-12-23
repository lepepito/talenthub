import Box from '@mui/material/Box';
import LinearProgress from '@mui/material/LinearProgress';
import Typography from '@mui/material/Typography';
import { useTranslation } from 'react-i18next';
import type { Plan, Usage } from '../../api/types';
import { formatNumber } from '../../i18n/format';

const METRICS = [
  { key: 'offers', limit: 'maxActiveOffers' },
  { key: 'users', limit: 'maxUsers' },
  { key: 'applications', limit: 'maxMonthlyApplications' },
] as const;

/** Ce que l'entreprise utilise face aux limites de son forfait ; le texte dit aussi ce que montre la couleur. */
export function UsageBars({ usage, plan }: { usage: Usage; plan: Plan }) {
  const { t, i18n } = useTranslation();
  return (
    <Box component="ul" sx={{ listStyle: 'none', m: 0, p: 0, display: 'grid', gap: 2 }}>
      {METRICS.map(({ key, limit }) => {
        const used = usage[key];
        const max = plan[limit];
        const level = max === null ? 'ok' : used >= max ? 'reached' : used >= max * 0.8 ? 'near' : 'ok';
        const label = t(`billing.metric.${key}`);
        const value =
          max === null
            ? t('billing.unlimited', { used: formatNumber(used, i18n.language) })
            : t('billing.of', { used: formatNumber(used, i18n.language), limit: formatNumber(max, i18n.language) });
        return (
          <li key={key}>
            <Box sx={{ display: 'flex', flexWrap: 'wrap', justifyContent: 'space-between', columnGap: 2 }}>
              <Typography>{label}</Typography>
              <Typography sx={{ fontWeight: 700 }}>{value}</Typography>
            </Box>
            {max !== null && (
              <LinearProgress
                variant="determinate"
                value={Math.min(100, (used / max) * 100)}
                aria-label={label}
                aria-valuetext={value}
                color={level === 'reached' ? 'error' : level === 'near' ? 'warning' : 'primary'}
                sx={{ mt: 0.75, height: 8, borderRadius: 1, bgcolor: 'divider' }}
              />
            )}
            {level !== 'ok' && (
              <Typography
                variant="body2"
                sx={{ mt: 0.5, fontWeight: 650, color: level === 'reached' ? 'error.main' : 'warning.main' }}
              >
                {t(`billing.${level}`)}
              </Typography>
            )}
          </li>
        );
      })}
    </Box>
  );
}
