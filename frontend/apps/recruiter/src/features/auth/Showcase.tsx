import CheckRounded from '@mui/icons-material/CheckRounded';
import Box from '@mui/material/Box';
import Divider from '@mui/material/Divider';
import Typography from '@mui/material/Typography';
import { useTranslation } from 'react-i18next';
import { Highlight } from '../../ui/Highlight';

/** Ce que fait le produit, montré sur un dossier fictif : les preuves du score sont surlignées. */
export function Showcase() {
  const { t } = useTranslation();
  return (
    <Box
      component="aside"
      sx={{
        display: { xs: 'none', md: 'flex' },
        flexDirection: 'column',
        justifyContent: 'center',
        gap: 4,
        p: 6,
        bgcolor: 'background.default',
        borderLeft: 1,
        borderColor: 'divider',
      }}
    >
      <Typography variant="h2" sx={{ fontSize: '2.25rem', fontWeight: 800, maxWidth: 520 }}>
        {t('showcase.title')}
      </Typography>

      <Box sx={{ bgcolor: 'background.paper', border: 1, borderColor: 'divider', borderRadius: 1, maxWidth: 480 }}>
        <Box sx={{ display: 'flex', justifyContent: 'space-between', gap: 2, p: 3 }}>
          <Box>
            <Typography variant="h3" component="p">
              {t('showcase.name')}
            </Typography>
            <Typography variant="body2" color="text.secondary">
              {t('showcase.role')}
            </Typography>
          </Box>
          <Typography variant="body2" color="text.secondary">
            {t('showcase.example')}
          </Typography>
        </Box>
        <Divider />
        <Box sx={{ p: 3 }}>
          <Typography variant="subtitle2" component="p">
            {t('showcase.experienceTitle')}
          </Typography>
          <Typography sx={{ mt: 0.5, lineHeight: 1.9 }}>
            {t('showcase.experience.before')}
            <Highlight delay={350}>{t('showcase.experience.skill1')}</Highlight>
            {t('showcase.experience.middle')}
            <Highlight delay={700}>{t('showcase.experience.skill2')}</Highlight>
            {t('showcase.experience.after')}
            <Highlight delay={1050}>{t('showcase.experience.skill3')}</Highlight>
            {t('showcase.experience.end')}
          </Typography>
        </Box>
        <Divider />
        <Box sx={{ p: 3 }}>
          <Box sx={{ display: 'flex', justifyContent: 'space-between', alignItems: 'baseline', gap: 2 }}>
            <Typography variant="subtitle2" component="p">
              {t('showcase.score')}
            </Typography>
            <Typography sx={{ fontSize: '1.75rem', fontWeight: 800, fontVariantNumeric: 'tabular-nums' }} dir="ltr">
              <Highlight delay={1450}>86</Highlight>
              <Box component="span" sx={{ fontSize: '1rem', fontWeight: 500, color: 'text.secondary' }}>
                {' / 100'}
              </Box>
            </Typography>
          </Box>
          <Box component="ul" sx={{ listStyle: 'none', m: 0, mt: 1.5, p: 0, display: 'grid', gap: 0.75 }}>
            {(['reason1', 'reason2', 'reason3'] as const).map((reason) => (
              <Box component="li" key={reason} sx={{ display: 'flex', gap: 1, alignItems: 'center' }}>
                <CheckRounded fontSize="small" color="success" />
                <Typography variant="body2">{t(`showcase.${reason}`)}</Typography>
              </Box>
            ))}
          </Box>
        </Box>
      </Box>
    </Box>
  );
}
