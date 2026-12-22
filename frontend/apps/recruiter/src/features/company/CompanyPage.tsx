import Alert from '@mui/material/Alert';
import Autocomplete from '@mui/material/Autocomplete';
import Box from '@mui/material/Box';
import Button from '@mui/material/Button';
import LinearProgress from '@mui/material/LinearProgress';
import MenuItem from '@mui/material/MenuItem';
import TextField from '@mui/material/TextField';
import Typography from '@mui/material/Typography';
import { useState, type FormEvent, type ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import { useCompanyQuery, useUpdateCompanyMutation } from '../../api/api';
import { errorMessage, fieldErrors } from '../../api/errors';
import type { Company, Locale } from '../../api/types';
import { useAppSelector } from '../../app/store';
import { LANGUAGES } from '../../i18n';
import { PageHeader } from '../../ui/PageHeader';
import { useToast } from '../../ui/Toast';

export function CompanyPage() {
  const { t } = useTranslation();
  const { data: company, isLoading, error } = useCompanyQuery();

  return (
    <>
      <PageHeader title={t('company.title')} />
      {isLoading && <LinearProgress aria-label={t('common.loading')} />}
      {error && <Alert severity="error">{errorMessage(error, t)}</Alert>}
      {company && <CompanyForm key={company.id} company={company} />}
    </>
  );
}

function Section({ title, children }: { title: string; children: ReactNode }) {
  return (
    <Box component="section" sx={{ borderTop: 1, borderColor: 'divider', py: 3, display: 'grid', gap: 2 }}>
      <Typography variant="h2">{title}</Typography>
      {children}
    </Box>
  );
}

function CompanyForm({ company }: { company: Company }) {
  const { t } = useTranslation();
  const toast = useToast();
  const isAdmin = useAppSelector((s) => s.auth.user?.role === 'COMPANY_ADMIN');
  const [updateCompany, { isLoading, error }] = useUpdateCompanyMutation();
  const errors = fieldErrors(error);
  const [form, setForm] = useState({
    name: company.name,
    defaultLocale: company.defaultLocale,
    timezone: company.timezone,
    brandColor: company.brandColor,
    careerDomain: company.careerDomain ?? '',
    careerIntro: company.careerIntro ?? '',
    retentionMonths: String(company.retentionMonths),
  });
  const timeZones = Intl.supportedValuesOf('timeZone');

  const set = (name: keyof typeof form) => (e: { target: { value: string } }) =>
    setForm((f) => ({ ...f, [name]: e.target.value }));

  const submit = async (event: FormEvent) => {
    event.preventDefault();
    const result = await updateCompany({
      ...form,
      defaultLocale: form.defaultLocale as Locale,
      careerDomain: form.careerDomain || null,
      careerIntro: form.careerIntro || null,
      retentionMonths: Number(form.retentionMonths),
    });
    if (!result.error) toast(t('company.saved'));
  };

  return (
    <Box component="form" onSubmit={(e: FormEvent) => void submit(e)} noValidate sx={{ maxWidth: 640 }}>
      {!isAdmin && (
        <Alert severity="info" sx={{ mb: 2 }}>
          {t('company.adminOnly')}
        </Alert>
      )}
      <Box component="fieldset" disabled={!isAdmin} sx={{ border: 0, m: 0, p: 0, minWidth: 0 }}>
        <Section title={t('company.identity')}>
          <TextField
            label={t('company.name')}
            value={form.name}
            onChange={set('name')}
            error={Boolean(errors.name)}
            helperText={errors.name}
            required
          />
          <Box sx={{ display: 'grid', gap: 2, gridTemplateColumns: { sm: '1fr 1fr' } }}>
            <TextField select label={t('company.defaultLocale')} value={form.defaultLocale} onChange={set('defaultLocale')}>
              {LANGUAGES.map((language) => (
                <MenuItem key={language.code} value={language.code}>
                  {language.label}
                </MenuItem>
              ))}
            </TextField>
            <Autocomplete
              disableClearable
              disabled={!isAdmin}
              options={timeZones.includes(form.timezone) ? timeZones : [form.timezone, ...timeZones]}
              value={form.timezone}
              onChange={(_, value) => setForm((f) => ({ ...f, timezone: value }))}
              renderInput={(params) => <TextField {...params} label={t('company.timezone')} />}
            />
          </Box>
        </Section>

        <Section title={t('company.career')}>
          <Typography variant="body2" color="text.secondary">
            {t('company.slug', { slug: company.slug })}
          </Typography>
          <Box sx={{ display: 'flex', gap: 1.5, alignItems: 'flex-start' }}>
            <Box
              component="input"
              type="color"
              aria-label={t('company.brandColor')}
              value={form.brandColor}
              onChange={set('brandColor')}
              sx={{ width: 48, height: 40, p: 0.25, border: 1, borderColor: 'divider', borderRadius: 1, bgcolor: 'background.paper' }}
            />
            <TextField
              label={t('company.brandColor')}
              value={form.brandColor}
              onChange={set('brandColor')}
              error={Boolean(errors.brandColor)}
              helperText={errors.brandColor ?? t('company.brandColorHint')}
              slotProps={{ htmlInput: { dir: 'ltr', maxLength: 7 } }}
            />
          </Box>
          <TextField
            label={t('company.careerIntro')}
            value={form.careerIntro}
            onChange={set('careerIntro')}
            multiline
            minRows={4}
            slotProps={{ htmlInput: { maxLength: 2000 } }}
          />
          <TextField
            label={t('company.careerDomain')}
            value={form.careerDomain}
            onChange={set('careerDomain')}
            error={Boolean(errors.careerDomain)}
            helperText={errors.careerDomain ?? t('company.careerDomainHint')}
            slotProps={{ htmlInput: { dir: 'ltr' } }}
          />
        </Section>

        <Section title={t('company.data')}>
          <TextField
            label={t('company.retention')}
            type="number"
            value={form.retentionMonths}
            onChange={set('retentionMonths')}
            error={Boolean(errors.retentionMonths)}
            helperText={errors.retentionMonths ?? t('company.retentionHint')}
            slotProps={{ htmlInput: { min: 1, max: 60 } }}
            sx={{ maxWidth: 320 }}
          />
        </Section>

        {isAdmin && (
          <Box>
            {error && (
              <Alert severity="error" sx={{ mb: 2 }}>
                {errorMessage(error, t)}
              </Alert>
            )}
            <Button type="submit" variant="contained" loading={isLoading}>
              {t('common.save')}
            </Button>
          </Box>
        )}
      </Box>
    </Box>
  );
}
