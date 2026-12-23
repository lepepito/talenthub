import AddRounded from '@mui/icons-material/AddRounded';
import CloseRounded from '@mui/icons-material/CloseRounded';
import Box from '@mui/material/Box';
import Button from '@mui/material/Button';
import Checkbox from '@mui/material/Checkbox';
import FormControlLabel from '@mui/material/FormControlLabel';
import IconButton from '@mui/material/IconButton';
import MenuItem from '@mui/material/MenuItem';
import TextField from '@mui/material/TextField';
import { useTranslation } from 'react-i18next';
import type { LanguageLevel } from '../../api/types';
import { languageName } from './labels';
import { newKey, type OfferForm } from './offerForm';

type Languages = OfferForm['languages'];

const CODES = ['fr', 'ar', 'en', 'es', 'de', 'it', 'zh', 'tzm'];
const LEVELS: LanguageLevel[] = ['A1', 'A2', 'B1', 'B2', 'C1', 'C2', 'NATIVE'];

export function LanguagesField({ value, onChange }: { value: Languages; onChange: (next: Languages) => void }) {
  const { t, i18n } = useTranslation();
  const unused = CODES.filter((code) => !value.some((l) => l.code === code));

  const update = (key: string, patch: Partial<Languages[number]>) =>
    onChange(value.map((l) => (l.key === key ? { ...l, ...patch } : l)));

  return (
    <Box sx={{ display: 'grid', gap: 1.5 }}>
      {value.map((language) => (
        <Box
          key={language.key}
          sx={{ display: 'grid', gap: 1, alignItems: 'center', gridTemplateColumns: { xs: '1fr 1fr auto', sm: '1fr 180px auto auto' } }}
        >
          <TextField
            select
            value={language.code}
            onChange={(e) => update(language.key, { code: e.target.value })}
            slotProps={{ select: { 'aria-label': t('offers.languages.language') } }}
          >
            {[language.code, ...unused].map((code) => (
              <MenuItem key={code} value={code}>
                {languageName(code, i18n.language)}
              </MenuItem>
            ))}
          </TextField>
          <TextField
            select
            value={language.level}
            onChange={(e) => update(language.key, { level: e.target.value as LanguageLevel })}
            slotProps={{ select: { 'aria-label': t('offers.languages.level') } }}
          >
            {LEVELS.map((level) => (
              <MenuItem key={level} value={level}>
                {level === 'NATIVE' ? t('offers.languages.native') : level}
              </MenuItem>
            ))}
          </TextField>
          <FormControlLabel
            control={
              <Checkbox checked={language.required} onChange={(e) => update(language.key, { required: e.target.checked })} />
            }
            label={t('offers.skills.required')}
            sx={{ m: 0, whiteSpace: 'nowrap', gridColumn: { xs: '1 / 3', sm: 'auto' } }}
          />
          <IconButton
            onClick={() => onChange(value.filter((l) => l.key !== language.key))}
            aria-label={t('offers.skills.remove', { name: languageName(language.code, i18n.language) })}
          >
            <CloseRounded fontSize="small" />
          </IconButton>
        </Box>
      ))}
      {unused.length > 0 && (
        <Box>
          <Button
            startIcon={<AddRounded />}
            onClick={() => onChange([...value, { key: newKey(), code: unused[0]!, level: 'B2', required: false }])}
          >
            {t('offers.languages.add')}
          </Button>
        </Box>
      )}
    </Box>
  );
}
