import ContentCopyRounded from '@mui/icons-material/ContentCopyRounded';
import MarkEmailUnreadOutlined from '@mui/icons-material/MarkEmailUnreadOutlined';
import Chip from '@mui/material/Chip';
import { useTranslation } from 'react-i18next';
import type { ApplicationStatus } from '../../api/types';

const STATUS_COLORS = { ACTIVE: 'default', HIRED: 'success', REJECTED: 'error', WITHDRAWN: 'default', MERGED: 'default' } as const;

export function ApplicationStatusChip({ status }: { status: ApplicationStatus }) {
  const { t } = useTranslation();
  return <Chip size="small" variant="outlined" color={STATUS_COLORS[status]} label={t(`applications.status.${status}`)} />;
}

/** Une réponse éliminatoire attend la décision d'une personne. */
export function NeedsReviewChip() {
  const { t } = useTranslation();
  return <Chip size="small" variant="outlined" color="warning" label={t('applications.needsReview')} />;
}

/** Le candidat a écrit et personne n'a encore lu. */
export function NewMessageChip({ onClick }: { onClick?: () => void }) {
  const { t } = useTranslation();
  return (
    <Chip
      size="small"
      color="primary"
      icon={<MarkEmailUnreadOutlined />}
      label={t('applications.newMessage')}
      onClick={onClick}
    />
  );
}

/** Un autre profil ressemble à celui-ci. */
export function DuplicateChip({ onClick }: { onClick?: () => void }) {
  const { t } = useTranslation();
  return (
    <Chip
      size="small"
      variant="outlined"
      color="warning"
      icon={<ContentCopyRounded />}
      label={t('duplicates.badge')}
      onClick={onClick}
    />
  );
}
