import Alert from '@mui/material/Alert';
import Box from '@mui/material/Box';
import Button from '@mui/material/Button';
import Link from '@mui/material/Link';
import TextField from '@mui/material/TextField';
import ToggleButton from '@mui/material/ToggleButton';
import ToggleButtonGroup from '@mui/material/ToggleButtonGroup';
import Typography from '@mui/material/Typography';
import { useEffect, useState, type FormEvent } from 'react';
import { useTranslation } from 'react-i18next';
import { Link as RouterLink } from 'react-router';
import { useRegisterMutation } from '../../api/api';
import { errorMessage, fieldErrors } from '../../api/errors';
import type { Locale, RegisterRequest } from '../../api/types';
import { PasswordField } from '../../ui/PasswordField';
import { AuthLayout } from './AuthLayout';

export function RegisterPage() {
  const { t, i18n } = useTranslation();
  const [register, { isLoading, error }] = useRegisterMutation();
  const [form, setForm] = useState({
    companyName: '',
    companyType: 'EMPLOYER' as RegisterRequest['companyType'],
    fullName: '',
    email: '',
    password: '',
  });
  const errors = fieldErrors(error, t);

  useEffect(() => {
    document.title = `${t('auth.register.title')} · TalentHub`;
  }, [t]);

  const field = (name: 'companyName' | 'fullName' | 'email' | 'password') => ({
    name,
    required: true,
    value: form[name],
    onChange: (e: { target: { value: string } }) => setForm((f) => ({ ...f, [name]: e.target.value })),
    error: Boolean(errors[name]),
    helperText: errors[name],
  });

  const submit = (event: FormEvent) => {
    event.preventDefault();
    void register({
      ...form,
      locale: (i18n.resolvedLanguage ?? 'fr') as Locale,
      timezone: Intl.DateTimeFormat().resolvedOptions().timeZone,
    });
  };

  const complete = form.companyName && form.fullName && form.email && form.password.length >= 10;

  return (
    <AuthLayout>
      <Typography variant="h1">{t('auth.register.title')}</Typography>
      <Typography color="text.secondary" sx={{ mt: 1, mb: 3 }}>
        {t('auth.register.subtitle')}
      </Typography>
      <Box component="form" onSubmit={submit} noValidate sx={{ display: 'grid', gap: 2 }}>
        {error && <Alert severity="error">{errorMessage(error, t)}</Alert>}
        <Box>
          <Typography id="company-type" variant="subtitle2" sx={{ mb: 0.75 }}>
            {t('auth.register.type')}
          </Typography>
          <ToggleButtonGroup
            exclusive
            fullWidth
            size="small"
            color="primary"
            aria-labelledby="company-type"
            value={form.companyType}
            onChange={(_, value: RegisterRequest['companyType'] | null) =>
              value && setForm((f) => ({ ...f, companyType: value }))
            }
          >
            <ToggleButton value="EMPLOYER">{t('auth.register.employer')}</ToggleButton>
            <ToggleButton value="AGENCY">{t('auth.register.agency')}</ToggleButton>
          </ToggleButtonGroup>
        </Box>
        <TextField label={t('auth.register.company')} autoComplete="organization" {...field('companyName')} />
        <TextField label={t('auth.register.fullName')} autoComplete="name" {...field('fullName')} />
        <TextField
          label={t('auth.email')}
          type="email"
          autoComplete="email"
          slotProps={{ htmlInput: { dir: 'ltr' } }}
          {...field('email')}
        />
        <PasswordField
          label={t('auth.password')}
          autoComplete="new-password"
          {...field('password')}
          helperText={errors.password ?? t('auth.passwordHint')}
        />
        <Button type="submit" variant="contained" size="large" loading={isLoading} disabled={!complete}>
          {t('auth.register.submit')}
        </Button>
      </Box>
      <Typography sx={{ mt: 3 }} color="text.secondary">
        {t('auth.register.haveAccount')}{' '}
        <Link component={RouterLink} to="/connexion" sx={{ whiteSpace: 'nowrap' }}>
          {t('auth.register.login')}
        </Link>
      </Typography>
    </AuthLayout>
  );
}
