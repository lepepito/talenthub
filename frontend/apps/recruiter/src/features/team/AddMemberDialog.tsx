import Alert from '@mui/material/Alert';
import Box from '@mui/material/Box';
import Button from '@mui/material/Button';
import Dialog from '@mui/material/Dialog';
import DialogActions from '@mui/material/DialogActions';
import DialogContent from '@mui/material/DialogContent';
import DialogTitle from '@mui/material/DialogTitle';
import MenuItem from '@mui/material/MenuItem';
import TextField from '@mui/material/TextField';
import { useState, type FormEvent } from 'react';
import { useTranslation } from 'react-i18next';
import { useCreateUserMutation } from '../../api/api';
import { errorMessage, fieldErrors } from '../../api/errors';
import type { Locale, Role } from '../../api/types';
import { useAppSelector } from '../../app/store';
import { PasswordField } from '../../ui/PasswordField';
import { useToast } from '../../ui/Toast';
import { ASSIGNABLE_ROLES } from './roles';

export function AddMemberDialog({ onClose }: { onClose: () => void }) {
  const { t } = useTranslation();
  const toast = useToast();
  const locale = useAppSelector((s) => s.auth.company?.defaultLocale ?? 'fr') as Locale;
  const [createUser, { isLoading, error }] = useCreateUserMutation();
  const [form, setForm] = useState({ fullName: '', email: '', role: 'RECRUITER' as Role, password: '' });
  const errors = fieldErrors(error, t);

  const set = (name: keyof typeof form) => (e: { target: { value: string } }) =>
    setForm((f) => ({ ...f, [name]: e.target.value }));

  const submit = async (event: FormEvent) => {
    event.preventDefault();
    const result = await createUser({ ...form, locale });
    if (!result.error) {
      toast(t('team.created'));
      onClose();
    }
  };

  const complete = form.fullName && form.email && form.password.length >= 10;

  return (
    <Dialog open onClose={onClose} fullWidth maxWidth="xs" aria-labelledby="add-member-title">
      <Box component="form" onSubmit={(e: FormEvent) => void submit(e)} noValidate>
        <DialogTitle id="add-member-title">{t('team.newMember')}</DialogTitle>
        <DialogContent sx={{ display: 'grid', gap: 2, pt: '8px !important' }}>
          {error && <Alert severity="error">{errorMessage(error, t)}</Alert>}
          <TextField
            label={t('team.fullName')}
            required
            autoFocus
            value={form.fullName}
            onChange={set('fullName')}
            error={Boolean(errors.fullName)}
            helperText={errors.fullName}
          />
          <TextField
            label={t('team.email')}
            type="email"
            required
            value={form.email}
            onChange={set('email')}
            error={Boolean(errors.email)}
            helperText={errors.email}
            slotProps={{ htmlInput: { dir: 'ltr', autoComplete: 'off' } }}
          />
          <TextField select label={t('team.role')} value={form.role} onChange={set('role')}>
            {ASSIGNABLE_ROLES.map((role) => (
              <MenuItem key={role} value={role}>
                {t(`roles.${role}`)}
              </MenuItem>
            ))}
          </TextField>
          <PasswordField
            label={t('team.tempPassword')}
            required
            autoComplete="new-password"
            value={form.password}
            onChange={set('password')}
            error={Boolean(errors.password)}
            helperText={errors.password ?? t('team.tempPasswordHint')}
          />
        </DialogContent>
        <DialogActions sx={{ px: 3, pb: 2.5 }}>
          <Button color="secondary" onClick={onClose}>
            {t('common.cancel')}
          </Button>
          <Button type="submit" variant="contained" loading={isLoading} disabled={!complete}>
            {t('team.create')}
          </Button>
        </DialogActions>
      </Box>
    </Dialog>
  );
}
