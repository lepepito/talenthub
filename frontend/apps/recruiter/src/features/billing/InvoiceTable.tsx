import Box from '@mui/material/Box';
import Paper from '@mui/material/Paper';
import Table from '@mui/material/Table';
import TableBody from '@mui/material/TableBody';
import TableCell from '@mui/material/TableCell';
import TableContainer from '@mui/material/TableContainer';
import TableHead from '@mui/material/TableHead';
import TableRow from '@mui/material/TableRow';
import Typography from '@mui/material/Typography';
import type { ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import type { Invoice } from '../../api/types';
import { formatAmount, formatDate } from '../../i18n/format';

const DOTS = { ISSUED: 'primary.main', PAID: 'success.main', CANCELLED: 'text.disabled' } as const;

/** Liste des factures ; la dernière colonne change selon l'écran (voir, ou encaisser dans la console). */
export function InvoiceTable({ invoices, actions }: { invoices: Invoice[]; actions: (invoice: Invoice) => ReactNode }) {
  const { t, i18n } = useTranslation();
  const date = (value: string) => formatDate(value, i18n.language);

  if (invoices.length === 0) {
    return <Typography color="textSecondary">{t('billing.noInvoices')}</Typography>;
  }
  return (
    <TableContainer component={Paper} variant="outlined">
      <Table size="small">
        <TableHead>
          <TableRow>
            <TableCell>{t('billing.number')}</TableCell>
            <TableCell>{t('billing.period')}</TableCell>
            <TableCell align="right">{t('billing.amount')}</TableCell>
            <TableCell>{t('billing.state')}</TableCell>
            <TableCell>{t('billing.due')}</TableCell>
            <TableCell />
          </TableRow>
        </TableHead>
        <TableBody>
          {invoices.map((invoice) => (
            <TableRow key={invoice.id}>
              <TableCell dir="ltr" sx={{ whiteSpace: 'nowrap', fontWeight: 650 }}>
                {invoice.number}
              </TableCell>
              <TableCell>
                {t('billing.periodRange', { from: date(invoice.periodStart), to: date(invoice.periodEnd) })}
              </TableCell>
              <TableCell align="right" sx={{ whiteSpace: 'nowrap' }}>
                {formatAmount(invoice.amountInclTax, i18n.language)}
              </TableCell>
              <TableCell>
                <Box sx={{ display: 'flex', alignItems: 'center', gap: 1, whiteSpace: 'nowrap' }}>
                  <Box
                    aria-hidden
                    sx={{
                      width: 8,
                      height: 8,
                      borderRadius: '50%',
                      bgcolor: invoice.overdue ? 'error.main' : DOTS[invoice.status],
                    }}
                  />
                  {invoice.overdue ? t('billing.overdue') : t(`billing.invoiceStatus.${invoice.status}`)}
                </Box>
              </TableCell>
              <TableCell sx={{ whiteSpace: 'nowrap' }}>{date(invoice.dueOn)}</TableCell>
              <TableCell align="right" sx={{ whiteSpace: 'nowrap' }}>
                {actions(invoice)}
              </TableCell>
            </TableRow>
          ))}
        </TableBody>
      </Table>
    </TableContainer>
  );
}
