import Alert from '@mui/material/Alert';
import Button from '@mui/material/Button';
import LinearProgress from '@mui/material/LinearProgress';
import Paper from '@mui/material/Paper';
import Table from '@mui/material/Table';
import TableBody from '@mui/material/TableBody';
import TableCell from '@mui/material/TableCell';
import TableContainer from '@mui/material/TableContainer';
import TableHead from '@mui/material/TableHead';
import TableRow from '@mui/material/TableRow';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { usePlatformPlansQuery } from '../../api/api';
import { errorMessage } from '../../api/errors';
import type { Plan } from '../../api/types';
import { formatNumber } from '../../i18n/format';
import { PageHeader } from '../../ui/PageHeader';
import { formatPrice } from '../billing/format';
import { PlanDialog } from './dialogs';

export function PlansPage() {
  const { t, i18n } = useTranslation();
  const { data: plans, isLoading, error } = usePlatformPlansQuery();
  const [editing, setEditing] = useState<Plan | null>(null);
  const limit = (value: number | null) => (value === null ? t('console.noLimit') : formatNumber(value, i18n.language));

  return (
    <>
      <PageHeader title={t('console.plansTitle')} description={t('console.plansIntro')} />
      {error && <Alert severity="error">{errorMessage(error, t)}</Alert>}
      <TableContainer component={Paper} variant="outlined" sx={{ maxWidth: 1040 }}>
        {isLoading && <LinearProgress aria-label={t('common.loading')} />}
        <Table>
          <TableHead>
            <TableRow>
              <TableCell>{t('console.planName')}</TableCell>
              <TableCell align="right">{t('console.price')}</TableCell>
              <TableCell align="right">{t('console.maxOffers')}</TableCell>
              <TableCell align="right">{t('console.maxUsers')}</TableCell>
              <TableCell align="right">{t('console.maxApplications')}</TableCell>
              <TableCell>{t('console.availability')}</TableCell>
              <TableCell />
            </TableRow>
          </TableHead>
          <TableBody>
            {plans?.map((plan) => (
              <TableRow key={plan.code}>
                <TableCell sx={{ fontWeight: 700 }}>{plan.name}</TableCell>
                <TableCell align="right" sx={{ whiteSpace: 'nowrap' }}>
                  {formatPrice(plan.monthlyPrice, i18n.language)}
                </TableCell>
                <TableCell align="right">{limit(plan.maxActiveOffers)}</TableCell>
                <TableCell align="right">{limit(plan.maxUsers)}</TableCell>
                <TableCell align="right">{limit(plan.maxMonthlyApplications)}</TableCell>
                <TableCell>{t(plan.active ? 'console.proposed' : 'console.notProposed')}</TableCell>
                <TableCell align="right">
                  <Button size="small" onClick={() => setEditing(plan)} aria-label={t('console.editTitle', { plan: plan.name })}>
                    {t('console.edit')}
                  </Button>
                </TableCell>
              </TableRow>
            ))}
          </TableBody>
        </Table>
      </TableContainer>
      {editing && <PlanDialog plan={editing} onClose={() => setEditing(null)} />}
    </>
  );
}
