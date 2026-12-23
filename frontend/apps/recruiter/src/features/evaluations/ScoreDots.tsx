import Box from '@mui/material/Box';
import { useTranslation } from 'react-i18next';
import { colors } from '../../app/theme';
import { SCALE } from './rating';

/** Une note sur 4 : le chiffre et quatre crans, comparables d'une colonne à l'autre. */
export function ScoreDots({ score }: { score: number | null }) {
  const { t } = useTranslation();
  if (score === null) {
    return (
      <Box component="span" role="img" aria-label={t('evaluations.notRated')} sx={{ color: 'text.secondary' }}>
        —
      </Box>
    );
  }
  return (
    <Box component="span" role="img" aria-label={t('evaluations.outOf', { score })} sx={{ display: 'inline-flex', alignItems: 'center', gap: 0.75 }}>
      <Box component="span" sx={{ fontWeight: 700, fontVariantNumeric: 'tabular-nums' }}>
        {score}
      </Box>
      <Box component="span" sx={{ display: 'inline-flex', gap: '2px' }}>
        {SCALE.map((step) => (
          <Box
            component="span"
            key={step}
            sx={{ width: 6, height: 12, borderRadius: '2px', bgcolor: step <= score ? colors.ink : colors.rule }}
          />
        ))}
      </Box>
    </Box>
  );
}
