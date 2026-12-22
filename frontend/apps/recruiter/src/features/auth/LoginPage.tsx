import Alert from '@mui/material/Alert';
import Box from '@mui/material/Box';
import Button from '@mui/material/Button';
import Link from '@mui/material/Link';
import TextField from '@mui/material/TextField';
import Typography from '@mui/material/Typography';
import { useEffect, useState, type FormEvent } from 'react';
import { useTranslation } from 'react-i18next';
import { Link as RouterLink, useLocation } from 'react-router';
import { useLoginMutation } from '../../api/api';
import { errorMessage } from '../../api/errors';
import { PasswordField } from '../../ui/PasswordField';
import { AuthLayout } from './AuthLayout';

export function LoginPage() {
  const { t } = useTranslation();
  const location = useLocation();
  const [login, { isLoading, error }] = useLoginMutation();
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');

  useEffect(() => {
    document.title = `${t('auth.login.title')} · TalentHub`;
  }, [t]);

  const submit = (event: FormEvent) => {
    event.preventDefault();
    void login({ email, password });
  };

  return (
    <AuthLayout>
      <Typography variant="h1" sx={{ mb: 3 }}>
        {t('auth.login.title')}
      </Typography>
      <Box component="form" onSubmit={submit} noValidate sx={{ display: 'grid', gap: 2 }}>
        {error && <Alert severity="error">{errorMessage(error, t)}</Alert>}
        <TextField
          label={t('auth.email')}
          type="email"
          name="email"
          autoComplete="email"
          required
          size="medium"
          value={email}
          onChange={(e) => setEmail(e.target.value)}
          slotProps={{ htmlInput: { dir: 'ltr' } }}
        />
        <PasswordField
          label={t('auth.password')}
          name="password"
          autoComplete="current-password"
          required
          size="medium"
          value={password}
          onChange={(e) => setPassword(e.target.value)}
        />
        <Button type="submit" variant="contained" size="large" loading={isLoading} disabled={!email || !password}>
          {t('auth.login.submit')}
        </Button>
      </Box>
      <Typography sx={{ mt: 3 }} color="text.secondary">
        {t('auth.login.noAccount')}{' '}
        <Link component={RouterLink} to="/inscription" state={location.state} sx={{ whiteSpace: 'nowrap' }}>
          {t('auth.login.create')}
        </Link>
      </Typography>
    </AuthLayout>
  );
}
