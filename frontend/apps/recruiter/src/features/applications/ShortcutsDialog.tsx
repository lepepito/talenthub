import Box from '@mui/material/Box';
import Dialog from '@mui/material/Dialog';
import DialogContent from '@mui/material/DialogContent';
import DialogTitle from '@mui/material/DialogTitle';
import Typography from '@mui/material/Typography';
import { useTranslation } from 'react-i18next';

const SHORTCUTS: [string[], string][] = [
  [['J', '↓'], 'next'],
  [['K', '↑'], 'previous'],
  [['←', '→'], 'columns'],
  [['O'], 'open'],
  [['X'], 'select'],
  [['A'], 'selectAll'],
  [['1…9'], 'stage'],
  [['R'], 'reject'],
  [['E'], 'message'],
  [['V'], 'view'],
  [['/'], 'search'],
  [['Esc'], 'escape'],
  [['?'], 'help'],
];

export function ShortcutsDialog({ onClose }: { onClose: () => void }) {
  const { t } = useTranslation();
  return (
    <Dialog open onClose={onClose} fullWidth maxWidth="xs" aria-labelledby="shortcuts-title">
      <DialogTitle id="shortcuts-title">{t('applications.shortcuts.title')}</DialogTitle>
      <DialogContent>
        <Box component="dl" sx={{ display: 'grid', gridTemplateColumns: 'max-content 1fr', columnGap: 3, rowGap: 1, m: 0 }}>
          {SHORTCUTS.map(([keys, label]) => (
            <Box key={label} sx={{ display: 'contents' }}>
              <Box component="dt" sx={{ display: 'flex', gap: 0.5 }} dir="ltr">
                {keys.map((key) => (
                  <Box
                    component="kbd"
                    key={key}
                    sx={{ minWidth: 26, px: 0.75, textAlign: 'center', font: 'inherit', fontSize: '0.8125rem', border: 1, borderColor: 'divider', borderBottomWidth: 2, borderRadius: 1 }}
                  >
                    {key}
                  </Box>
                ))}
              </Box>
              <Typography component="dd" variant="body2" sx={{ m: 0 }}>
                {t(`applications.shortcuts.${label}`)}
              </Typography>
            </Box>
          ))}
        </Box>
      </DialogContent>
    </Dialog>
  );
}
