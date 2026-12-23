import Box from '@mui/material/Box';
import { useTranslation } from 'react-i18next';
import type { OfferStatus } from '../../api/types';

// Un brouillon est un rond vide : rien n'est encore visible des candidats.
const COLORS: Record<OfferStatus, string> = {
  DRAFT: 'transparent',
  PUBLISHED: 'success.main',
  CLOSED: 'warning.main',
  ARCHIVED: 'text.secondary',
};

export function StatusLabel({ status }: { status: OfferStatus }) {
  const { t } = useTranslation();
  return (
    <Box component="span" sx={{ display: 'inline-flex', alignItems: 'center', gap: 1, whiteSpace: 'nowrap' }}>
      <Box
        aria-hidden
        component="span"
        sx={{
          width: 9,
          height: 9,
          borderRadius: '50%',
          bgcolor: COLORS[status],
          border: status === 'DRAFT' ? '1.5px solid' : 'none',
          borderColor: 'text.secondary',
        }}
      />
      {t(`offers.status.${status}`)}
    </Box>
  );
}
