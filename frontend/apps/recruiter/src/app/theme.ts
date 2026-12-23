import { createTheme } from '@mui/material/styles';

/** Encre, stylo bleu, surligneur : le vocabulaire d'un dossier de candidature annoté. */
export const colors = {
  ink: '#171C33',
  pen: '#2B45D4',
  penDark: '#1E31A0',
  marker: '#FFE14D',
  paper: '#F4F5F7',
  sheet: '#FFFFFF',
  rule: '#DDE0E7',
  muted: '#585E72',
  green: '#17734A',
  red: '#B42318',
  amber: '#8F5500',
} as const;

const LATIN = '"Schibsted Grotesk Variable"';
const ARABIC = '"IBM Plex Sans Arabic"';

export function buildTheme(direction: 'ltr' | 'rtl') {
  const fontFamily =
    direction === 'rtl' ? `${ARABIC}, ${LATIN}, system-ui, sans-serif` : `${LATIN}, ${ARABIC}, system-ui, sans-serif`;
  // L'interlettrage casse les liaisons de l'écriture arabe : on le réserve à l'écriture latine.
  const tracking = (value: string) => (direction === 'rtl' ? 'normal' : value);

  return createTheme({
    direction,
    palette: {
      primary: { main: colors.pen, dark: colors.penDark, contrastText: '#FFFFFF' },
      secondary: { main: colors.ink },
      success: { main: colors.green },
      error: { main: colors.red },
      warning: { main: colors.amber },
      text: { primary: colors.ink, secondary: colors.muted },
      background: { default: colors.paper, paper: colors.sheet },
      divider: colors.rule,
    },
    shape: { borderRadius: 6 },
    typography: {
      fontFamily,
      h1: { fontSize: '1.75rem', fontWeight: 800, lineHeight: 1.2, letterSpacing: tracking('-0.02em') },
      h2: { fontSize: '1.25rem', fontWeight: 750, lineHeight: 1.3, letterSpacing: tracking('-0.01em') },
      h3: { fontSize: '1rem', fontWeight: 700, lineHeight: 1.4, letterSpacing: 'normal' },
      h4: { letterSpacing: 'normal' },
      h5: { letterSpacing: 'normal' },
      h6: { letterSpacing: 'normal' },
      subtitle1: { letterSpacing: 'normal' },
      subtitle2: { letterSpacing: 'normal', fontWeight: 600 },
      body1: { letterSpacing: 'normal', lineHeight: 1.6 },
      body2: { letterSpacing: 'normal', lineHeight: 1.55 },
      caption: { letterSpacing: 'normal' },
      overline: { letterSpacing: 'normal', textTransform: 'none' },
      button: { textTransform: 'none', fontWeight: 650, letterSpacing: 'normal' },
    },
    components: {
      MuiCssBaseline: {
        styleOverrides: {
          body: { backgroundColor: colors.paper },
          '@media print': { body: { backgroundColor: '#FFFFFF' } },
          ':focus-visible': { outline: `2px solid ${colors.pen}`, outlineOffset: 2 },
          '@media (prefers-reduced-motion: reduce)': {
            '*, *::before, *::after': { animationDuration: '0.01ms !important', transitionDuration: '0.01ms !important' },
          },
        },
      },
      MuiButton: { defaultProps: { disableElevation: true } },
      // Les champs sont des feuilles blanches posées sur le papier.
      MuiOutlinedInput: { styleOverrides: { root: { backgroundColor: colors.sheet } } },
      MuiPaper: { defaultProps: { elevation: 0 }, styleOverrides: { root: { backgroundImage: 'none' } } },
      MuiTextField: { defaultProps: { size: 'small', fullWidth: true } },
      MuiSelect: { defaultProps: { size: 'small' } },
      MuiTableCell: {
        styleOverrides: {
          root: { borderColor: colors.rule },
          head: { fontWeight: 650, color: colors.muted, whiteSpace: 'nowrap' },
        },
      },
      MuiDialog: { styleOverrides: { paper: { boxShadow: '0 24px 48px rgb(23 28 51 / 0.18)' } } },
      MuiTooltip: { styleOverrides: { tooltip: { backgroundColor: colors.ink, fontSize: '0.8125rem' } } },
    },
  });
}
