import Box from '@mui/material/Box';
import Button from '@mui/material/Button';
import Checkbox from '@mui/material/Checkbox';
import FormControlLabel from '@mui/material/FormControlLabel';
import Typography from '@mui/material/Typography';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { usePoolsQuery } from '../../api/api';
import type { Availability, FacetName, FoundCandidate, SearchResult } from '../../api/types';
import { formatNumber } from '../../i18n/format';
import { languageName } from '../offers/labels';
import { FILTER_OF_FACET, type Criteria, type Filter } from './criteria';

/** Ordre naturel des valeurs ; les autres facettes suivent le nombre de candidats. */
const ORDER: Partial<Record<FacetName, string[]>> = {
  experience: ['JUNIOR', 'CONFIRMED', 'SENIOR', 'EXPERT'],
  education: ['DOCTORATE', 'BAC5', 'BAC3', 'BAC2', 'BAC', 'NONE'],
  availability: ['IMMEDIATE', 'ONE_MONTH', 'THREE_MONTHS', 'LATER'],
};
// Viviers et étiquettes d'abord : c'est le classement que l'équipe a fait elle-même.
const FACETS: FacetName[] = ['pools', 'tags', 'skills', 'cities', 'experience', 'availability', 'education', 'languages'];
const SHOWN = 8;

export function Facets({
  facets,
  criteria,
  onToggle,
}: {
  facets: SearchResult['facets'];
  criteria: Criteria;
  onToggle: (filter: Filter, value: string) => void;
}) {
  return (
    <Box sx={{ display: 'grid', gap: 3 }}>
      {FACETS.map((name) => (
        <Facet
          key={name}
          name={name}
          values={facets[name]}
          selected={criteria.selected[FILTER_OF_FACET[name]]}
          onToggle={(value) => onToggle(FILTER_OF_FACET[name], value)}
        />
      ))}
    </Box>
  );
}

function Facet({
  name,
  values,
  selected,
  onToggle,
}: {
  name: FacetName;
  values: { value: string; count: number }[];
  selected: string[];
  onToggle: (value: string) => void;
}) {
  const { t, i18n } = useTranslation();
  const [all, setAll] = useState(false);
  // Le moteur désigne les viviers par leur identifiant.
  const { data: pools } = usePoolsQuery(undefined, { skip: name !== 'pools' });
  const order = ORDER[name];
  // Une valeur cochée reste affichée même quand plus aucun candidat ne la porte.
  const missing = selected.filter((s) => !values.some((v) => v.value === s)).map((value) => ({ value, count: 0 }));
  const sorted = [...values, ...missing];
  if (order) sorted.sort((a, b) => order.indexOf(a.value) - order.indexOf(b.value));
  if (sorted.length === 0) return null;
  const visible = all ? sorted : sorted.filter((v, i) => i < SHOWN || selected.includes(v.value));

  const label = (value: string) => {
    switch (name) {
      case 'availability':
        return t(`availability.${value as Availability}`);
      case 'education':
        return t(`offers.education.${value as NonNullable<FoundCandidate['education']>}`);
      case 'experience':
        return t(`search.experience.${value as 'JUNIOR'}`);
      case 'languages':
        return languageName(value, i18n.language);
      case 'pools':
        return pools ? (pools.find((pool) => pool.id === value)?.name ?? t('search.deletedPool')) : '…';
      default:
        return value;
    }
  };

  return (
    <Box component="fieldset" sx={{ border: 0, m: 0, p: 0, minWidth: 0 }}>
      <Typography component="legend" variant="h3" sx={{ mb: 0.5, p: 0 }}>
        {t(`search.facets.${name}`)}
      </Typography>
      {visible.map((v) => (
        <FormControlLabel
          key={v.value}
          sx={{ display: 'flex', mx: 0, gap: 0.5, '& .MuiFormControlLabel-label': { flex: 1, minWidth: 0 } }}
          control={
            <Checkbox size="small" sx={{ p: 0.5 }} checked={selected.includes(v.value)} onChange={() => onToggle(v.value)} />
          }
          label={
            <Box sx={{ display: 'flex', justifyContent: 'space-between', gap: 1 }}>
              <Typography variant="body2" sx={{ overflowWrap: 'anywhere' }}>
                <bdi>{label(v.value)}</bdi>
              </Typography>
              <Typography variant="body2" color="textSecondary">
                {formatNumber(v.count, i18n.language)}
              </Typography>
            </Box>
          }
        />
      ))}
      {sorted.length > SHOWN && (
        <Button size="small" onClick={() => setAll(!all)} aria-expanded={all} sx={{ mt: 0.5 }}>
          {t(all ? 'search.less' : 'search.more')}
        </Button>
      )}
    </Box>
  );
}
