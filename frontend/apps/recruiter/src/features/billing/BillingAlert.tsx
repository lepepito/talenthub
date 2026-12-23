import Alert from '@mui/material/Alert';
import Button from '@mui/material/Button';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { Link } from 'react-router';
import { useSubscriptionQuery } from '../../api/api';
import { formatDate } from '../../i18n/format';

const SOON = 7 * 24 * 3600 * 1000;

/** Sur l'accueil de l'administrateur : ce qui va bientôt bloquer, avec le chemin pour y remédier. */
export function BillingAlert() {
  const { t, i18n } = useTranslation();
  const { data } = useSubscriptionQuery();
  const [now] = useState(() => Date.now());
  if (!data) return null;
  const { subscription, plan, usage } = data;
  const reached = (used: number, limit: number | null) => limit !== null && used >= limit;

  let text: string | null = null;
  if (subscription.status === 'SUSPENDED') text = t('billing.suspended');
  else if (subscription.trialExpired) text = t('billing.trialEnded');
  else if (
    reached(usage.offers, plan.maxActiveOffers) ||
    reached(usage.users, plan.maxUsers) ||
    reached(usage.applications, plan.maxMonthlyApplications)
  )
    text = t('billing.homeLimit');
  else if (
    subscription.status === 'TRIAL' &&
    subscription.trialEndsOn &&
    new Date(subscription.trialEndsOn).getTime() - now < SOON
  )
    text = t('billing.trialEnds', { date: formatDate(subscription.trialEndsOn, i18n.language) });
  if (!text) return null;

  return (
    <Alert
      severity={subscription.status === 'SUSPENDED' ? 'error' : 'warning'}
      sx={{ mb: 3, maxWidth: 760, alignItems: 'center' }}
      action={
        <Button component={Link} to="/abonnement" color="inherit" size="small">
          {t('billing.see')}
        </Button>
      }
    >
      {text}
    </Alert>
  );
}
