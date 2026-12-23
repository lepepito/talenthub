import SendOutlined from '@mui/icons-material/SendOutlined';
import Alert from '@mui/material/Alert';
import Box from '@mui/material/Box';
import Button from '@mui/material/Button';
import Chip from '@mui/material/Chip';
import LinearProgress from '@mui/material/LinearProgress';
import Typography from '@mui/material/Typography';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { useAssessmentSessionsQuery, useCancelAssessmentMutation } from '../../api/api';
import { errorMessage } from '../../api/errors';
import type { ApplicationDetail, AssessmentSession, AssessmentStatus } from '../../api/types';
import { useAppSelector } from '../../app/store';
import { comma, formatDateTime } from '../../i18n/format';
import { ConfirmDialog } from '../../ui/ConfirmDialog';
import { useToast } from '../../ui/Toast';
import { GradingDialog } from './GradingDialog';
import { SendAssessmentDialog } from './SendAssessmentDialog';

const COLORS: Record<AssessmentStatus, 'default' | 'info' | 'warning' | 'success'> = {
  SENT: 'default',
  STARTED: 'info',
  SUBMITTED: 'warning',
  GRADED: 'success',
  CANCELLED: 'default',
  EXPIRED: 'default',
};

/** Les tests envoyés à un candidat, avec leur état et leur note. */
export function AssessmentSection({ application, canWrite }: { application: ApplicationDetail; canWrite: boolean }) {
  const { t, i18n } = useTranslation();
  const toast = useToast();
  const timeZone = useAppSelector((s) => s.auth.company?.timezone);
  const { currentData: sessions, error } = useAssessmentSessionsQuery(application.id, { refetchOnMountOrArgChange: true });
  const [cancel] = useCancelAssessmentMutation();
  const [sending, setSending] = useState(false);
  const [opened, setOpened] = useState<string | null>(null);
  const [cancelling, setCancelling] = useState<string | null>(null);
  const dateTime = (value: string) => formatDateTime(value, i18n.language, timeZone);

  const drop = async (id: string) => {
    const result = await cancel({ applicationId: application.id, id });
    toast(result.error ? errorMessage(result.error, t) : t('assessments.panel.cancelled'));
  };

  const facts = (session: AssessmentSession) =>
    [
      session.sentByName
        ? t('assessments.panel.sentBy', { date: dateTime(session.sentAt), name: session.sentByName })
        : t('assessments.panel.sentAutomatically', { date: dateTime(session.sentAt) }),
      session.status === 'SENT' && t('assessments.panel.expiresOn', { date: dateTime(session.expiresAt) }),
      session.submittedAt && t('assessments.panel.submittedOn', { date: dateTime(session.submittedAt) }),
      session.extraTimePercent > 0 && t('assessments.panel.extraTime', { percent: session.extraTimePercent }),
    ]
      .filter(Boolean)
      .join(comma(i18n.language));

  return (
    <Box component="section" sx={{ borderTop: 1, borderColor: 'divider', pt: 2, mt: 2.5, display: 'grid', gap: 1.5 }}>
      <Typography variant="h3">{t('assessments.panel.title')}</Typography>
      {error !== undefined && <Alert severity="error">{errorMessage(error, t)}</Alert>}
      {!sessions && !error && <LinearProgress aria-label={t('common.loading')} />}
      {sessions?.length === 0 && (
        <Typography variant="body2" color="textSecondary">
          {t('assessments.panel.none')}
        </Typography>
      )}
      {sessions?.map((session) => (
        <Box key={session.id} sx={{ display: 'grid', gap: 0.5, pb: 1.5, borderBottom: 1, borderColor: 'divider' }}>
          <Box sx={{ display: 'flex', flexWrap: 'wrap', alignItems: 'center', gap: 1 }}>
            <Typography variant="body2" sx={{ fontWeight: 700 }}>
              <bdi>{session.title}</bdi>
            </Typography>
            <Chip size="small" color={COLORS[session.status]} variant="outlined" label={t(`assessments.status.${session.status}`)} />
            {session.score !== null && (
              <Typography variant="body2" sx={{ fontWeight: 700, color: session.passed === false ? 'error.main' : 'text.primary' }}>
                {t('assessments.panel.score', { score: session.score })}
                {session.passed !== null && (
                  <Box component="span" sx={{ fontWeight: 400, marginInlineStart: 0.75 }}>
                    {t(session.passed ? 'assessments.panel.passed' : 'assessments.panel.failed', { score: session.passScore })}
                  </Box>
                )}
              </Typography>
            )}
          </Box>
          <Typography variant="body2" color="textSecondary">
            {facts(session)}
          </Typography>
          <Box sx={{ display: 'flex', flexWrap: 'wrap', gap: 1 }}>
            {session.status === 'SUBMITTED' && (
              <Button size="small" variant="contained" onClick={() => setOpened(session.id)}>
                {t('assessments.panel.grade')}
              </Button>
            )}
            {session.status === 'GRADED' && (
              <Button size="small" variant="outlined" onClick={() => setOpened(session.id)}>
                {t('assessments.panel.view')}
              </Button>
            )}
            {canWrite && (session.status === 'SENT' || session.status === 'STARTED') && (
              <Button size="small" color="error" onClick={() => setCancelling(session.id)}>
                {t('assessments.panel.cancel')}
              </Button>
            )}
          </Box>
        </Box>
      ))}
      {canWrite && application.status === 'ACTIVE' && application.candidate.email && (
        <Button startIcon={<SendOutlined />} onClick={() => setSending(true)} sx={{ justifySelf: 'start' }}>
          {t('assessments.panel.send')}
        </Button>
      )}

      {sending && <SendAssessmentDialog applicationId={application.id} onClose={() => setSending(false)} />}
      {opened && <GradingDialog sessionId={opened} onClose={() => setOpened(null)} />}
      {cancelling && (
        <ConfirmDialog
          title={t('assessments.panel.cancelTitle')}
          text={t('assessments.panel.cancelText')}
          action={t('assessments.panel.cancel')}
          destructive
          onConfirm={() => void drop(cancelling)}
          onClose={() => setCancelling(null)}
        />
      )}
    </Box>
  );
}
