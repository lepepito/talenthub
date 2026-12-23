import Box from '@mui/material/Box';
import Typography from '@mui/material/Typography';
import { useTranslation } from 'react-i18next';
import type { SubscriptionDetails } from '../../api/types';
import { formatDate } from '../../i18n/format';

const DOTS = { TRIAL: 'primary.main', ACTIVE: 'success.main', SUSPENDED: 'error.main' } as const;

/** Pastille et libellé de l'état d'un abonnement. */
export function StatusDot({ status }: { status: keyof typeof DOTS }) {
  const { t } = useTranslation();
  return (
    <Box component="span" sx={{ display: 'inline-flex', alignItems: 'center', gap: 1, whiteSpace: 'nowrap' }}>
      <Box component="span" aria-hidden sx={{ width: 8, height: 8, borderRadius: '50%', bgcolor: DOTS[status] }} />
      {t(`billing.status.${status}`)}
    </Box>
  );
}

/** Une phrase sur ce qui attend l'abonnement : fin d'essai, prochaine facture ou suspension. */
export function SubscriptionNote({ subscription }: { subscription: SubscriptionDetails }) {
  const { t, i18n } = useTranslation();
  const date = (value: string) => formatDate(value, i18n.language);
  let text: string | null = null;
  if (subscription.status === 'SUSPENDED') text = t('billing.suspended');
  else if (subscription.trialExpired) text = t('billing.trialEnded');
  else if (subscription.status === 'TRIAL' && subscription.trialEndsOn)
    text = t('billing.trialEnds', { date: date(subscription.trialEndsOn) });
  else if (subscription.nextInvoiceOn) text = t('billing.nextInvoice', { date: date(subscription.nextInvoiceOn) });

  return (
    <>
      {text && <Typography>{text}</Typography>}
      {subscription.status === 'SUSPENDED' && subscription.suspensionReason && (
        <Typography variant="body2" color="textSecondary">
          {t('billing.suspendedReason', { reason: subscription.suspensionReason })}
        </Typography>
      )}
    </>
  );
}
