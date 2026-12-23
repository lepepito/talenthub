import Box from '@mui/material/Box';

/** Barre fine posée à côté d'un chiffre : elle compare les lignes, le chiffre reste la référence. */
export function InlineBar({ share }: { share: number }) {
  return (
    <Box
      aria-hidden
      sx={{
        flex: 1,
        minWidth: { xs: 24, sm: 48 },
        height: 10,
        bgcolor: 'background.default',
        borderRadius: '0 4px 4px 0',
      }}
    >
      <Box
        sx={{
          width: `${Math.min(1, Math.max(0, share)) * 100}%`,
          minWidth: share > 0 ? 3 : 0,
          height: '100%',
          bgcolor: 'primary.main',
          borderRadius: '0 4px 4px 0',
        }}
      />
    </Box>
  );
}
