import PersonAddAlt1Outlined from '@mui/icons-material/PersonAddAlt1Outlined';
import Alert from '@mui/material/Alert';
import Box from '@mui/material/Box';
import Button from '@mui/material/Button';
import LinearProgress from '@mui/material/LinearProgress';
import MenuItem from '@mui/material/MenuItem';
import Paper from '@mui/material/Paper';
import Table from '@mui/material/Table';
import TableBody from '@mui/material/TableBody';
import TableCell from '@mui/material/TableCell';
import TableContainer from '@mui/material/TableContainer';
import TableHead from '@mui/material/TableHead';
import TableRow from '@mui/material/TableRow';
import TextField from '@mui/material/TextField';
import Typography from '@mui/material/Typography';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { useUpdateUserMutation, useUsersQuery } from '../../api/api';
import { errorMessage } from '../../api/errors';
import type { Role, UpdateUserRequest } from '../../api/types';
import { useAppSelector } from '../../app/store';
import { formatDateTime } from '../../i18n/format';
import { PageHeader } from '../../ui/PageHeader';
import { useToast } from '../../ui/Toast';
import { AddMemberDialog } from './AddMemberDialog';
import { ASSIGNABLE_ROLES } from './roles';

export function TeamPage() {
  const { t, i18n } = useTranslation();
  const toast = useToast();
  const me = useAppSelector((s) => s.auth.user);
  const timeZone = useAppSelector((s) => s.auth.company?.timezone);
  const { data: users = [], isLoading, error } = useUsersQuery();
  const [updateUser] = useUpdateUserMutation();
  const [adding, setAdding] = useState(false);
  const isAdmin = me?.role === 'COMPANY_ADMIN';

  const change = async (request: UpdateUserRequest) => {
    const result = await updateUser(request);
    toast(result.error ? errorMessage(result.error, t) : t('team.updated'));
  };

  return (
    <>
      <PageHeader
        title={t('team.title')}
        description={isAdmin ? undefined : t('team.adminOnly')}
        actions={
          isAdmin && (
            <Button variant="contained" startIcon={<PersonAddAlt1Outlined />} onClick={() => setAdding(true)}>
              {t('team.add')}
            </Button>
          )
        }
      />
      {error && <Alert severity="error">{errorMessage(error, t)}</Alert>}
      <TableContainer component={Paper} variant="outlined">
        {isLoading && <LinearProgress aria-label={t('common.loading')} />}
        <Table>
          <TableHead>
            <TableRow>
              <TableCell>{t('team.name')}</TableCell>
              <TableCell>{t('team.email')}</TableCell>
              <TableCell sx={{ minWidth: 220 }}>{t('team.role')}</TableCell>
              <TableCell>{t('team.status')}</TableCell>
              <TableCell>{t('team.lastLogin')}</TableCell>
              {isAdmin && <TableCell align="right">{t('team.actions')}</TableCell>}
            </TableRow>
          </TableHead>
          <TableBody>
            {users.map((user) => {
              const self = user.id === me?.id;
              return (
                <TableRow key={user.id}>
                  <TableCell sx={{ whiteSpace: 'nowrap' }}>
                    <Typography variant="subtitle2" component="span">
                      {user.fullName}
                    </Typography>
                    {self && (
                      <Typography variant="body2" component="span" color="text.secondary">
                        {` (${t('team.you')})`}
                      </Typography>
                    )}
                  </TableCell>
                  <TableCell dir="ltr" sx={{ whiteSpace: 'nowrap' }}>
                    {user.email}
                  </TableCell>
                  <TableCell>
                    {isAdmin && !self ? (
                      <TextField
                        select
                        value={user.role}
                        onChange={(e) => void change({ id: user.id, role: e.target.value as Role })}
                        slotProps={{ select: { 'aria-label': t('team.roleOf', { name: user.fullName }) } }}
                      >
                        {ASSIGNABLE_ROLES.map((role) => (
                          <MenuItem key={role} value={role}>
                            {t(`roles.${role}`)}
                          </MenuItem>
                        ))}
                      </TextField>
                    ) : (
                      t(`roles.${user.role}`)
                    )}
                  </TableCell>
                  <TableCell>
                    <Box sx={{ display: 'flex', alignItems: 'center', gap: 1, whiteSpace: 'nowrap' }}>
                      <Box
                        aria-hidden
                        sx={{ width: 8, height: 8, borderRadius: '50%', bgcolor: user.active ? 'success.main' : 'divider' }}
                      />
                      {t(user.active ? 'team.active' : 'team.disabled')}
                    </Box>
                  </TableCell>
                  <TableCell sx={{ whiteSpace: 'nowrap' }}>
                    {user.lastLoginAt ? formatDateTime(user.lastLoginAt, i18n.language, timeZone) : t('team.never')}
                  </TableCell>
                  {isAdmin && (
                    <TableCell align="right">
                      {!self && (
                        <Button
                          size="small"
                          color={user.active ? 'error' : 'primary'}
                          onClick={() => void change({ id: user.id, active: !user.active })}
                        >
                          {t(user.active ? 'team.deactivate' : 'team.reactivate')}
                        </Button>
                      )}
                    </TableCell>
                  )}
                </TableRow>
              );
            })}
          </TableBody>
        </Table>
      </TableContainer>
      {adding && <AddMemberDialog onClose={() => setAdding(false)} />}
    </>
  );
}
