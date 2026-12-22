import MenuItem from '@mui/material/MenuItem';
import TextField from '@mui/material/TextField';
import { useTranslation } from 'react-i18next';
import type { Locale } from '../api/types';
import { LANGUAGES, setLanguage } from '../i18n';

export function LanguageSelect() {
  const { t, i18n } = useTranslation();
  return (
    <TextField
      select
      value={i18n.resolvedLanguage ?? 'fr'}
      onChange={(e) => setLanguage(e.target.value as Locale)}
      slotProps={{ htmlInput: { 'aria-label': t('nav.language') }, select: { 'aria-label': t('nav.language') } }}
      sx={{ width: 140 }}
    >
      {LANGUAGES.map((language) => (
        <MenuItem key={language.code} value={language.code} lang={language.code}>
          {language.label}
        </MenuItem>
      ))}
    </TextField>
  );
}
