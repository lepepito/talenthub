import Box from '@mui/material/Box';
import Typography from '@mui/material/Typography';
import { useTranslation } from 'react-i18next';
import { colors } from '../../app/theme';

/** Adéquation au poste : le nombre, et un trait de surligneur aussi long que le score. */
export function ScoreMark({ score, large = false }: { score: number; large?: boolean }) {
  const { t } = useTranslation();
  const label = t('score.label', { score });
  return (
    <Box component="span" role="img" aria-label={label} title={label} sx={{ display: 'inline-grid', gap: 0.25, width: large ? 72 : 32, flexShrink: 0 }}>
      <Typography
        component="span"
        sx={{ fontWeight: 750, fontSize: large ? '1.75rem' : '0.9375rem', lineHeight: 1.15, textAlign: 'center' }}
      >
        {score}
      </Typography>
      <Box component="span" sx={{ display: 'block', height: large ? 8 : 5, borderRadius: '3px', border: '1px solid rgb(23 28 51 / 0.22)', overflow: 'hidden' }}>
        <Box component="span" sx={{ display: 'block', height: '100%', width: `${score}%`, bgcolor: colors.marker }} />
      </Box>
    </Box>
  );
}
