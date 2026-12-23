import OpenInNewRounded from '@mui/icons-material/OpenInNewRounded';
import Alert from '@mui/material/Alert';
import Autocomplete from '@mui/material/Autocomplete';
import Box from '@mui/material/Box';
import Button from '@mui/material/Button';
import Checkbox from '@mui/material/Checkbox';
import FormControlLabel from '@mui/material/FormControlLabel';
import FormGroup from '@mui/material/FormGroup';
import LinearProgress from '@mui/material/LinearProgress';
import MenuItem from '@mui/material/MenuItem';
import Switch from '@mui/material/Switch';
import TextField from '@mui/material/TextField';
import Typography from '@mui/material/Typography';
import { useState, type FormEvent } from 'react';
import { useTranslation } from 'react-i18next';
import { useCompanyQuery, useCompanySiteQuery, useUpdateCompanyMutation } from '../../api/api';
import { errorMessage, fieldErrors } from '../../api/errors';
import type { Company, Locale } from '../../api/types';
import { useAppSelector } from '../../app/store';
import { LANGUAGES } from '../../i18n';
import { PageHeader } from '../../ui/PageHeader';
import { Section } from '../../ui/Section';
import { useToast } from '../../ui/Toast';
import { DefaultPipeline } from '../pipeline/OfferPipeline';
import { RetentionStatus } from '../privacy/RetentionStatus';
import { ApprovalCircuit } from '../approvals/ApprovalCircuit';
import { Distribution } from './Distribution';
import { LogoField } from './LogoField';

export function CompanyPage() {
  const { t } = useTranslation();
  const { data: company, isLoading, error } = useCompanyQuery();
  const isAdmin = useAppSelector((s) => s.auth.user?.role === 'COMPANY_ADMIN');

  return (
    <>
      <PageHeader title={t('company.title')} />
      {isLoading && <LinearProgress aria-label={t('common.loading')} />}
      {error && <Alert severity="error">{errorMessage(error, t)}</Alert>}
      {company && <CompanyForm key={company.id} company={company} />}
      {company && isAdmin && (
        <Box sx={{ maxWidth: 760, mt: 4 }}>
          <Section title={t('privacy.retention.title')} hint={t('privacy.retention.hint')}>
            <RetentionStatus />
          </Section>
        </Box>
      )}
      {isAdmin && (
        <Box sx={{ maxWidth: 760, mt: 4 }}>
          <ApprovalCircuit />
        </Box>
      )}
      <Box sx={{ maxWidth: 760, mt: 4 }}>
        <Distribution />
      </Box>
      <Box sx={{ maxWidth: 760, mt: 4 }}>
        <Section title={t('pipeline.defaults')} hint={t('pipeline.defaultsHint')}>
          <DefaultPipeline readOnly={!isAdmin} />
        </Section>
      </Box>
    </>
  );
}

function CompanyForm({ company }: { company: Company }) {
  const { t } = useTranslation();
  const toast = useToast();
  const isAdmin = useAppSelector((s) => s.auth.user?.role === 'COMPANY_ADMIN');
  const [updateCompany, { isLoading, error }] = useUpdateCompanyMutation();
  const { data: site } = useCompanySiteQuery();
  const errors = fieldErrors(error, t);
  const [form, setForm] = useState({
    name: company.name,
    defaultLocale: company.defaultLocale,
    timezone: company.timezone,
    brandColor: company.brandColor,
    careerDomain: company.careerDomain ?? '',
    careerIntro: company.careerIntro ?? '',
    retentionMonths: String(company.retentionMonths),
  });
  const [questionnaire, setQuestionnaire] = useState(company.equityQuestionnaire);
  const [languages, setLanguages] = useState<Locale[]>(company.careerLocales);
  const [translations, setTranslations] = useState(company.careerTranslations);
  const defaultLocale = form.defaultLocale as Locale;
  // Quand des langues sont choisies, la langue par défaut en fait toujours partie.
  const selected = languages.length === 0 ? [] : LANGUAGES.map((l) => l.code).filter((c) => c === defaultLocale || languages.includes(c));
  const introLanguages = LANGUAGES.filter((l) => l.code !== defaultLocale && (selected.length === 0 || selected.includes(l.code)));
  const toggle = (code: Locale) =>
    setLanguages((current) => (current.includes(code) ? current.filter((c) => c !== code) : [...current, code]));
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
      equityQuestionnaire: questionnaire,
      careerLocales: selected,
      careerTranslations: Object.fromEntries(
        Object.entries(translations).filter(([code, text]) => code !== defaultLocale && text?.trim()),
      ),
    });
    if (!result.error) toast(t('company.saved'));
  };

  return (
    <Box component="form" onSubmit={(e: FormEvent) => void submit(e)} noValidate sx={{ maxWidth: 760 }}>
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
          <Box sx={{ display: 'flex', flexWrap: 'wrap', alignItems: 'center', gap: 2 }}>
            <Typography variant="body2" color="textSecondary">
              {t('company.slug', { slug: company.slug })}
            </Typography>
            {site && (
              <Button size="small" href={site.url} target="_blank" rel="noreferrer" endIcon={<OpenInNewRounded />}>
                {t('company.viewSite')}
              </Button>
            )}
          </Box>
          <LogoField company={company} disabled={!isAdmin} />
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
          <Box component="fieldset" sx={{ border: 0, m: 0, p: 0 }}>
            <Typography component="legend" variant="subtitle2">
              {t('company.languages')}
            </Typography>
            <FormGroup row>
              {LANGUAGES.map((language) => (
                <FormControlLabel
                  key={language.code}
                  label={language.label}
                  control={
                    <Checkbox
                      checked={selected.includes(language.code)}
                      disabled={!isAdmin || (selected.length > 1 && language.code === defaultLocale)}
                      onChange={() => toggle(language.code)}
                    />
                  }
                />
              ))}
            </FormGroup>
            <Typography variant="body2" color="textSecondary">
              {t('company.languagesHint')}
            </Typography>
          </Box>
          <TextField
            label={t('company.careerIntro')}
            value={form.careerIntro}
            onChange={set('careerIntro')}
            multiline
            minRows={4}
            slotProps={{ htmlInput: { maxLength: 2000, dir: 'auto' } }}
          />
          {introLanguages.map((language) => (
            <TextField
              key={language.code}
              label={t('company.introIn', { language: language.label })}
              value={translations[language.code] ?? ''}
              onChange={(e) => setTranslations((current) => ({ ...current, [language.code]: e.target.value }))}
              multiline
              minRows={2}
              slotProps={{ htmlInput: { maxLength: 2000, dir: 'auto', lang: language.code } }}
            />
          ))}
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
          <Box>
            <FormControlLabel
              control={<Switch checked={questionnaire} onChange={(e) => setQuestionnaire(e.target.checked)} />}
              disabled={!isAdmin}
              label={t('company.equity')}
            />
            <Typography variant="body2" color="textSecondary">
              {t('company.equityHint')}
            </Typography>
          </Box>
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
