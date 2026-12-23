import Alert from '@mui/material/Alert';
import Box from '@mui/material/Box';
import Button from '@mui/material/Button';
import { useTranslation } from 'react-i18next';
import { Link } from 'react-router';
import { useCancelApprovalMutation } from '../../api/api';
import { errorMessage } from '../../api/errors';
import type { OfferApprovalState } from '../../api/types';
import { formatDate } from '../../i18n/format';
import { useToast } from '../../ui/Toast';

interface Props {
  offerId: string;
  state: OfferApprovalState;
  canWrite: boolean;
  /** Ramène sur l'annonce pour préparer une demande, quand on n'y est pas. */
  onPrepare?: () => void;
}

/** Où en est la validation d'une offre qui n'est pas publiée. */
export function ApprovalBanner({ offerId, state, canWrite, onPrepare }: Props) {
  const { t, i18n } = useTranslation();
  const toast = useToast();
  const [cancel, { isLoading }] = useCancelApprovalMutation();
  const approval = state.approval;
  const pending = approval?.status === 'PENDING';
  const step = approval && approval.currentStep !== null ? approval.steps[approval.currentStep] : undefined;
  const refused = approval?.steps.find((s) => s.decision === 'REJECTED');

  const message = () => {
    if (pending && step) {
      return t('approvals.pending', {
        name: step.approverName,
        step: approval.currentStep! + 1,
        total: approval.steps.length,
        label: step.name,
      });
    }
    if (approval?.status === 'APPROVED') {
      return state.outdated
        ? t('approvals.outdated')
        : t('approvals.approvedOn', { date: formatDate(approval.decidedAt!, i18n.language) });
    }
    if (approval?.status === 'REJECTED' && refused) {
      return t('approvals.rejected', { name: refused.approverName, label: refused.name });
    }
    if (approval?.offerChanged) return t('approvals.offerChanged');
    return t('approvals.required');
  };
  const severity = state.publishable
    ? 'success'
    : approval?.status === 'REJECTED' || approval?.offerChanged || state.outdated
      ? 'warning'
      : 'info';

  const withdraw = async () => {
    const result = await cancel(offerId);
    if (result.error) toast(errorMessage(result.error, t));
  };

  return (
    <Alert severity={severity} sx={{ mb: 3 }}>
      {message()}
      {approval?.status === 'REJECTED' && refused?.comment && (
        <Box component="blockquote" sx={{ m: 0, mt: 0.5, fontWeight: 600, whiteSpace: 'pre-line' }}>
          <bdi>{refused.comment}</bdi>
        </Box>
      )}
      <Box sx={{ display: 'flex', flexWrap: 'wrap', gap: 1, mt: approval || onPrepare ? 1 : 0 }}>
        {approval && (
          <Button component={Link} to={`/validations/${approval.id}`} size="small">
            {t('approvals.view')}
          </Button>
        )}
        {pending && canWrite && (
          <Button size="small" color="secondary" loading={isLoading} onClick={() => void withdraw()}>
            {t('approvals.cancel')}
          </Button>
        )}
        {!pending && !state.publishable && canWrite && onPrepare && (
          <Button size="small" variant="contained" onClick={onPrepare}>
            {t('approvals.prepare')}
          </Button>
        )}
      </Box>
    </Alert>
  );
}
