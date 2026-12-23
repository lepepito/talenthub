import Alert from '@mui/material/Alert';
import Box from '@mui/material/Box';
import LinearProgress from '@mui/material/LinearProgress';
import MenuItem from '@mui/material/MenuItem';
import MuiLink from '@mui/material/Link';
import Paper from '@mui/material/Paper';
import Table from '@mui/material/Table';
import TableBody from '@mui/material/TableBody';
import TableCell from '@mui/material/TableCell';
import TableContainer from '@mui/material/TableContainer';
import TableHead from '@mui/material/TableHead';
import TablePagination from '@mui/material/TablePagination';
import TableRow from '@mui/material/TableRow';
import TextField from '@mui/material/TextField';
import Typography from '@mui/material/Typography';
import { useEffect, useState } from 'react';
import { useTranslation } from 'react-i18next';
import { Link } from 'react-router';
import { usePlatformCompaniesQuery, usePlatformPlansQuery } from '../../api/api';
import { errorMessage } from '../../api/errors';
import type { SubscriptionStatus } from '../../api/types';
import { formatAmount, formatNumber } from '../../i18n/format';
import { PageHeader } from '../../ui/PageHeader';
import { StatusDot } from '../billing/SubscriptionStatusLine';

const STATUSES: SubscriptionStatus[] = ['TRIAL', 'ACTIVE', 'SUSPENDED'];

export function CompaniesPage() {
  const { t, i18n } = useTranslation();
  const [input, setInput] = useState('');
  const [query, setQuery] = useState('');
  const [status, setStatus] = useState<SubscriptionStatus | ''>('');
  const [page, setPage] = useState(0);
  const [size, setSize] = useState(25);
  const { data, isFetching, error } = usePlatformCompaniesQuery({
    query: query || undefined,
    status: status || undefined,
    page,
    size,
  });
  const { data: plans } = usePlatformPlansQuery();
  const planName = (code: string | null) => plans?.find((plan) => plan.code === code)?.name ?? code ?? '—';
  const number = (value: number) => formatNumber(value, i18n.language);

  useEffect(() => {
    const timer = window.setTimeout(() => {
      setQuery(input.trim());
      setPage(0);
    }, 300);
    return () => window.clearTimeout(timer);
  }, [input]);

  return (
    <>
      <PageHeader title={t('console.companiesTitle')} description={t('console.companiesIntro')} />
      <Box sx={{ display: 'flex', flexWrap: 'wrap', gap: 2, mb: 2 }}>
        <TextField
          type="search"
          label={t('console.search')}
          value={input}
          onChange={(e) => setInput(e.target.value)}
          sx={{ width: { xs: '100%', sm: 320 } }}
        />
        <TextField
          select
          label={t('console.status')}
          value={status}
          onChange={(e) => {
            setStatus(e.target.value as SubscriptionStatus | '');
            setPage(0);
          }}
          sx={{ width: { xs: '100%', sm: 220 } }}
          slotProps={{ select: { displayEmpty: true }, inputLabel: { shrink: true } }}
        >
          <MenuItem value="">{t('console.allStatuses')}</MenuItem>
          {STATUSES.map((s) => (
            <MenuItem key={s} value={s}>
              {t(`billing.status.${s}`)}
            </MenuItem>
          ))}
        </TextField>
      </Box>
      {error && <Alert severity="error">{errorMessage(error, t)}</Alert>}
      <TableContainer component={Paper} variant="outlined">
        {isFetching && <LinearProgress aria-label={t('common.loading')} />}
        <Table>
          <TableHead>
            <TableRow>
              <TableCell>{t('console.company')}</TableCell>
              <TableCell>{t('console.plan')}</TableCell>
              <TableCell>{t('console.status')}</TableCell>
              <TableCell align="right">{t('console.offers')}</TableCell>
              <TableCell align="right">{t('console.users')}</TableCell>
              <TableCell align="right">{t('console.applications')}</TableCell>
              <TableCell align="right">{t('console.unpaid')}</TableCell>
            </TableRow>
          </TableHead>
          <TableBody>
            {data?.items.map((company) => (
              <TableRow key={company.id} hover>
                <TableCell>
                  <MuiLink component={Link} to={`/plateforme/entreprises/${company.id}`} sx={{ fontWeight: 700 }}>
                    <bdi>{company.name}</bdi>
                  </MuiLink>
                  <Typography variant="body2" color="textSecondary">
                    {t(`console.type.${company.type}`)}
                  </Typography>
                </TableCell>
                <TableCell>{planName(company.planCode)}</TableCell>
                <TableCell>
                  {company.status && <StatusDot status={company.status} />}
                  {company.trialExpired && (
                    <Typography variant="body2" sx={{ color: 'error.main' }}>
                      {t('console.trialExpired')}
                    </Typography>
                  )}
                </TableCell>
                <TableCell align="right">{number(company.usage.offers)}</TableCell>
                <TableCell align="right">{number(company.usage.users)}</TableCell>
                <TableCell align="right">{number(company.usage.applications)}</TableCell>
                <TableCell
                  align="right"
                  sx={{ whiteSpace: 'nowrap', fontWeight: company.unpaid > 0 ? 700 : 400 }}
                >
                  {formatAmount(company.unpaid, i18n.language)}
                </TableCell>
              </TableRow>
            ))}
            {data && data.items.length === 0 && (
              <TableRow>
                <TableCell colSpan={7} sx={{ color: 'text.secondary', py: 4, textAlign: 'center' }}>
                  {t('console.empty')}
                </TableCell>
              </TableRow>
            )}
          </TableBody>
        </Table>
        <TablePagination
          component="div"
          count={data?.totalElements ?? 0}
          page={page}
          rowsPerPage={size}
          rowsPerPageOptions={[25, 50, 100]}
          onPageChange={(_, value) => setPage(value)}
          onRowsPerPageChange={(e) => {
            setSize(Number(e.target.value));
            setPage(0);
          }}
          labelRowsPerPage={t('common.rowsPerPage')}
          labelDisplayedRows={({ from, to, count }) => t('common.pageOf', { from, to, count })}
          getItemAriaLabel={(type) => t(type === 'next' ? 'common.next' : 'common.previous')}
        />
      </TableContainer>
    </>
  );
}
