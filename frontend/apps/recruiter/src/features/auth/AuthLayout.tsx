import Box from '@mui/material/Box';
import type { ReactNode } from 'react';
import { LanguageSelect } from '../../ui/LanguageSelect';
import { Logo } from '../../ui/Logo';
import { Showcase } from './Showcase';

export function AuthLayout({ children }: { children: ReactNode }) {
  return (
    <Box
      sx={{
        minHeight: '100vh',
        display: 'grid',
        gridTemplateColumns: { xs: '1fr', md: 'minmax(420px, 5fr) 6fr' },
        bgcolor: 'background.paper',
      }}
    >
      <Box component="main" sx={{ display: 'flex', flexDirection: 'column', p: { xs: 3, sm: 5 } }}>
        <Box sx={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', gap: 2 }}>
          <Logo />
          <LanguageSelect />
        </Box>
        <Box sx={{ flex: 1, display: 'flex', alignItems: 'center', justifyContent: 'center', py: 5 }}>
          <Box sx={{ width: '100%', maxWidth: 400 }}>{children}</Box>
        </Box>
      </Box>
      <Showcase />
    </Box>
  );
}
