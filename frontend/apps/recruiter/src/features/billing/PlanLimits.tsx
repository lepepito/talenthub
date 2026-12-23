import Box from '@mui/material/Box';
import Typography from '@mui/material/Typography';
import { useTranslation } from 'react-i18next';
import type { Plan } from '../../api/types';
import { formatNumber } from '../../i18n/format';

export function PlanLimits({ plan }: { plan: Plan }) {
  const { t, i18n } = useTranslation();
  // « count » choisit la forme du pluriel ; « n » est le nombre écrit.
  const counted = (count: number) => ({ count, n: formatNumber(count, i18n.language) });
  const limits = [
    plan.maxActiveOffers === null
      ? t('billing.limit.offersUnlimited')
      : t('billing.limit.offers', counted(plan.maxActiveOffers)),
    plan.maxUsers === null ? t('billing.limit.usersUnlimited') : t('billing.limit.users', counted(plan.maxUsers)),
    plan.maxMonthlyApplications === null
      ? t('billing.limit.applicationsUnlimited')
      : t('billing.limit.applications', counted(plan.maxMonthlyApplications)),
  ];
  return (
    <Box component="ul" sx={{ m: 0, pl: 2.25, display: 'grid', gap: 0.5 }}>
      {limits.map((limit) => (
        <Typography component="li" variant="body2" key={limit}>
          {limit}
        </Typography>
      ))}
    </Box>
  );
}
