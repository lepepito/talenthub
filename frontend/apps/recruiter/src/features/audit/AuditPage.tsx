import Alert from '@mui/material/Alert';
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
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { Link } from 'react-router';
import { useAuditEventsQuery, usePlatformCompaniesQuery } from '../../api/api';
import { errorMessage } from '../../api/errors';
import type { AuditEvent } from '../../api/types';
import { useAppSelector } from '../../app/store';
import { fr } from '../../i18n/fr';
import { formatDateTime } from '../../i18n/format';
import { PageHeader } from '../../ui/PageHeader';

/** Liste des actions connues, pour le filtre (« auth.login », « user.created »…). */
const ACTIONS = Object.entries(fr.audit.actions).flatMap(([group, actions]) =>
  Object.keys(actions).map((action) => `${group}.${action}`),
);

/** La console de l'éditeur a son propre journal : ses connexions et ses décisions. */
const PLATFORM_ACTIONS = ACTIONS.filter(
  (code) =>
    code.startsWith('auth.') || code.startsWith('platform.') || code === 'plan.updated' || code === 'support.session_opened',
);
const COMPANY_ACTIONS = ACTIONS.filter((code) => !code.startsWith('platform.') && code !== 'plan.updated');

export function AuditPage({ platform = false }: { platform?: boolean }) {
  const { t, i18n } = useTranslation();
  const timeZone = useAppSelector((s) => s.auth.company?.timezone);
  const [page, setPage] = useState(0);
  const [size, setSize] = useState(25);
  const [action, setAction] = useState('');
  const { data, isFetching, error } = useAuditEventsQuery({ page, size, platform, ...(action && { action }) });
  // Dans la console, on montre quelle entreprise est concernée.
  const { data: companies } = usePlatformCompaniesQuery({ page: 0, size: 100 }, { skip: !platform });
  const companyName = (id: string | null) => companies?.items.find((c) => c.id === id)?.name;

  const actorName = (event: AuditEvent) => {
    if (event.actorName) return event.actorName;
    if (event.actorType === 'SUPPORT') return t('audit.supportActor');
    return t(event.actorType === 'SYSTEM' ? 'audit.system' : 'audit.anonymous');
  };
  const label = (code: string) => t(`audit.actions.${code}`, { defaultValue: code });
  const columns = platform ? 5 : 4;

  return (
    <>
      <PageHeader
        title={t('audit.title')}
        description={t('audit.intro')}
        actions={
          <TextField
            select
            label={t('audit.action')}
            value={action}
            onChange={(e) => {
              setAction(e.target.value);
              setPage(0);
            }}
            sx={{ width: 260 }}
            slotProps={{ select: { displayEmpty: true }, inputLabel: { shrink: true } }}
          >
            <MenuItem value="">{t('audit.all')}</MenuItem>
            {(platform ? PLATFORM_ACTIONS : COMPANY_ACTIONS).map((code) => (
              <MenuItem key={code} value={code}>
                {label(code)}
              </MenuItem>
            ))}
          </TextField>
        }
      />
      {error && <Alert severity="error">{errorMessage(error, t)}</Alert>}
      <TableContainer component={Paper} variant="outlined">
        {isFetching && <LinearProgress aria-label={t('common.loading')} />}
        <Table size="small">
          <TableHead>
            <TableRow>
              <TableCell>{t('audit.date')}</TableCell>
              <TableCell>{t('audit.actor')}</TableCell>
              <TableCell>{t('audit.action')}</TableCell>
              {platform && <TableCell>{t('console.company')}</TableCell>}
              <TableCell>{t('audit.ip')}</TableCell>
            </TableRow>
          </TableHead>
          <TableBody>
            {data?.items.map((event) => (
              <TableRow key={event.id}>
                <TableCell sx={{ whiteSpace: 'nowrap' }}>{formatDateTime(event.at, i18n.language, timeZone)}</TableCell>
                <TableCell>{actorName(event)}</TableCell>
                <TableCell>
                  {label(event.action)}
                  {/* Le motif d'un accès ou d'une décision fait partie de la trace. */}
                  {typeof event.details.reason === 'string' && (
                    <Typography variant="body2" color="textSecondary">
                      <bdi>{event.details.reason}</bdi>
                    </Typography>
                  )}
                  {typeof event.details.path === 'string' && (
                    <Typography variant="body2" color="textSecondary" dir="ltr" sx={{ overflowWrap: 'anywhere' }}>
                      {event.details.path}
                    </Typography>
                  )}
                </TableCell>
                {platform && (
                  <TableCell>
                    {event.entityType === 'company' && event.entityId && (
                      <MuiLink component={Link} to={`/plateforme/entreprises/${event.entityId}`}>
                        <bdi>{companyName(event.entityId) ?? event.entityId}</bdi>
                      </MuiLink>
                    )}
                  </TableCell>
                )}
                <TableCell dir="ltr">{event.ip}</TableCell>
              </TableRow>
            ))}
            {data && data.items.length === 0 && (
              <TableRow>
                <TableCell colSpan={columns} sx={{ color: 'text.secondary', py: 4, textAlign: 'center' }}>
                  {t('audit.empty')}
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

export function PlatformAuditPage() {
  return <AuditPage platform />;
}
