import Alert from '@mui/material/Alert';
import Box from '@mui/material/Box';
import Button from '@mui/material/Button';
import Dialog from '@mui/material/Dialog';
import DialogActions from '@mui/material/DialogActions';
import DialogContent from '@mui/material/DialogContent';
import DialogTitle from '@mui/material/DialogTitle';
import MenuItem from '@mui/material/MenuItem';
import TextField from '@mui/material/TextField';
import Typography from '@mui/material/Typography';
import { useId, useState, type FormEvent } from 'react';
import { useTranslation } from 'react-i18next';
import { useLetterTemplatesQuery, usePreviewLetterMutation, useSaveLetterMutation } from '../../api/api';
import { errorMessage } from '../../api/errors';
import type { Letter, LetterTerms, Locale } from '../../api/types';
import { LANGUAGES } from '../../i18n';
import { useToast } from '../../ui/Toast';

interface Props {
  applicationId: string;
  /** Brouillon à reprendre ; nul pour une nouvelle lettre. */
  letter: Letter | null;
  defaults: LetterTerms;
  onClose: () => void;
}

/**
 * Deux temps : les conditions remplissent un modèle, puis le texte obtenu se relit et se retouche
 * avant d'être enregistré.
 */
export function LetterDialog({ applicationId, letter, defaults, onClose }: Props) {
  const { t } = useTranslation();
  const toast = useToast();
  const titleId = useId();
  const { data: templates = [] } = useLetterTemplatesQuery();
  const [preview, { isLoading: previewing, error: previewError }] = usePreviewLetterMutation();
  const [save, { isLoading: saving, error: saveError }] = useSaveLetterMutation();
  const [terms, setTerms] = useState(defaults);
  const [salary, setSalary] = useState(defaults.salary ? String(defaults.salary) : '');
  // Nul tant qu'on saisit les conditions.
  const [text, setText] = useState<string | null>(letter?.content ?? null);
  const [respondBy, setRespondBy] = useState(letter?.respondBy ?? defaults.respondBy);
  const [locale, setLocale] = useState<Locale>(letter?.locale ?? defaults.locale);
  const choices = templates.filter((item) => item.locale === terms.locale);
  const complete = terms.startDate && salary && terms.respondBy && terms.signatoryName.trim();
  const written = { dir: locale === 'ar' ? 'rtl' : 'ltr', lang: locale };
  const error = previewError ?? saveError;

  const set = <K extends keyof LetterTerms>(key: K, value: LetterTerms[K]) => setTerms({ ...terms, [key]: value });

  const submit = async (event: FormEvent) => {
    event.preventDefault();
    if (text === null) {
      if (!complete) return;
      const result = await preview({ applicationId, terms: { ...terms, salary: Number(salary) } });
      if (!result.error) {
        setText(result.data.content);
        setRespondBy(terms.respondBy);
        setLocale(terms.locale);
      }
      return;
    }
    const result = await save({ applicationId, id: letter?.id ?? null, locale, content: text, respondBy });
    if (!result.error) {
      toast(t('hiring.letter.saved'));
      onClose();
    }
  };

  const date = (value: string, key: 'startDate' | 'respondBy', label: string) => (
    <TextField
      type="date"
      label={label}
      value={value}
      onChange={(e) => set(key, e.target.value)}
      slotProps={{ inputLabel: { shrink: true } }}
      required
    />
  );

  return (
    <Dialog open onClose={onClose} fullWidth maxWidth="sm" aria-labelledby={titleId}>
      <Box component="form" noValidate onSubmit={(e: FormEvent) => void submit(e)}>
        <DialogTitle id={titleId}>{t('hiring.letter.title')}</DialogTitle>
        <DialogContent sx={{ display: 'grid', gap: 2, pt: '8px !important' }}>
          {error !== undefined && <Alert severity="error">{errorMessage(error, t)}</Alert>}
          {text === null ? (
            <Box sx={{ display: 'grid', gap: 2, gridTemplateColumns: { sm: '1fr 1fr' } }}>
              <TextField
                select
                label={t('hiring.letter.language')}
                value={terms.locale}
                onChange={(e) => setTerms({ ...terms, locale: e.target.value as Locale, templateId: null })}
              >
                {LANGUAGES.map((language) => (
                  <MenuItem key={language.code} value={language.code}>
                    {language.label}
                  </MenuItem>
                ))}
              </TextField>
              <TextField
                select
                label={t('hiring.letter.template')}
                value={choices.some((item) => item.id === terms.templateId) ? (terms.templateId ?? '') : ''}
                onChange={(e) => set('templateId', e.target.value || null)}
                slotProps={{ select: { displayEmpty: true }, inputLabel: { shrink: true } }}
              >
                {choices.map((item) => (
                  <MenuItem key={item.id ?? 'built-in'} value={item.id ?? ''}>
                    <bdi>{item.name}</bdi>
                  </MenuItem>
                ))}
              </TextField>
              <Box sx={{ display: 'grid', gap: 2, gridColumn: '1 / -1', gridTemplateColumns: { sm: '2fr 1fr 1.4fr' } }}>
                <TextField
                  label={t('hiring.letter.salary')}
                  value={salary}
                  onChange={(e) => setSalary(e.target.value.replace(/\D/g, '').slice(0, 9))}
                  required
                  slotProps={{ htmlInput: { inputMode: 'numeric', dir: 'ltr' } }}
                />
                <TextField
                  label={t('hiring.letter.currency')}
                  value={terms.currency}
                  onChange={(e) => set('currency', e.target.value.toUpperCase().slice(0, 3))}
                  slotProps={{ htmlInput: { dir: 'ltr' } }}
                />
                <TextField
                  select
                  label={t('hiring.letter.periodLabel')}
                  value={terms.period}
                  onChange={(e) => set('period', e.target.value as LetterTerms['period'])}
                >
                  <MenuItem value="MONTH">{t('hiring.letter.period.MONTH')}</MenuItem>
                  <MenuItem value="YEAR">{t('hiring.letter.period.YEAR')}</MenuItem>
                </TextField>
              </Box>
              {date(terms.startDate, 'startDate', t('hiring.letter.startDate'))}
              {date(terms.respondBy, 'respondBy', t('hiring.letter.respondBy'))}
              <TextField
                label={t('hiring.letter.location')}
                value={terms.location}
                onChange={(e) => set('location', e.target.value)}
                slotProps={{ htmlInput: { maxLength: 200, dir: 'auto' } }}
              />
              <TextField
                label={t('hiring.letter.trialPeriod')}
                value={terms.trialPeriod}
                onChange={(e) => set('trialPeriod', e.target.value)}
                slotProps={{ htmlInput: { maxLength: 200, dir: 'auto' } }}
              />
              <TextField
                label={t('hiring.letter.signatoryName')}
                value={terms.signatoryName}
                onChange={(e) => set('signatoryName', e.target.value)}
                required
                slotProps={{ htmlInput: { maxLength: 120, dir: 'auto' } }}
              />
              <TextField
                label={t('hiring.letter.signatoryRole')}
                value={terms.signatoryRole}
                onChange={(e) => set('signatoryRole', e.target.value)}
                slotProps={{ htmlInput: { maxLength: 120, dir: 'auto' } }}
              />
            </Box>
          ) : (
            <>
              <TextField
                label={t('hiring.letter.content')}
                value={text}
                onChange={(e) => setText(e.target.value)}
                multiline
                minRows={14}
                maxRows={22}
                slotProps={{ htmlInput: { maxLength: 20000, ...written } }}
              />
              <Typography variant="body2" color="textSecondary">
                {t('hiring.letter.syntax')}
              </Typography>
              <TextField
                type="date"
                label={t('hiring.letter.respondBy')}
                value={respondBy}
                onChange={(e) => setRespondBy(e.target.value)}
                slotProps={{ inputLabel: { shrink: true } }}
                sx={{ maxWidth: { sm: 260 } }}
              />
            </>
          )}
        </DialogContent>
        <DialogActions sx={{ px: 3, pb: 2.5, flexWrap: 'wrap', gap: 1 }}>
          {text !== null && !letter && (
            <Button color="secondary" onClick={() => setText(null)} sx={{ marginInlineEnd: 'auto' }}>
              {t('hiring.letter.back')}
            </Button>
          )}
          <Button color="secondary" onClick={onClose}>
            {t('common.cancel')}
          </Button>
          {text === null ? (
            <Button type="submit" variant="contained" loading={previewing} disabled={!complete}>
              {t('hiring.letter.generate')}
            </Button>
          ) : (
            <Button type="submit" variant="contained" loading={saving} disabled={!text.trim() || !respondBy}>
              {t('hiring.letter.save')}
            </Button>
          )}
        </DialogActions>
      </Box>
    </Dialog>
  );
}
