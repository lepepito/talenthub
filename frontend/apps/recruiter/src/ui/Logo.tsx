import Box from '@mui/material/Box';
import Typography from '@mui/material/Typography';

export function Logo({ size = 28 }: { size?: number }) {
  return (
    <Box sx={{ display: 'flex', alignItems: 'center', gap: 1.25 }} dir="ltr">
      <Box component="img" src="/favicon.svg" alt="" sx={{ width: size, height: size }} />
      <Typography component="span" sx={{ fontWeight: 800, fontSize: size * 0.68, letterSpacing: '-0.02em' }}>
        TalentHub
      </Typography>
    </Box>
  );
}
