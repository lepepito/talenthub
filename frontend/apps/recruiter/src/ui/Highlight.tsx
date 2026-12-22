import Box from '@mui/material/Box';
import { keyframes } from '@mui/material/styles';
import type { ReactNode } from 'react';
import { colors } from '../app/theme';

const stroke = keyframes`
  from { background-size: 0% 82%; }
  to { background-size: 100% 82%; }
`;

/**
 * Le trait de surligneur, signature de l'interface : il désigne « la preuve » (la compétence
 * trouvée dans un CV) ou « là où vous êtes » (la page active).
 */
export function Highlight({ children, delay }: { children: ReactNode; delay?: number }) {
  return (
    <Box
      component="mark"
      sx={{
        color: 'inherit',
        backgroundColor: 'transparent',
        backgroundImage: `linear-gradient(101deg, transparent 0.5%, ${colors.marker} 3%, ${colors.marker} 96%, transparent 99%)`,
        backgroundRepeat: 'no-repeat',
        backgroundPosition: 'left 62%',
        backgroundSize: '100% 82%',
        boxDecorationBreak: 'clone',
        WebkitBoxDecorationBreak: 'clone',
        px: '0.25em',
        mx: '-0.1em',
        borderRadius: '0.35em 0.2em',
        ...(delay !== undefined && {
          animation: `${stroke} 480ms cubic-bezier(.3,.7,.3,1) ${delay}ms both`,
        }),
      }}
    >
      {children}
    </Box>
  );
}
