import AddRounded from '@mui/icons-material/AddRounded';
import CloseRounded from '@mui/icons-material/CloseRounded';
import Alert from '@mui/material/Alert';
import Autocomplete from '@mui/material/Autocomplete';
import Box from '@mui/material/Box';
import Button from '@mui/material/Button';
import Dialog from '@mui/material/Dialog';
import DialogActions from '@mui/material/DialogActions';
import DialogContent from '@mui/material/DialogContent';
import DialogTitle from '@mui/material/DialogTitle';
import IconButton from '@mui/material/IconButton';
import MenuItem from '@mui/material/MenuItem';
import TextField from '@mui/material/TextField';
import Typography from '@mui/material/Typography';
import { useState, type FormEvent } from 'react';
import { useTranslation } from 'react-i18next';
import { useCorrectCvAnalysisMutation } from '../../api/api';
import { errorMessage } from '../../api/errors';
import type { ApplicationDetail, CvAnalysis, CvLanguage, EducationLevel, LanguageLevel } from '../../api/types';
import { useToast } from '../../ui/Toast';
import { languageName } from '../offers/labels';
import { levelName } from './format';
import { useSkillOptions } from './useSkillOptions';

const EDUCATION: EducationLevel[] = ['BAC', 'BAC2', 'BAC3', 'BAC5', 'DOCTORATE'];
const LEVELS: LanguageLevel[] = ['A1', 'A2', 'B1', 'B2', 'C1', 'C2', 'NATIVE'];
const CODES = ['ar', 'fr', 'en', 'es', 'de', 'it', 'zh', 'tzm'];

interface Props {
  application: ApplicationDetail;
  analysis: CvAnalysis;
  onClose: () => void;
}

export function CvCorrectionDialog({ application, analysis, onClose }: Props) {
  const { t, i18n } = useTranslation();
  const toast = useToast();
  const { profile } = analysis;
  const [correct, { isLoading, error }] = useCorrectCvAnalysisMutation();
  const { names, filterOptions } = useSkillOptions();
  const months = profile.experienceMonths;
  const [form, setForm] = useState({
    years: months === null ? '' : String(Math.floor(months / 12)),
    months: months === null ? '' : String(months % 12),
    educationLevel: profile.educationLevel ?? '',
    city: profile.city ?? application.candidate.city ?? '',
    skills: profile.skills.map((skill) => skill.name),
    languages: profile.languages,
  });

  const set = <K extends keyof typeof form>(key: K, value: (typeof form)[K]) => setForm((f) => ({ ...f, [key]: value }));
  const setLanguage = (index: number, patch: Partial<CvLanguage>) =>
    set('languages', form.languages.map((l, i) => (i === index ? { ...l, ...patch } : l)));
  const unused = CODES.filter((code) => !form.languages.some((l) => l.code === code));

  const submit = async (event: FormEvent) => {
    event.preventDefault();
    const typed = form.years !== '' || form.months !== '';
    const result = await correct({
      offerId: application.offerId,
      id: application.id,
      correction: {
        experienceMonths: typed ? Number(form.years || 0) * 12 + Number(form.months || 0) : null,
        educationLevel: (form.educationLevel || null) as EducationLevel | null,
        city: form.city,
        skills: form.skills,
        languages: form.languages,
      },
    });
    if (result.error) return;
    toast(t('cv.form.saved'));
    onClose();
  };

  return (
    <Dialog open onClose={onClose} fullWidth maxWidth="sm" aria-labelledby="cv-correction-title">
      <Box component="form" onSubmit={(e: FormEvent) => void submit(e)} noValidate>
        <DialogTitle id="cv-correction-title">{t('cv.form.title')}</DialogTitle>
        <DialogContent sx={{ display: 'grid', gap: 2, pt: '8px !important' }}>
          {error && <Alert severity="error">{errorMessage(error, t)}</Alert>}
          <Typography variant="body2" color="text.secondary">
            {t('cv.form.hint')}
          </Typography>
          <Box sx={{ display: 'grid', gap: 2, gridTemplateColumns: { xs: '1fr 1fr', sm: '1fr 1fr 2fr' } }}>
            <TextField
              label={t('cv.form.years')}
              type="number"
              value={form.years}
              onChange={(e) => set('years', e.target.value)}
              slotProps={{ htmlInput: { min: 0, max: 50 } }}
            />
            <TextField
              label={t('cv.form.months')}
              type="number"
              value={form.months}
              onChange={(e) => set('months', e.target.value)}
              slotProps={{ htmlInput: { min: 0, max: 11 } }}
            />
            <TextField
              select
              label={t('cv.form.education')}
              value={form.educationLevel}
              onChange={(e) => set('educationLevel', e.target.value as EducationLevel | '')}
              sx={{ gridColumn: { xs: '1 / -1', sm: 'auto' } }}
            >
              {!profile.educationLevel && <MenuItem value="">{t('cv.form.unknownLevel')}</MenuItem>}
              {EDUCATION.map((level) => (
                <MenuItem key={level} value={level}>
                  {t(`offers.education.${level}`)}
                </MenuItem>
              ))}
            </TextField>
          </Box>
          <TextField label={t('cv.form.city')} value={form.city} onChange={(e) => set('city', e.target.value)} slotProps={{ htmlInput: { maxLength: 80 } }} />
          <Autocomplete
            multiple
            freeSolo
            options={names.filter((name) => !form.skills.includes(name))}
            filterOptions={filterOptions}
            value={form.skills}
            onChange={(_, value) => set('skills', value)}
            renderInput={(params) => (
              <TextField {...params} label={t('cv.form.skills')} helperText={t('cv.form.skillsHint')} />
            )}
          />
          {form.languages.map((language, index) => (
            <Box key={language.code} sx={{ display: 'grid', gap: 1, gridTemplateColumns: '1fr 1fr auto', alignItems: 'center' }}>
              <TextField select label={t('cv.form.language')} value={language.code} onChange={(e) => setLanguage(index, { code: e.target.value })}>
                {[language.code, ...unused].map((code) => (
                  <MenuItem key={code} value={code}>
                    {languageName(code, i18n.language)}
                  </MenuItem>
                ))}
              </TextField>
              <TextField
                select
                label={t('cv.form.level')}
                value={language.level ?? ''}
                onChange={(e) => setLanguage(index, { level: (e.target.value || null) as LanguageLevel | null })}
                slotProps={{ select: { displayEmpty: true }, inputLabel: { shrink: true } }}
              >
                <MenuItem value="">{t('cv.form.unknownLevel')}</MenuItem>
                {LEVELS.map((level) => (
                  <MenuItem key={level} value={level}>
                    {levelName(level, t)}
                  </MenuItem>
                ))}
              </TextField>
              <IconButton
                aria-label={t('cv.form.remove', { name: languageName(language.code, i18n.language) })}
                onClick={() => set('languages', form.languages.filter((_, i) => i !== index))}
              >
                <CloseRounded fontSize="small" />
              </IconButton>
            </Box>
          ))}
          {unused.length > 0 && (
            <Button
              startIcon={<AddRounded />}
              onClick={() => set('languages', [...form.languages, { code: unused[0]!, level: null }])}
              sx={{ justifySelf: 'start' }}
            >
              {t('cv.form.addLanguage')}
            </Button>
          )}
        </DialogContent>
        <DialogActions sx={{ px: 3, pb: 2.5 }}>
          <Button color="secondary" onClick={onClose}>
            {t('common.cancel')}
          </Button>
          <Button type="submit" variant="contained" loading={isLoading}>
            {t('common.save')}
          </Button>
        </DialogActions>
      </Box>
    </Dialog>
  );
}
