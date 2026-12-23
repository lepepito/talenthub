import Alert from '@mui/material/Alert';
import Box from '@mui/material/Box';
import Button from '@mui/material/Button';
import Checkbox from '@mui/material/Checkbox';
import FormControlLabel from '@mui/material/FormControlLabel';
import MenuItem from '@mui/material/MenuItem';
import Tab from '@mui/material/Tab';
import Tabs from '@mui/material/Tabs';
import TextField from '@mui/material/TextField';
import Typography from '@mui/material/Typography';
import { useEffect, useState, type FormEvent, type ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import { useClientsQuery, useUsersQuery } from '../../api/api';
import { errorMessage, fieldErrors } from '../../api/errors';
import { useAppSelector } from '../../app/store';
import type { ContractType, EducationLevel, Locale, OfferData, SalaryPeriod, WorkMode } from '../../api/types';
import { LANGUAGES } from '../../i18n';
import { Section } from '../../ui/Section';
import { LanguagesField } from './LanguagesField';
import { toData, type OfferForm } from './offerForm';
import { QuestionsField } from './QuestionsField';
import { SkillsField } from './SkillsField';

const WORK_MODES: WorkMode[] = ['ONSITE', 'HYBRID', 'REMOTE'];
const CONTRACTS: ContractType[] = ['CDI', 'CDD', 'INTERNSHIP', 'APPRENTICESHIP', 'ANAPEC', 'FREELANCE'];
const EDUCATION: EducationLevel[] = ['NONE', 'BAC', 'BAC2', 'BAC3', 'BAC5', 'DOCTORATE'];
const PERIODS: SalaryPeriod[] = ['MONTH', 'YEAR'];
const CURRENCIES = ['MAD', 'EUR', 'USD'];

interface Props {
  initial: OfferForm;
  version?: number;
  readOnly?: boolean;
  saving: boolean;
  error?: unknown;
  /** Boutons propres à l'état de l'offre ; ils enregistrent d'abord les changements. */
  actions: (save: () => OfferData, dirty: boolean) => ReactNode;
  onSubmit: (data: OfferData) => void;
}

export function OfferEditor({ initial, version, readOnly, saving, error, actions, onSubmit }: Props) {
  const { t } = useTranslation();
  const [form, setForm] = useState(initial);
  const [dirty, setDirty] = useState(false);
  const [textLocale, setTextLocale] = useState<Locale>(initial.language);
  const { data: users = [] } = useUsersQuery();
  const agency = useAppSelector((s) => s.auth.company?.type === 'AGENCY');
  const { data: clients = [] } = useClientsQuery(undefined, { skip: !agency });
  const errors = fieldErrors(error, t);
  const members = users.filter((u) => u.active);
  // Tant que l'équipe n'est pas chargée, la liste reste vide sans perdre la valeur choisie.
  const memberValue = (id: string) => (members.some((u) => u.id === id) ? id : '');

  // Prévenir avant de fermer l'onglet avec des changements non enregistrés.
  useEffect(() => {
    if (!dirty) return;
    const warn = (event: BeforeUnloadEvent) => event.preventDefault();
    window.addEventListener('beforeunload', warn);
    return () => window.removeEventListener('beforeunload', warn);
  }, [dirty]);

  const patch = (changes: Partial<OfferForm>) => {
    setForm((f) => ({ ...f, ...changes }));
    setDirty(true);
  };
  const field = (name: keyof OfferForm) => ({
    value: form[name] as string,
    onChange: (e: { target: { value: string } }) => patch({ [name]: e.target.value } as Partial<OfferForm>),
    error: Boolean(errors[name]),
    helperText: errors[name],
  });
  const text = form.texts[textLocale];
  const setText = (changes: Partial<typeof text>) =>
    patch({ texts: { ...form.texts, [textLocale]: { ...text, ...changes } } });
  const isMain = textLocale === form.language;
  // Sens d'écriture et langue du texte saisi, distincts de ceux de l'interface.
  const written = { dir: textLocale === 'ar' ? 'rtl' : 'ltr', lang: textLocale };

  const data = () => toData(form, version);
  const submit = (event: FormEvent) => {
    event.preventDefault();
    onSubmit(data());
  };

  return (
    <Box component="form" onSubmit={submit} noValidate sx={{ maxWidth: 760 }}>
      <Box component="fieldset" disabled={readOnly} sx={{ border: 0, m: 0, p: 0, minWidth: 0 }}>
        <Section title={t('offers.sections.ad')} hint={t('offers.sections.adHint')}>
          <TextField
            select
            label={t('offers.fields.language')}
            value={form.language}
            onChange={(e) => {
              patch({ language: e.target.value as Locale });
              setTextLocale(e.target.value as Locale);
            }}
            sx={{ maxWidth: 240 }}
          >
            {LANGUAGES.map((language) => (
              <MenuItem key={language.code} value={language.code}>
                {language.label}
              </MenuItem>
            ))}
          </TextField>
          <Tabs value={textLocale} onChange={(_, value: Locale) => setTextLocale(value)} aria-label={t('offers.fields.versions')}>
            {LANGUAGES.map((language) => (
              <Tab
                key={language.code}
                value={language.code}
                label={
                  language.code === form.language
                    ? language.label
                    : t(form.texts[language.code].title ? 'offers.fields.translated' : 'offers.fields.untranslated', {
                        language: language.label,
                      })
                }
              />
            ))}
          </Tabs>
          <Box sx={{ display: 'grid', gap: 2 }}>
            <TextField
              label={t('offers.fields.title')}
              required={isMain}
              value={text.title}
              onChange={(e) => setText({ title: e.target.value })}
              error={isMain && Boolean(errors.title)}
              helperText={isMain ? errors.title : undefined}
              slotProps={{ htmlInput: { maxLength: 150, ...written } }}
            />
            <TextField
              label={t('offers.fields.summary')}
              helperText={t('offers.fields.summaryHint')}
              value={text.summary}
              onChange={(e) => setText({ summary: e.target.value })}
              slotProps={{ htmlInput: { maxLength: 300, ...written } }}
            />
            <TextField
              label={t('offers.fields.description')}
              helperText={t('offers.fields.descriptionHint')}
              value={text.description}
              onChange={(e) => setText({ description: e.target.value })}
              multiline
              minRows={10}
              slotProps={{ htmlInput: { maxLength: 20000, ...written } }}
            />
          </Box>
        </Section>

        <Section title={t('offers.sections.job')}>
          <Box sx={{ display: 'grid', gap: 2, gridTemplateColumns: { sm: '1fr 1fr' } }}>
            {agency && (
              <TextField
                select
                label={t('offers.fields.client')}
                {...field('clientId')}
                value={clients.some((c) => c.id === form.clientId) ? form.clientId : ''}
                slotProps={{ select: { displayEmpty: true }, inputLabel: { shrink: true } }}
                sx={{ gridColumn: { sm: '1 / -1' } }}
              >
                <MenuItem value="">{t('offers.fields.noClient')}</MenuItem>
                {clients.map((client) => (
                  <MenuItem key={client.id} value={client.id}>
                    <bdi>{client.name}</bdi>
                  </MenuItem>
                ))}
              </TextField>
            )}
            <TextField label={t('offers.fields.department')} {...field('department')} />
            <TextField select label={t('offers.fields.workMode')} {...field('workMode')}>
              {WORK_MODES.map((mode) => (
                <MenuItem key={mode} value={mode}>
                  {t(`offers.workMode.${mode}`)}
                </MenuItem>
              ))}
            </TextField>
            <TextField label={t('offers.fields.city')} {...field('city')} />
            <TextField select label={t('offers.fields.contract')} {...field('contractType')}>
              {CONTRACTS.map((contract) => (
                <MenuItem key={contract} value={contract}>
                  {t(`offers.contract.${contract}`)}
                </MenuItem>
              ))}
            </TextField>
            {form.contractType !== 'CDI' && (
              <TextField
                label={t('offers.fields.duration')}
                type="number"
                {...field('durationMonths')}
                slotProps={{ htmlInput: { min: 1, max: 120 } }}
              />
            )}
          </Box>
        </Section>

        <Section title={t('offers.sections.profile')} hint={t('offers.sections.profileHint')}>
          <Typography variant="h3" component="h3">
            {t('offers.fields.skills')}
          </Typography>
          <SkillsField value={form.skills} onChange={(skills) => patch({ skills })} />
          <Typography variant="h3" component="h3" sx={{ mt: 1 }}>
            {t('offers.fields.languages')}
          </Typography>
          <LanguagesField value={form.languages} onChange={(languages) => patch({ languages })} />
          <Box sx={{ display: 'grid', gap: 2, gridTemplateColumns: { sm: '1fr 1fr' }, mt: 1 }}>
            <TextField
              label={t('offers.fields.experience')}
              type="number"
              {...field('minExperienceYears')}
              slotProps={{ htmlInput: { min: 0, max: 50 } }}
            />
            <TextField select label={t('offers.fields.education')} {...field('educationLevel')}>
              {EDUCATION.map((level) => (
                <MenuItem key={level} value={level}>
                  {t(`offers.education.${level}`)}
                </MenuItem>
              ))}
            </TextField>
          </Box>
        </Section>

        <Section title={t('offers.sections.salary')}>
          <Box sx={{ display: 'grid', gap: 2, gridTemplateColumns: { xs: '1fr 1fr', sm: '1fr 1fr 110px 150px' } }}>
            <TextField
              label={t('offers.fields.salaryMin')}
              type="number"
              {...field('salaryMin')}
              slotProps={{ htmlInput: { min: 0 } }}
            />
            <TextField
              label={t('offers.fields.salaryMax')}
              type="number"
              {...field('salaryMax')}
              slotProps={{ htmlInput: { min: 0 } }}
            />
            <TextField select label={t('offers.fields.currency')} {...field('salaryCurrency')}>
              {CURRENCIES.map((currency) => (
                <MenuItem key={currency} value={currency}>
                  {currency}
                </MenuItem>
              ))}
            </TextField>
            <TextField select label={t('offers.fields.period')} {...field('salaryPeriod')}>
              {PERIODS.map((period) => (
                <MenuItem key={period} value={period}>
                  {t(`offers.period.${period}`)}
                </MenuItem>
              ))}
            </TextField>
          </Box>
          <FormControlLabel
            control={<Checkbox checked={form.salaryPublic} onChange={(e) => patch({ salaryPublic: e.target.checked })} />}
            label={t('offers.fields.salaryPublic')}
          />
        </Section>

        <Section title={t('offers.sections.questions')} hint={t('offers.sections.questionsHint')}>
          <QuestionsField value={form.questions} onChange={(questions) => patch({ questions })} />
        </Section>

        <Section title={t('offers.sections.team')}>
          <Box sx={{ display: 'grid', gap: 2, gridTemplateColumns: { sm: '1fr 1fr' } }}>
            <TextField
              select
              label={t('offers.fields.recruiter')}
              {...field('recruiterId')}
              value={memberValue(form.recruiterId)}
            >
              {members
                .filter((u) => u.role !== 'HIRING_MANAGER')
                .map((u) => (
                  <MenuItem key={u.id} value={u.id}>
                    {u.fullName}
                  </MenuItem>
                ))}
            </TextField>
            <TextField
              select
              label={t('offers.fields.manager')}
              {...field('managerId')}
              value={memberValue(form.managerId)}
              slotProps={{ select: { displayEmpty: true }, inputLabel: { shrink: true } }}
            >
              <MenuItem value="">{t('offers.fields.nobody')}</MenuItem>
              {members.map((u) => (
                <MenuItem key={u.id} value={u.id}>
                  {u.fullName}
                </MenuItem>
              ))}
            </TextField>
            <TextField
              label={t('offers.fields.closesOn')}
              type="date"
              {...field('closesOn')}
              helperText={errors.closesOn ?? t('offers.fields.closesOnHint')}
              slotProps={{ inputLabel: { shrink: true } }}
            />
          </Box>
        </Section>
      </Box>

      <Box
        sx={{
          position: 'sticky',
          bottom: 0,
          zIndex: 2,
          bgcolor: 'background.default',
          borderTop: 1,
          borderColor: 'divider',
          py: 2,
          display: 'grid',
          gap: 1.5,
        }}
      >
        {error !== undefined && <Alert severity="error">{errorMessage(error, t)}</Alert>}
        <Box sx={{ display: 'flex', flexWrap: 'wrap', gap: 1, alignItems: 'center' }}>
          {!readOnly && (
            <Button type="submit" variant="outlined" loading={saving}>
              {t('common.save')}
            </Button>
          )}
          {actions(data, dirty)}
          {dirty && (
            <Typography variant="body2" color="textSecondary" role="status">
              {t('offers.unsaved')}
            </Typography>
          )}
        </Box>
      </Box>
    </Box>
  );
}
