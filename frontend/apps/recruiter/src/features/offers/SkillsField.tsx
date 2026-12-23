import AddRounded from '@mui/icons-material/AddRounded';
import CloseRounded from '@mui/icons-material/CloseRounded';
import Autocomplete from '@mui/material/Autocomplete';
import Box from '@mui/material/Box';
import Button from '@mui/material/Button';
import Checkbox from '@mui/material/Checkbox';
import FormControlLabel from '@mui/material/FormControlLabel';
import IconButton from '@mui/material/IconButton';
import MenuItem from '@mui/material/MenuItem';
import TextField from '@mui/material/TextField';
import { useState, type KeyboardEvent } from 'react';
import { useTranslation } from 'react-i18next';
import { useSkillOptions } from '../matching/useSkillOptions';
import { newKey, type OfferForm } from './offerForm';

type Skills = OfferForm['skills'];

export function SkillsField({ value, onChange }: { value: Skills; onChange: (next: Skills) => void }) {
  const { t } = useTranslation();
  const [name, setName] = useState('');

  const { names, filterOptions } = useSkillOptions();
  const has = (skill: string) => value.some((s) => s.name.toLowerCase() === skill.toLowerCase());

  const add = (chosen: string) => {
    const trimmed = chosen.trim();
    if (!trimmed || has(trimmed)) return;
    onChange([...value, { key: newKey(), name: trimmed, weight: 3, required: false }]);
    setName('');
  };

  // Entrée ajoute la compétence sans envoyer tout le formulaire.
  const onKeyDown = (event: KeyboardEvent) => {
    if (event.key === 'Enter') event.preventDefault();
  };

  const update = (key: string, patch: Partial<Skills[number]>) =>
    onChange(value.map((s) => (s.key === key ? { ...s, ...patch } : s)));

  return (
    <Box sx={{ display: 'grid', gap: 1.5 }}>
      {value.map((skill) => (
        <Box
          key={skill.key}
          sx={{ display: 'grid', gap: 1, alignItems: 'center', gridTemplateColumns: { xs: '1fr auto', sm: '1fr 180px auto auto' } }}
        >
          <TextField
            value={skill.name}
            onChange={(e) => update(skill.key, { name: e.target.value })}
            slotProps={{ htmlInput: { 'aria-label': t('offers.skills.name'), maxLength: 60 } }}
          />
          <TextField
            select
            value={skill.weight}
            onChange={(e) => update(skill.key, { weight: Number(e.target.value) })}
            slotProps={{ select: { 'aria-label': t('offers.skills.weightOf', { name: skill.name }) } }}
            sx={{ gridColumn: { xs: '1', sm: 'auto' } }}
          >
            {[1, 2, 3, 4, 5].map((weight) => (
              <MenuItem key={weight} value={weight}>
                {t(`offers.skills.weights.${weight}`)}
              </MenuItem>
            ))}
          </TextField>
          <FormControlLabel
            control={<Checkbox checked={skill.required} onChange={(e) => update(skill.key, { required: e.target.checked })} />}
            label={t('offers.skills.required')}
            sx={{ m: 0, whiteSpace: 'nowrap' }}
          />
          <IconButton
            onClick={() => onChange(value.filter((s) => s.key !== skill.key))}
            aria-label={t('offers.skills.remove', { name: skill.name })}
          >
            <CloseRounded fontSize="small" />
          </IconButton>
        </Box>
      ))}
      <Box sx={{ display: 'flex', gap: 1 }}>
        {/* Les noms du référentiel sont proposés ; un autre nom reste possible. */}
        <Autocomplete
          freeSolo
          options={names.filter((skill) => !has(skill))}
          filterOptions={filterOptions}
          value={null}
          inputValue={name}
          onInputChange={(_, typed, reason) => reason !== 'reset' && setName(typed)}
          onChange={(_, chosen) => chosen && add(chosen)}
          onKeyDown={onKeyDown}
          renderInput={(params) => <TextField {...params} label={t('offers.skills.add')} />}
          sx={{ flex: 1, maxWidth: 360 }}
        />
        <Button startIcon={<AddRounded />} onClick={() => add(name)} disabled={!name.trim()}>
          {t('common.add')}
        </Button>
      </Box>
    </Box>
  );
}
