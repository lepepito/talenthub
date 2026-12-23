import AddRounded from '@mui/icons-material/AddRounded';
import DeleteOutlineRounded from '@mui/icons-material/DeleteOutlineRounded';
import Alert from '@mui/material/Alert';
import Box from '@mui/material/Box';
import Button from '@mui/material/Button';
import Dialog from '@mui/material/Dialog';
import DialogActions from '@mui/material/DialogActions';
import DialogContent from '@mui/material/DialogContent';
import DialogTitle from '@mui/material/DialogTitle';
import IconButton from '@mui/material/IconButton';
import MenuItem from '@mui/material/MenuItem';
import TableBody from '@mui/material/TableBody';
import TableCell from '@mui/material/TableCell';
import TableHead from '@mui/material/TableHead';
import TableRow from '@mui/material/TableRow';
import TextField from '@mui/material/TextField';
import Typography from '@mui/material/Typography';
import { useId, useState, type FormEvent } from 'react';
import { useTranslation } from 'react-i18next';
import { useCreateExpenseMutation, useDeleteExpenseMutation, useExpensesQuery } from '../../api/api';
import { errorMessage, fieldErrors } from '../../api/errors';
import type { ApplicationSource, Expense, Offer } from '../../api/types';
import { useAppSelector } from '../../app/store';
import { formatDate, formatMoney } from '../../i18n/format';
import { ConfirmDialog } from '../../ui/ConfirmDialog';
import { useToast } from '../../ui/Toast';
import { dayKey } from '../interviews/format';
import { Empty, Sheet } from './Tables';

const SOURCES: ApplicationSource[] = ['CAREER_SITE', 'JOB_BOARD', 'SOCIAL_NETWORK', 'REFERRAL', 'AGENCY', 'MANUAL'];
const wideOnly = { display: { xs: 'none', sm: 'table-cell' } };

interface Props {
  from: string;
  to: string;
  offerId?: string;
  offers: Offer[];
}

/** Ce que le recrutement a coûté sur la période : la base du coût par embauche. */
export function Expenses({ from, to, offerId, offers }: Props) {
  const { t, i18n } = useTranslation();
  const toast = useToast();
  const { data: expenses, error } = useExpensesQuery({ from, to, ...(offerId && { offerId }) });
  const [remove, removal] = useDeleteExpenseMutation();
  const [adding, setAdding] = useState(false);
  const [deleting, setDeleting] = useState<Expense | null>(null);
  const money = (expense: Expense) => formatMoney(expense.amount, 'MAD', i18n.language);

  return (
    <Box sx={{ display: 'grid', gap: 2 }}>
      <Box>
        <Button variant="outlined" startIcon={<AddRounded />} onClick={() => setAdding(true)}>
          {t('dashboard.expenses.add')}
        </Button>
      </Box>
      {(error || removal.error) && <Alert severity="error">{errorMessage(error ?? removal.error, t)}</Alert>}
      {expenses && !expenses.length && <Empty text={t('dashboard.expenses.empty')} />}
      {!!expenses?.length && (
        <Sheet label={t('dashboard.expenses.title')}>
          <TableHead>
            <TableRow>
              <TableCell>{t('dashboard.expenses.date')}</TableCell>
              <TableCell>{t('dashboard.expenses.label')}</TableCell>
              <TableCell sx={wideOnly}>{t('dashboard.expenses.offer')}</TableCell>
              <TableCell sx={wideOnly}>{t('dashboard.expenses.source')}</TableCell>
              <TableCell align="right">{t('dashboard.expenses.amount')}</TableCell>
              <TableCell />
            </TableRow>
          </TableHead>
          <TableBody>
            {expenses.map((expense) => (
              <TableRow key={expense.id}>
                <TableCell sx={{ whiteSpace: { sm: 'nowrap' } }}>
                  {formatDate(expense.spentOn, i18n.language)}
                </TableCell>
                <TableCell>
                  <bdi>{expense.label}</bdi>
                  {/* Sur téléphone, l'offre passe sous le libellé pour laisser le montant visible. */}
                  <Typography variant="body2" color="textSecondary" sx={{ display: { sm: 'none' } }}>
                    <bdi>{expense.offerTitle ?? t('dashboard.allOffers')}</bdi>
                  </Typography>
                </TableCell>
                <TableCell sx={wideOnly}>
                  <bdi>{expense.offerTitle ?? t('dashboard.allOffers')}</bdi>
                </TableCell>
                <TableCell sx={wideOnly}>
                  {expense.source ? t(`applications.sources.${expense.source}`) : '—'}
                </TableCell>
                <TableCell align="right" sx={{ whiteSpace: 'nowrap', fontWeight: 650 }}>
                  {money(expense)}
                </TableCell>
                <TableCell align="right" padding="checkbox">
                  <IconButton
                    size="small"
                    aria-label={t('dashboard.expenses.delete', { label: expense.label })}
                    onClick={() => setDeleting(expense)}
                  >
                    <DeleteOutlineRounded fontSize="small" />
                  </IconButton>
                </TableCell>
              </TableRow>
            ))}
          </TableBody>
        </Sheet>
      )}
      {adding && <ExpenseDialog offers={offers} offerId={offerId} onClose={() => setAdding(false)} />}
      {deleting && (
        <ConfirmDialog
          title={t('dashboard.expenses.deleteTitle')}
          text={t('dashboard.expenses.deleteText', { label: deleting.label, amount: money(deleting) })}
          action={t('common.delete')}
          destructive
          onClose={() => setDeleting(null)}
          onConfirm={async () => {
            const result = await remove(deleting.id);
            if (!result.error) toast(t('dashboard.expenses.deleted'));
          }}
        />
      )}
    </Box>
  );
}

function ExpenseDialog({ offers, offerId, onClose }: { offers: Offer[]; offerId?: string; onClose: () => void }) {
  const { t } = useTranslation();
  const toast = useToast();
  const titleId = useId();
  const timeZone = useAppSelector((s) => s.auth.company?.timezone);
  const [create, { isLoading, error }] = useCreateExpenseMutation();
  const [form, setForm] = useState({
    label: '',
    amount: '',
    spentOn: dayKey(new Date().toISOString(), timeZone),
    offerId: offerId ?? '',
    source: '' as ApplicationSource | '',
  });
  const [checked, setChecked] = useState(false);
  const fields = fieldErrors(error, t);
  // La virgule est acceptée : c'est ce qu'on tape au Maroc.
  const amount = Number(form.amount.replace(/\s/g, '').replace(',', '.'));
  const amountValid = /^\s*\d[\d\s]*([.,]\d{1,2})?\s*$/.test(form.amount) && amount > 0;

  const submit = async (event: FormEvent) => {
    event.preventDefault();
    setChecked(true);
    if (!form.label.trim() || !amountValid || !form.spentOn) return;
    const result = await create({
      label: form.label.trim(),
      amount,
      spentOn: form.spentOn,
      offerId: form.offerId || null,
      source: form.source || null,
    });
    if (result.error) return;
    toast(t('dashboard.expenses.created'));
    onClose();
  };

  const set = (name: keyof typeof form) => (event: { target: { value: string } }) =>
    setForm((current) => ({ ...current, [name]: event.target.value }));

  return (
    <Dialog open onClose={onClose} aria-labelledby={titleId} maxWidth="xs" fullWidth>
      <DialogTitle id={titleId}>{t('dashboard.expenses.add')}</DialogTitle>
      <Box component="form" noValidate onSubmit={submit}>
        <DialogContent sx={{ display: 'grid', gap: 2, pt: '8px !important' }}>
          {error && !Object.keys(fields).length && <Alert severity="error">{errorMessage(error, t)}</Alert>}
          <TextField
            autoFocus
            required
            label={t('dashboard.expenses.label')}
            value={form.label}
            onChange={set('label')}
            error={(checked && !form.label.trim()) || !!fields.label}
            helperText={(checked && !form.label.trim() && t('common.required')) || fields.label}
            slotProps={{ htmlInput: { maxLength: 120 } }}
          />
          <Box sx={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: 2 }}>
            <TextField
              required
              label={t('dashboard.expenses.amountLabel')}
              value={form.amount}
              onChange={set('amount')}
              error={(checked && !amountValid) || !!fields.amount}
              helperText={(checked && !amountValid && t('dashboard.expenses.amountHint')) || fields.amount}
              slotProps={{ htmlInput: { inputMode: 'decimal', dir: 'ltr' } }}
            />
            <TextField
              required
              type="date"
              label={t('dashboard.expenses.date')}
              value={form.spentOn}
              onChange={set('spentOn')}
              error={(checked && !form.spentOn) || !!fields.spentOn}
              helperText={(checked && !form.spentOn && t('common.required')) || fields.spentOn}
              slotProps={{ inputLabel: { shrink: true } }}
            />
          </Box>
          <TextField
            select
            label={t('dashboard.expenses.offer')}
            value={form.offerId}
            onChange={set('offerId')}
            slotProps={{ select: { displayEmpty: true }, inputLabel: { shrink: true } }}
          >
            <MenuItem value="">{t('dashboard.allOffers')}</MenuItem>
            {offers.map((offer) => (
              <MenuItem key={offer.id} value={offer.id}>
                <bdi>{offer.title}</bdi>
              </MenuItem>
            ))}
          </TextField>
          <TextField
            select
            label={t('dashboard.expenses.source')}
            value={form.source}
            onChange={set('source')}
            slotProps={{ select: { displayEmpty: true }, inputLabel: { shrink: true } }}
          >
            <MenuItem value="">{t('dashboard.expenses.anySource')}</MenuItem>
            {SOURCES.map((source) => (
              <MenuItem key={source} value={source}>
                {t(`applications.sources.${source}`)}
              </MenuItem>
            ))}
          </TextField>
        </DialogContent>
        <DialogActions sx={{ px: 3, pb: 2 }}>
          <Button color="secondary" onClick={onClose}>
            {t('common.cancel')}
          </Button>
          <Button type="submit" variant="contained" loading={isLoading}>
            {t('common.add')}
          </Button>
        </DialogActions>
      </Box>
    </Dialog>
  );
}
