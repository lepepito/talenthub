import PrintOutlined from '@mui/icons-material/PrintOutlined';
import Alert from '@mui/material/Alert';
import Box from '@mui/material/Box';
import Button from '@mui/material/Button';
import LinearProgress from '@mui/material/LinearProgress';
import Paper from '@mui/material/Paper';
import Table from '@mui/material/Table';
import TableBody from '@mui/material/TableBody';
import TableCell from '@mui/material/TableCell';
import TableHead from '@mui/material/TableHead';
import TableRow from '@mui/material/TableRow';
import Typography from '@mui/material/Typography';
import { useEffect, type ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import { useParams } from 'react-router';
import { useInvoiceQuery } from '../../api/api';
import { errorMessage } from '../../api/errors';
import type { Invoice } from '../../api/types';
import { formatAmount, formatDate, formatNumber } from '../../i18n/format';
import { BackLink } from '../../ui/BackLink';
import { Logo } from '../../ui/Logo';

/** Facture imprimable (ou enregistrable en PDF depuis le navigateur) : l'arabe y reste correct. */
export function InvoicePage() {
  const { t } = useTranslation();
  const { id = '' } = useParams();
  const { data: invoice, isLoading, error } = useInvoiceQuery(id);

  useEffect(() => {
    // Nom proposé par le navigateur quand on enregistre la page en PDF.
    if (invoice) document.title = invoice.number;
  }, [invoice]);

  return (
    <Box sx={{ maxWidth: 800 }}>
      <Box sx={{ display: 'flex', justifyContent: 'space-between', gap: 2, mb: 2, '@media print': { display: 'none' } }}>
        <BackLink to="/abonnement" label={t('invoice.back')} />
        {invoice && (
          <Button variant="contained" startIcon={<PrintOutlined />} onClick={() => window.print()}>
            {t('invoice.print')}
          </Button>
        )}
      </Box>
      {isLoading && <LinearProgress aria-label={t('common.loading')} />}
      {error && <Alert severity="error">{errorMessage(error, t)}</Alert>}
      {invoice && <Sheet invoice={invoice} />}
    </Box>
  );
}

function Sheet({ invoice }: { invoice: Invoice }) {
  const { t, i18n } = useTranslation();
  const date = (value: string) => formatDate(value, i18n.language);
  const money = (value: number) => formatAmount(value, i18n.language);

  return (
    <Paper
      component="article"
      variant="outlined"
      sx={{ p: { xs: 2.5, sm: 5 }, '@media print': { border: 0, p: 0 } }}
    >
      <Box sx={{ display: 'flex', flexWrap: 'wrap', justifyContent: 'space-between', alignItems: 'flex-start', gap: 2 }}>
        <Logo size={32} />
        <Box sx={{ textAlign: 'end' }}>
          <Typography variant="h1">
            <bdi>{t('invoice.title', { number: invoice.number })}</bdi>
          </Typography>
          <Typography color="textSecondary">
            {t('invoice.issued')} : {date(invoice.issuedOn)}
          </Typography>
        </Box>
      </Box>

      <Box sx={{ display: 'grid', gap: 3, gridTemplateColumns: { sm: '1fr 1fr' }, mt: 5 }}>
        <Party title={t('invoice.issuer')}>
          <Typography sx={{ fontWeight: 700 }}>TalentHub</Typography>
        </Party>
        <Party title={t('invoice.client')}>
          <Typography sx={{ fontWeight: 700 }}>{invoice.billingName}</Typography>
          {invoice.billingAddress && (
            <Typography sx={{ whiteSpace: 'pre-line' }}>{invoice.billingAddress}</Typography>
          )}
          {invoice.billingTaxId && <Typography>{t('invoice.taxId', { id: invoice.billingTaxId })}</Typography>}
        </Party>
        <Party title={t('invoice.period')}>
          <Typography>
            {t('billing.periodRange', { from: date(invoice.periodStart), to: date(invoice.periodEnd) })}
          </Typography>
        </Party>
        <Party title={t('invoice.due')}>
          <Typography>{date(invoice.dueOn)}</Typography>
        </Party>
      </Box>

      <Table sx={{ mt: 4 }}>
        <TableHead>
          <TableRow>
            <TableCell sx={{ pl: 0 }}>{t('invoice.item')}</TableCell>
            <TableCell align="right" sx={{ pr: 0 }}>
              {t('invoice.excl')}
            </TableCell>
          </TableRow>
        </TableHead>
        <TableBody>
          <TableRow>
            <TableCell sx={{ pl: 0 }}>{t('invoice.line', { plan: invoice.planName })}</TableCell>
            <TableCell align="right" sx={{ pr: 0, whiteSpace: 'nowrap' }}>
              {money(invoice.amountExclTax)}
            </TableCell>
          </TableRow>
        </TableBody>
      </Table>

      <Box component="dl" sx={{ ml: 'auto', mr: 0, mt: 2, mb: 0, maxWidth: 320, display: 'grid', gap: 1 }}>
        <Total label={t('invoice.excl')} value={money(invoice.amountExclTax)} />
        <Total
          label={t('invoice.vat', { rate: formatNumber(invoice.taxRate, i18n.language) })}
          value={money(invoice.taxAmount)}
        />
        <Total label={t('invoice.incl')} value={money(invoice.amountInclTax)} strong />
      </Box>

      <Box sx={{ mt: 4, display: 'grid', gap: 0.5 }}>
        {invoice.status === 'PAID' && invoice.paidOn && (
          <Typography sx={{ fontWeight: 700, color: 'success.main' }}>
            {t('invoice.paid', { date: date(invoice.paidOn) })}
            {invoice.paymentReference && ` ${t('invoice.reference', { reference: invoice.paymentReference })}`}
          </Typography>
        )}
        {invoice.status === 'CANCELLED' && (
          <Typography sx={{ fontWeight: 700, color: 'error.main' }}>
            {t('invoice.cancelled', { reason: invoice.cancellationReason })}
          </Typography>
        )}
      </Box>
    </Paper>
  );
}

function Party({ title, children }: { title: string; children: ReactNode }) {
  return (
    <Box>
      <Typography variant="body2" color="textSecondary" sx={{ mb: 0.25 }}>
        {title}
      </Typography>
      {children}
    </Box>
  );
}

function Total({ label, value, strong }: { label: string; value: string; strong?: boolean }) {
  return (
    <Box
      sx={{
        display: 'flex',
        justifyContent: 'space-between',
        gap: 2,
        ...(strong && { borderTop: 2, borderColor: 'text.primary', pt: 1, fontWeight: 800, fontSize: '1.125rem' }),
      }}
    >
      <Box component="dt">{label}</Box>
      <Box component="dd" sx={{ m: 0, whiteSpace: 'nowrap' }}>
        {value}
      </Box>
    </Box>
  );
}
