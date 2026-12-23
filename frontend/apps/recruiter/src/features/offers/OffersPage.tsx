import AddRounded from '@mui/icons-material/AddRounded';
import SearchRounded from '@mui/icons-material/SearchRounded';
import Alert from '@mui/material/Alert';
import Box from '@mui/material/Box';
import Button from '@mui/material/Button';
import InputAdornment from '@mui/material/InputAdornment';
import LinearProgress from '@mui/material/LinearProgress';
import MuiLink from '@mui/material/Link';
import MenuItem from '@mui/material/MenuItem';
import Paper from '@mui/material/Paper';
import Tab from '@mui/material/Tab';
import Table from '@mui/material/Table';
import TableBody from '@mui/material/TableBody';
import TableCell from '@mui/material/TableCell';
import TableContainer from '@mui/material/TableContainer';
import TableHead from '@mui/material/TableHead';
import TablePagination from '@mui/material/TablePagination';
import TableRow from '@mui/material/TableRow';
import Tabs from '@mui/material/Tabs';
import TextField from '@mui/material/TextField';
import Typography from '@mui/material/Typography';
import { useDeferredValue, useState } from 'react';
import { useTranslation } from 'react-i18next';
import { Link, useSearchParams } from 'react-router';
import { useApplicationCountsQuery, useClientsQuery, useOffersQuery } from '../../api/api';
import { errorMessage } from '../../api/errors';
import type { OfferStatus } from '../../api/types';
import { useAppSelector } from '../../app/store';
import { formatDate } from '../../i18n/format';
import { PageHeader } from '../../ui/PageHeader';
import { StatusLabel } from './StatusLabel';

const TABS: (OfferStatus | 'ALL')[] = ['ALL', 'PUBLISHED', 'DRAFT', 'CLOSED', 'ARCHIVED'];
const SIZE = 25;

export function OffersPage() {
  const { t, i18n } = useTranslation();
  const canWrite = useAppSelector((s) => s.auth.user?.role !== 'HIRING_MANAGER');
  // Les filtres vivent dans l'adresse : on peut revenir en arrière ou partager la liste.
  const [params, setParams] = useSearchParams();
  const status = (TABS.find((s) => s === params.get('statut')) ?? 'ALL') as OfferStatus | 'ALL';
  const [search, setSearch] = useState(params.get('q') ?? '');
  const q = useDeferredValue(search.trim());
  const [page, setPage] = useState(0);
  // Un cabinet filtre ses offres par client.
  const agency = useAppSelector((s) => s.auth.company?.type === 'AGENCY');
  const { data: clients = [] } = useClientsQuery(undefined, { skip: !agency });
  const client = agency ? (params.get('client') ?? '') : '';
  const clientName = (id: string | null) => clients.find((c) => c.id === id)?.name;
  const { data, isFetching, error } = useOffersQuery({
    page,
    size: SIZE,
    ...(status !== 'ALL' && { status }),
    ...(q && { q }),
    ...(client && { client }),
  });

  const { data: counts = [] } = useApplicationCountsQuery(data?.items.map((offer) => offer.id) ?? [], {
    skip: !data?.items.length,
  });
  const total = (id: string) => counts.find((c) => c.offerId === id)?.total ?? 0;

  const update = (name: string, value: string) => {
    setParams((current) => {
      if (value) current.set(name, value);
      else current.delete(name);
      return current;
    }, { replace: true });
    setPage(0);
  };

  return (
    <>
      <PageHeader
        title={t('offers.title')}
        actions={
          canWrite && (
            <Button component={Link} to="/offres/nouvelle" variant="contained" startIcon={<AddRounded />}>
              {t('offers.new')}
            </Button>
          )
        }
      />
      {error && <Alert severity="error">{errorMessage(error, t)}</Alert>}
      <Box sx={{ display: 'flex', flexWrap: 'wrap', gap: 2, alignItems: 'center', mb: 2 }}>
        <Tabs
          value={status}
          onChange={(_, value: string) => update('statut', value === 'ALL' ? '' : value)}
          variant="scrollable"
          aria-label={t('offers.filterStatus')}
          sx={{ flex: '1 1 320px' }}
        >
          {TABS.map((tab) => (
            <Tab key={tab} value={tab} label={t(tab === 'ALL' ? 'offers.all' : `offers.tabs.${tab}`)} />
          ))}
        </Tabs>
        {agency && clients.length > 0 && (
          <TextField
            select
            label={t('offers.clientFilter')}
            value={clients.some((c) => c.id === client) ? client : ''}
            onChange={(e) => update('client', e.target.value)}
            slotProps={{ select: { displayEmpty: true }, inputLabel: { shrink: true } }}
            sx={{ width: { xs: '100%', sm: 220 } }}
          >
            <MenuItem value="">{t('offers.allClients')}</MenuItem>
            {clients.map((c) => (
              <MenuItem key={c.id} value={c.id}>
                <bdi>{c.name}</bdi>
              </MenuItem>
            ))}
          </TextField>
        )}
        <TextField
          value={search}
          onChange={(e) => {
            setSearch(e.target.value);
            update('q', e.target.value.trim());
          }}
          placeholder={t('offers.search')}
          slotProps={{
            htmlInput: { 'aria-label': t('offers.search') },
            input: {
              startAdornment: (
                <InputAdornment position="start">
                  <SearchRounded fontSize="small" />
                </InputAdornment>
              ),
            },
          }}
          sx={{ width: { xs: '100%', sm: 280 } }}
        />
      </Box>
      <TableContainer component={Paper} variant="outlined">
        {isFetching && <LinearProgress aria-label={t('common.loading')} />}
        <Table>
          <TableHead>
            <TableRow>
              <TableCell>{t('offers.columns.title')}</TableCell>
              <TableCell>{t('offers.columns.location')}</TableCell>
              <TableCell>{t('offers.columns.contract')}</TableCell>
              <TableCell>{t('offers.columns.status')}</TableCell>
              <TableCell align="right">{t('offers.columns.applications')}</TableCell>
              <TableCell>{t('offers.columns.closesOn')}</TableCell>
            </TableRow>
          </TableHead>
          <TableBody>
            {data?.items.map((offer) => (
              <TableRow key={offer.id} hover>
                <TableCell sx={{ minWidth: 220 }}>
                  <MuiLink component={Link} to={`/offres/${offer.id}`} underline="hover" sx={{ fontWeight: 650 }}>
                    <bdi>{offer.title}</bdi>
                  </MuiLink>
                  {[clientName(offer.clientId), offer.department].filter(Boolean).map((line) => (
                    <Typography key={line} variant="body2" color="textSecondary">
                      <bdi>{line}</bdi>
                    </Typography>
                  ))}
                </TableCell>
                <TableCell>
                  {offer.city ?? t(`offers.workMode.${offer.workMode}`)}
                  {offer.city && offer.workMode !== 'ONSITE' && (
                    <Typography variant="body2" color="textSecondary">
                      {t(`offers.workMode.${offer.workMode}`)}
                    </Typography>
                  )}
                </TableCell>
                <TableCell sx={{ whiteSpace: 'nowrap' }}>{t(`offers.contract.${offer.contractType}`)}</TableCell>
                <TableCell>
                  <StatusLabel status={offer.status} />
                </TableCell>
                <TableCell align="right">
                  {total(offer.id) > 0 && (
                    <MuiLink
                      component={Link}
                      to={`/offres/${offer.id}?onglet=candidatures`}
                      aria-label={t('offers.applicationsCount', { count: total(offer.id) })}
                      sx={{ fontWeight: 650 }}
                    >
                      {total(offer.id)}
                    </MuiLink>
                  )}
                </TableCell>
                <TableCell sx={{ whiteSpace: 'nowrap' }}>
                  {offer.closesOn ? formatDate(offer.closesOn, i18n.language) : ''}
                </TableCell>
              </TableRow>
            ))}
            {data && data.items.length === 0 && (
              <TableRow>
                <TableCell colSpan={6} sx={{ py: 6, textAlign: 'center' }}>
                  <Typography color="textSecondary">
                    {t(q || status !== 'ALL' || client ? 'offers.emptyFiltered' : 'offers.empty')}
                  </Typography>
                  {canWrite && !q && !client && status === 'ALL' && (
                    <Button component={Link} to="/offres/nouvelle" variant="contained" sx={{ mt: 2 }}>
                      {t('offers.new')}
                    </Button>
                  )}
                </TableCell>
              </TableRow>
            )}
          </TableBody>
        </Table>
        {data && data.totalElements > SIZE && (
          <TablePagination
            component="div"
            count={data.totalElements}
            page={page}
            rowsPerPage={SIZE}
            rowsPerPageOptions={[SIZE]}
            onPageChange={(_, value) => setPage(value)}
            labelDisplayedRows={({ from, to, count }) => t('common.pageOf', { from, to, count })}
            getItemAriaLabel={(type) => t(type === 'next' ? 'common.next' : 'common.previous')}
          />
        )}
      </TableContainer>
    </>
  );
}
