import MenuItem from '@mui/material/MenuItem';
import TextField from '@mui/material/TextField';
import Typography from '@mui/material/Typography';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { useNavigate } from 'react-router';
import {
  useAdjustSubscriptionMutation,
  useCancelInvoiceMutation,
  useOpenSupportMutation,
  useRecordPaymentMutation,
  useUpdatePlanMutation,
} from '../../api/api';
import type { Company, Invoice, Plan, SubscriptionOverview, SubscriptionStatus } from '../../api/types';
import { FormDialog } from '../../ui/FormDialog';
import { useToast } from '../../ui/Toast';

const STATUSES: SubscriptionStatus[] = ['TRIAL', 'ACTIVE', 'SUSPENDED'];

/** La date du jour chez la personne connectée, au format du champ « date ». */
const today = () => new Date().toLocaleDateString('en-CA');

export function AdjustDialog({
  company,
  overview,
  onClose,
}: {
  company: Company;
  overview: SubscriptionOverview;
  onClose: () => void;
}) {
  const { t } = useTranslation();
  const toast = useToast();
  const [adjust, { isLoading, error }] = useAdjustSubscriptionMutation();
  const { subscription, plans } = overview;
  const [planCode, setPlanCode] = useState(subscription.planCode);
  const [status, setStatus] = useState(subscription.status);
  const [trialEndsOn, setTrialEndsOn] = useState(subscription.trialEndsOn ?? '');
  const [reason, setReason] = useState('');

  // Seul ce qui change part au serveur ; prolonger l'essai renvoie aussi la date.
  const trialChanged = status === 'TRIAL' && (status !== subscription.status || trialEndsOn !== subscription.trialEndsOn);
  const statusChanged = status !== subscription.status || trialChanged;
  const changed = planCode !== subscription.planCode || statusChanged;

  const submit = async () => {
    const result = await adjust({
      companyId: company.id,
      reason,
      ...(planCode !== subscription.planCode && { planCode }),
      ...(statusChanged && { status }),
      ...(trialChanged && { trialEndsOn }),
    });
    if (!result.error) {
      toast(t('console.adjusted'));
      onClose();
    }
  };

  return (
    <FormDialog
      title={t('console.adjustTitle', { company: company.name })}
      action={t('console.adjust')}
      loading={isLoading}
      error={error}
      disabled={!changed || !reason.trim()}
      onSubmit={() => void submit()}
      onClose={onClose}
    >
      <TextField select label={t('console.plan')} value={planCode} onChange={(e) => setPlanCode(e.target.value)}>
        {plans.map((plan) => (
          <MenuItem key={plan.code} value={plan.code}>
            {plan.name}
          </MenuItem>
        ))}
      </TextField>
      <TextField
        select
        label={t('console.status')}
        value={status}
        onChange={(e) => setStatus(e.target.value as SubscriptionStatus)}
      >
        {STATUSES.map((s) => (
          <MenuItem key={s} value={s}>
            {t(`billing.status.${s}`)}
          </MenuItem>
        ))}
      </TextField>
      {status === 'TRIAL' && (
        <TextField
          type="date"
          label={t('console.trialEndsOn')}
          value={trialEndsOn}
          onChange={(e) => setTrialEndsOn(e.target.value)}
          slotProps={{ inputLabel: { shrink: true }, htmlInput: { min: today() } }}
        />
      )}
      <TextField
        label={t('console.reason')}
        helperText={t('console.reasonHint')}
        required
        value={reason}
        onChange={(e) => setReason(e.target.value)}
        slotProps={{ htmlInput: { maxLength: 500 } }}
      />
    </FormDialog>
  );
}

export function PaymentDialog({ companyId, invoice, onClose }: { companyId: string; invoice: Invoice; onClose: () => void }) {
  const { t } = useTranslation();
  const toast = useToast();
  const [record, { isLoading, error }] = useRecordPaymentMutation();
  const [paidOn, setPaidOn] = useState(today());
  const [reference, setReference] = useState('');

  const submit = async () => {
    const result = await record({ companyId, invoiceId: invoice.id, paidOn, reference });
    if (!result.error) {
      toast(t('console.paid'));
      onClose();
    }
  };

  return (
    <FormDialog
      title={t('console.markPaidTitle', { number: invoice.number })}
      action={t('console.markPaid')}
      loading={isLoading}
      error={error}
      disabled={!paidOn}
      onSubmit={() => void submit()}
      onClose={onClose}
    >
      <TextField
        type="date"
        label={t('console.paidOn')}
        value={paidOn}
        onChange={(e) => setPaidOn(e.target.value)}
        slotProps={{ inputLabel: { shrink: true }, htmlInput: { max: today() } }}
      />
      <TextField
        label={t('console.reference')}
        value={reference}
        onChange={(e) => setReference(e.target.value)}
        slotProps={{ htmlInput: { maxLength: 120, dir: 'ltr' } }}
      />
    </FormDialog>
  );
}

export function CancelDialog({ companyId, invoice, onClose }: { companyId: string; invoice: Invoice; onClose: () => void }) {
  const { t } = useTranslation();
  const toast = useToast();
  const [cancel, { isLoading, error }] = useCancelInvoiceMutation();
  const [reason, setReason] = useState('');

  const submit = async () => {
    const result = await cancel({ companyId, invoiceId: invoice.id, reason });
    if (!result.error) {
      toast(t('console.cancelled'));
      onClose();
    }
  };

  return (
    <FormDialog
      title={t('console.cancelTitle', { number: invoice.number })}
      action={t('console.cancelInvoice')}
      destructive
      loading={isLoading}
      error={error}
      disabled={!reason.trim()}
      onSubmit={() => void submit()}
      onClose={onClose}
    >
      <Typography>{t('console.cancelText')}</Typography>
      <TextField
        label={t('console.cancelReason')}
        required
        value={reason}
        onChange={(e) => setReason(e.target.value)}
        slotProps={{ htmlInput: { maxLength: 500 } }}
      />
    </FormDialog>
  );
}

export function SupportDialog({ company, onClose }: { company: Company; onClose: () => void }) {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const [open, { isLoading, error }] = useOpenSupportMutation();
  const [reason, setReason] = useState('');

  const submit = async () => {
    const result = await open({ companyId: company.id, reason });
    if (!result.error) void navigate('/');
  };

  return (
    <FormDialog
      title={t('console.supportTitle', { company: company.name })}
      action={t('console.supportOpen')}
      loading={isLoading}
      error={error}
      disabled={reason.trim().length < 10}
      onSubmit={() => void submit()}
      onClose={onClose}
    >
      <Typography>{t('console.supportText')}</Typography>
      <TextField
        label={t('console.supportReason')}
        helperText={t('console.supportReasonHint')}
        required
        autoFocus
        value={reason}
        onChange={(e) => setReason(e.target.value)}
        slotProps={{ htmlInput: { maxLength: 500 } }}
      />
    </FormDialog>
  );
}

export function PlanDialog({ plan, onClose }: { plan: Plan; onClose: () => void }) {
  const { t } = useTranslation();
  const toast = useToast();
  const [update, { isLoading, error }] = useUpdatePlanMutation();
  const limit = (value: number | null) => (value === null ? '' : String(value));
  const [form, setForm] = useState({
    name: plan.name,
    monthlyPrice: String(plan.monthlyPrice),
    maxActiveOffers: limit(plan.maxActiveOffers),
    maxUsers: limit(plan.maxUsers),
    maxMonthlyApplications: limit(plan.maxMonthlyApplications),
    active: plan.active ? 'yes' : 'no',
  });
  const set = (name: keyof typeof form) => (e: { target: { value: string } }) =>
    setForm((f) => ({ ...f, [name]: e.target.value }));
  const parse = (value: string) => (value.trim() === '' ? null : Number(value));

  const submit = async () => {
    const result = await update({
      code: plan.code,
      name: form.name,
      monthlyPrice: Number(form.monthlyPrice),
      maxActiveOffers: parse(form.maxActiveOffers),
      maxUsers: parse(form.maxUsers),
      maxMonthlyApplications: parse(form.maxMonthlyApplications),
      active: form.active === 'yes',
    });
    if (!result.error) {
      toast(t('console.planSaved'));
      onClose();
    }
  };

  const limits = [
    ['maxActiveOffers', 'console.maxOffers'],
    ['maxUsers', 'console.maxUsers'],
    ['maxMonthlyApplications', 'console.maxApplications'],
  ] as const;

  return (
    <FormDialog
      title={t('console.editTitle', { plan: plan.name })}
      action={t('billing.save')}
      loading={isLoading}
      error={error}
      disabled={!form.name.trim() || form.monthlyPrice.trim() === '' || Number(form.monthlyPrice) < 0}
      onSubmit={() => void submit()}
      onClose={onClose}
    >
      <TextField label={t('console.planName')} required value={form.name} onChange={set('name')} />
      <TextField
        label={t('console.priceInput')}
        type="number"
        required
        value={form.monthlyPrice}
        onChange={set('monthlyPrice')}
        slotProps={{ htmlInput: { min: 0, step: '0.01' } }}
      />
      {limits.map(([field, label]) => (
        <TextField
          key={field}
          label={t(label)}
          type="number"
          value={form[field]}
          onChange={set(field)}
          helperText={t('console.limitHint')}
          slotProps={{ htmlInput: { min: 1, step: 1 } }}
        />
      ))}
      <TextField select label={t('console.availability')} value={form.active} onChange={set('active')}>
        <MenuItem value="yes">{t('console.proposed')}</MenuItem>
        <MenuItem value="no">{t('console.notProposed')}</MenuItem>
      </TextField>
    </FormDialog>
  );
}
