import Box from '@mui/material/Box';
import type { ApplicationDetail, Offer } from '../../api/types';
import { LetterSection } from './LetterSection';
import { Opinions } from './Opinions';

interface Props {
  application: ApplicationDetail;
  offer: Offer | undefined;
  canWrite: boolean;
  onReject: () => void;
}

/** La décision sur une candidature : les avis de l'équipe, puis la lettre d'offre. */
export function DecisionPanel({ application, offer, canWrite, onReject }: Props) {
  return (
    <Box sx={{ display: 'grid', mt: 2 }}>
      <Opinions application={application} offer={offer} canWrite={canWrite} onReject={onReject} />
      <LetterSection application={application} offer={offer} canWrite={canWrite} />
    </Box>
  );
}
