import Alert from '@mui/material/Alert';
import LinearProgress from '@mui/material/LinearProgress';
import MenuItem from '@mui/material/MenuItem';
import Paper from '@mui/material/Paper';
import Table from '@mui/material/Table';
import TableBody from '@mui/material/TableBody';
import TableCell from '@mui/material/TableCell';
import TableContainer from '@mui/material/TableContainer';
import TableHead from '@mui/material/TableHead';
import TablePagination from '@mui/material/TablePagination';
import TableRow from '@mui/material/TableRow';
import TextField from '@mui/material/TextField';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { useAuditEventsQuery } from '../../api/api';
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

export function AuditPage() {
  const { t, i18n } = useTranslation();
  const timeZone = useAppSelector((s) => s.auth.company?.timezone);
  const [page, setPage] = useState(0);
  const [size, setSize] = useState(25);
  const [action, setAction] = useState('');
  const { data, isFetching, error } = useAuditEventsQuery({ page, size, ...(action && { action }) });

  const actorName = (event: AuditEvent) =>
    event.actorName ?? t(event.actorType === 'SYSTEM' ? 'audit.system' : 'audit.anonymous');
  const label = (code: string) => t(`audit.actions.${code}`, { defaultValue: code });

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
            {ACTIONS.map((code) => (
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
              <TableCell>{t('audit.ip')}</TableCell>
            </TableRow>
          </TableHead>
          <TableBody>
            {data?.items.map((event) => (
              <TableRow key={event.id}>
                <TableCell sx={{ whiteSpace: 'nowrap' }}>{formatDateTime(event.at, i18n.language, timeZone)}</TableCell>
                <TableCell>{actorName(event)}</TableCell>
                <TableCell>{label(event.action)}</TableCell>
                <TableCell dir="ltr">{event.ip}</TableCell>
              </TableRow>
            ))}
            {data && data.items.length === 0 && (
              <TableRow>
                <TableCell colSpan={4} sx={{ color: 'text.secondary', py: 4, textAlign: 'center' }}>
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
