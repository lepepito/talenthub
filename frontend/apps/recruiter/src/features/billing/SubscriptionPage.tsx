import Alert from '@mui/material/Alert';
import Box from '@mui/material/Box';
import Button from '@mui/material/Button';
import LinearProgress from '@mui/material/LinearProgress';
import Paper from '@mui/material/Paper';
import TextField from '@mui/material/TextField';
import Typography from '@mui/material/Typography';
import { useState, type FormEvent } from 'react';
import { useTranslation } from 'react-i18next';
import { Link } from 'react-router';
import {
  useChoosePlanMutation,
  useInvoicesQuery,
  useSaveBillingDetailsMutation,
  useSubscriptionQuery,
} from '../../api/api';
import { errorMessage } from '../../api/errors';
import type { BillingDetails, Plan, SubscriptionOverview } from '../../api/types';
import { ConfirmDialog } from '../../ui/ConfirmDialog';
import { Highlight } from '../../ui/Highlight';
import { PageHeader } from '../../ui/PageHeader';
import { Section } from '../../ui/Section';
import { useToast } from '../../ui/Toast';
import { formatPrice } from './format';
import { InvoiceTable } from './InvoiceTable';
import { PlanLimits } from './PlanLimits';
import { StatusDot, SubscriptionNote } from './SubscriptionStatusLine';
import { UsageBars } from './UsageBars';

export function SubscriptionPage() {
  const { t, i18n } = useTranslation();
  const { data, isLoading, error } = useSubscriptionQuery();
  const { data: invoices } = useInvoicesQuery();

  return (
    <>
      <PageHeader title={t('billing.title')} description={t('billing.intro')} />
      {isLoading && <LinearProgress aria-label={t('common.loading')} />}
      {error && <Alert severity="error">{errorMessage(error, t)}</Alert>}
      {data && (
        <Box sx={{ maxWidth: 920 }}>
          <Paper variant="outlined" sx={{ p: { xs: 2, sm: 3 }, mb: 3, display: 'grid', gap: 1 }}>
            <Box sx={{ display: 'flex', flexWrap: 'wrap', alignItems: 'baseline', columnGap: 2, rowGap: 0.5 }}>
              <Typography variant="h2">{data.plan.name}</Typography>
              <Typography color="textSecondary">
                {t('billing.perMonth', { price: formatPrice(data.plan.monthlyPrice, i18n.language) })}
              </Typography>
              <Box sx={{ marginInlineStart: 'auto', fontWeight: 650 }}>
                <StatusDot status={data.subscription.status} />
              </Box>
            </Box>
            <SubscriptionNote subscription={data.subscription} />
          </Paper>

          <Section title={t('billing.usage')}>
            <UsageBars usage={data.usage} plan={data.plan} />
          </Section>
          <Section title={t('billing.plans')} hint={t('billing.plansHint')}>
            <Plans overview={data} />
          </Section>
          <Section title={t('billing.invoices')}>
            <InvoiceTable
              invoices={invoices ?? []}
              actions={(invoice) => (
                <Button
                  size="small"
                  component={Link}
                  to={`/abonnement/factures/${invoice.id}`}
                  aria-label={t('billing.openInvoice', { number: invoice.number })}
                >
                  {t('billing.open')}
                </Button>
              )}
            />
          </Section>
          <Section title={t('billing.details')} hint={t('billing.detailsHint')}>
            <BillingForm overview={data} />
          </Section>
        </Box>
      )}
    </>
  );
}

function Plans({ overview }: { overview: SubscriptionOverview }) {
  const { t, i18n } = useTranslation();
  const toast = useToast();
  const [choosePlan, { isLoading }] = useChoosePlanMutation();
  const [choosing, setChoosing] = useState<Plan | null>(null);
  const { status, planCode } = overview.subscription;
  const price = (plan: Plan) => formatPrice(plan.monthlyPrice, i18n.language);

  const confirm = async (plan: Plan) => {
    const result = await choosePlan(plan.code);
    toast(result.error ? errorMessage(result.error, t) : t('billing.chosen', { plan: plan.name }));
  };

  return (
    <Box sx={{ display: 'grid', gap: 2, gridTemplateColumns: { sm: 'repeat(auto-fit, minmax(230px, 1fr))' } }}>
      {overview.plans.map((plan) => {
        const current = plan.code === planCode;
        // Pendant l'essai, le forfait en cours doit aussi pouvoir être choisi : c'est ce qui l'active.
        const choosable = status !== 'SUSPENDED' && plan.active && (status === 'TRIAL' || !current);
        return (
          <Paper
            key={plan.code}
            variant="outlined"
            sx={{
              p: 2.5,
              display: 'flex',
              flexDirection: 'column',
              gap: 1.5,
              borderColor: current ? 'primary.main' : 'divider',
              borderWidth: current ? 2 : 1,
            }}
          >
            <Typography variant="h3">{current ? <Highlight>{plan.name}</Highlight> : plan.name}</Typography>
            <Box>
              <Typography component="p" sx={{ fontSize: '1.75rem', fontWeight: 800, lineHeight: 1.2 }}>
                {price(plan)}
              </Typography>
              <Typography variant="body2" color="textSecondary">
                {t('billing.monthly')}
              </Typography>
            </Box>
            <PlanLimits plan={plan} />
            <Box sx={{ mt: 'auto' }}>
              {current && (
                <Typography variant="body2" sx={{ fontWeight: 700, mb: choosable ? 1 : 0 }}>
                  {t('billing.current')}
                </Typography>
              )}
              {choosable && (
                <Button
                  fullWidth
                  variant={status === 'TRIAL' && current ? 'contained' : 'outlined'}
                  disabled={isLoading}
                  onClick={() => setChoosing(plan)}
                >
                  {t('billing.choose', { plan: plan.name })}
                </Button>
              )}
            </Box>
          </Paper>
        );
      })}
      {choosing && (
        <ConfirmDialog
          title={t('billing.confirmTitle', { plan: choosing.name })}
          text={t(status === 'TRIAL' ? 'billing.confirmTrial' : 'billing.confirmActive', { price: price(choosing) })}
          action={t('billing.choose', { plan: choosing.name })}
          onConfirm={() => void confirm(choosing)}
          onClose={() => setChoosing(null)}
        />
      )}
    </Box>
  );
}

function BillingForm({ overview }: { overview: SubscriptionOverview }) {
  const { t } = useTranslation();
  const toast = useToast();
  const [save, { isLoading, error }] = useSaveBillingDetailsMutation();
  const { billingName, billingAddress, billingTaxId } = overview.subscription;
  const [form, setForm] = useState<BillingDetails>({
    name: billingName ?? '',
    address: billingAddress ?? '',
    taxId: billingTaxId ?? '',
  });
  const set = (field: keyof BillingDetails) => (e: { target: { value: string } }) =>
    setForm((f) => ({ ...f, [field]: e.target.value }));

  const submit = async (event: FormEvent) => {
    event.preventDefault();
    const result = await save(form);
    if (!result.error) toast(t('billing.saved'));
  };

  return (
    <Box component="form" onSubmit={(e: FormEvent) => void submit(e)} sx={{ display: 'grid', gap: 2, maxWidth: 560 }}>
      {error && <Alert severity="error">{errorMessage(error, t)}</Alert>}
      <TextField label={t('billing.name')} value={form.name} onChange={set('name')} slotProps={{ htmlInput: { maxLength: 160 } }} />
      <TextField
        label={t('billing.address')}
        value={form.address}
        onChange={set('address')}
        multiline
        minRows={2}
        slotProps={{ htmlInput: { maxLength: 500 } }}
      />
      <TextField
        label={t('billing.taxId')}
        value={form.taxId}
        onChange={set('taxId')}
        slotProps={{ htmlInput: { maxLength: 40, dir: 'ltr' } }}
      />
      <Box>
        <Button type="submit" variant="contained" disabled={isLoading}>
          {t('billing.save')}
        </Button>
      </Box>
    </Box>
  );
}
