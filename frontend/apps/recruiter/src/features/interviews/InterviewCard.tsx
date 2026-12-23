import Alert from '@mui/material/Alert';
import Box from '@mui/material/Box';
import Button from '@mui/material/Button';
import Checkbox from '@mui/material/Checkbox';
import Chip from '@mui/material/Chip';
import Dialog from '@mui/material/Dialog';
import DialogActions from '@mui/material/DialogActions';
import DialogContent from '@mui/material/DialogContent';
import DialogContentText from '@mui/material/DialogContentText';
import DialogTitle from '@mui/material/DialogTitle';
import FormControlLabel from '@mui/material/FormControlLabel';
import MuiLink from '@mui/material/Link';
import Typography from '@mui/material/Typography';
import { useId, useState } from 'react';
import { useTranslation } from 'react-i18next';
import { Link } from 'react-router';
import { useInterviewActionMutation, type InterviewActionBody } from '../../api/api';
import { errorMessage } from '../../api/errors';
import type { Interview, InterviewParticipant, InterviewSlot } from '../../api/types';
import { useAppSelector } from '../../app/store';
import { ConfirmDialog } from '../../ui/ConfirmDialog';
import { useToast } from '../../ui/Toast';
import { comma } from '../../i18n/format';
import { formatSlot } from './format';
import { ScheduleDialog } from './ScheduleDialog';

interface Props {
  interview: Interview;
  canWrite: boolean;
  /** Dans la liste générale, le candidat et l'offre identifient l'entretien. */
  showCandidate?: boolean;
}

const STATUS_COLORS = { PROPOSED: 'warning', CONFIRMED: 'success', CANCELLED: 'default' } as const;

/** Un entretien : son horaire, son équipe, ce qui demande une décision, et les actions possibles. */
export function InterviewCard({ interview, canWrite, showCandidate }: Props) {
  const { t, i18n } = useTranslation();
  const toast = useToast();
  const timeZone = useAppSelector((s) => s.auth.company?.timezone);
  const [act, { isLoading, originalArgs }] = useInterviewActionMutation();
  // Le témoin d'attente va sur le bouton cliqué ; les autres sont seulement désactivés.
  const running = (action: InterviewActionBody['action']) => isLoading && originalArgs?.action === action;
  const [dialog, setDialog] = useState<'again' | 'cancel' | { confirm: InterviewSlot } | null>(null);
  const { status, attention, participants } = interview;
  const confirmed = status === 'CONFIRMED';
  const open = status !== 'CANCELLED';
  const slotLabel = (start: string, end: string) => formatSlot(start, end, i18n.language, timeZone);
  const offered = interview.slots.filter((slot) => slot.status === 'OFFERED' || slot.status === 'UNAVAILABLE');
  const names = (states: InterviewParticipant['calendarState'][]) =>
    participants
      .filter((p) => states.includes(p.calendarState))
      .map((p) => p.name)
      .join(comma(i18n.language));

  const moved = participants.filter((p) => p.calendarState === 'MOVED' && p.observedStart && p.observedEnd);

  const run = async (body: InterviewActionBody, done: string) => {
    const result = await act({ id: interview.id, applicationId: interview.applicationId, ...body });
    toast(result.error ? errorMessage(result.error, t) : done);
  };

  return (
    <Box
      component="article"
      sx={{
        border: 1,
        borderColor: attention && open ? 'warning.main' : 'divider',
        borderRadius: 1,
        bgcolor: 'background.paper',
        p: 2,
        display: 'grid',
        gap: 1.5,
      }}
    >
      <Box sx={{ display: 'flex', alignItems: 'flex-start', gap: 1.5 }}>
        <Box sx={{ flex: 1, minWidth: 0 }}>
          {showCandidate && (
            <Typography variant="body2" sx={{ mb: 0.25 }}>
              <MuiLink component={Link} to={`/offres/${interview.offerId}?candidature=${interview.applicationId}`} sx={{ fontWeight: 700 }}>
                <bdi>{interview.candidateName}</bdi>
              </MuiLink>
              <Box component="span" sx={{ color: 'text.secondary' }}>
                , <bdi>{interview.offerTitle}</bdi>
              </Box>
            </Typography>
          )}
          <Typography variant="h3">
            {interview.startsAt && interview.endsAt
              ? slotLabel(interview.startsAt, interview.endsAt)
              : t(open ? 'interviews.card.waiting' : 'interviews.card.cancelled')}
          </Typography>
          <Typography variant="body2" color="textSecondary">
            {t(`interviews.modes.${interview.mode}`)}
            {comma(i18n.language)}
            {t('interviews.minutes', { count: interview.durationMinutes })}
            {interview.location && (confirmed || interview.mode !== 'VIDEO') && (
              <>
                {comma(i18n.language)}
                {interview.mode === 'VIDEO' ? (
                  <MuiLink href={interview.location} target="_blank" rel="noreferrer">
                    {t('interviews.card.join')}
                  </MuiLink>
                ) : (
                  <bdi>{interview.location}</bdi>
                )}
              </>
            )}
          </Typography>
        </Box>
        <Chip size="small" variant="outlined" color={STATUS_COLORS[status]} label={t(`interviews.status.${status}`)} />
      </Box>

      <Box component="ul" sx={{ listStyle: 'none', m: 0, p: 0, display: 'grid', gap: 0.25 }}>
        {participants.map((participant) => (
          <Box component="li" key={participant.userId} sx={{ display: 'flex', flexWrap: 'wrap', columnGap: 1 }}>
            <Typography variant="body2">
              <bdi>{participant.name}</bdi>
              {!participant.mandatory && ` (${t('interviews.optionalLower')})`}
            </Typography>
            {confirmed && (
              <Typography
                variant="body2"
                color={
                  participant.calendarState === 'OK'
                    ? 'success.main'
                    : ['MOVED', 'DELETED', 'CONFLICT', 'ERROR'].includes(participant.calendarState)
                      ? 'warning.main'
                      : 'text.secondary'
                }
              >
                {t(`interviews.calendarStates.${participant.calendarState}`)}
              </Typography>
            )}
          </Box>
        ))}
      </Box>

      {open && attention && (
        <Alert severity="warning" sx={{ '& .MuiAlert-message': { display: 'grid', gap: 1, minWidth: 0 } }}>
          {attention === 'EVENT_MOVED' &&
            moved.map((p) => (
              <Typography key={p.userId} variant="body2">
                {t('interviews.attention.EVENT_MOVED', { name: p.name, slot: slotLabel(p.observedStart!, p.observedEnd!) })}
              </Typography>
            ))}
          {attention === 'EVENT_DELETED' && (
            <Typography variant="body2">{t('interviews.attention.EVENT_DELETED', { names: names(['DELETED']) })}</Typography>
          )}
          {attention === 'CONFLICT' &&
            participants
              .filter((p) => p.calendarState === 'CONFLICT')
              .flatMap((p) => p.conflicts.map((range) => ({ p, range })))
              .map(({ p, range }) => (
                <Typography key={`${p.userId}-${range.start}`} variant="body2">
                  {t('interviews.attention.CONFLICT', { name: p.name, slot: slotLabel(range.start, range.end) })}
                </Typography>
              ))}
          {attention === 'CALENDAR_UNAVAILABLE' && (
            <Typography variant="body2">
              {t('interviews.attention.CALENDAR_UNAVAILABLE', { names: names(['ERROR']) || t('interviews.attention.aParticipant') })}
            </Typography>
          )}
          {(attention === 'SLOTS_DECLINED' || attention === 'CANDIDATE_UNAVAILABLE' || attention === 'NO_SLOT_LEFT') && (
            <Box>
              <Typography variant="body2">{t(`interviews.attention.${attention}`)}</Typography>
              {interview.candidateMessage && attention !== 'NO_SLOT_LEFT' && (
                <Typography variant="body2" dir="auto" sx={{ mt: 0.5, fontStyle: 'italic', whiteSpace: 'pre-wrap', overflowWrap: 'anywhere' }}>
                  {interview.candidateMessage}
                </Typography>
              )}
            </Box>
          )}
          {canWrite && (
            <Box sx={{ display: 'flex', flexWrap: 'wrap', gap: 1 }}>
              {confirmed &&
                attention === 'EVENT_MOVED' &&
                moved.map((p) => (
                  <Button
                    key={p.userId}
                    size="small"
                    variant="contained"
                    color="secondary"
                    disabled={isLoading}
                    loading={running('accept-change')}
                    onClick={() => void run({ action: 'accept-change', body: { userId: p.userId } }, t('interviews.done.accepted'))}
                  >
                    {moved.length > 1 ? t('interviews.actions.acceptOf', { name: p.name }) : t('interviews.actions.accept')}
                  </Button>
                ))}
              {confirmed && (attention === 'EVENT_MOVED' || attention === 'EVENT_DELETED' || attention === 'CONFLICT') && (
                <Button
                  size="small"
                  variant="outlined"
                  color="inherit"
                  disabled={isLoading}
                  loading={running('keep')}
                  onClick={() => void run({ action: 'keep' }, t('interviews.done.kept'))}
                >
                  {t(`interviews.actions.keep.${attention}`)}
                </Button>
              )}
              {confirmed && attention === 'CALENDAR_UNAVAILABLE' && (
                <Button
                  size="small"
                  variant="outlined"
                  color="inherit"
                  disabled={isLoading}
                  loading={running('sync')}
                  onClick={() => void run({ action: 'sync' }, t('interviews.done.synced'))}
                >
                  {t('interviews.actions.check')}
                </Button>
              )}
              {(attention === 'SLOTS_DECLINED' || attention === 'CANDIDATE_UNAVAILABLE' || attention === 'NO_SLOT_LEFT') && (
                <Button size="small" variant="contained" onClick={() => setDialog('again')}>
                  {t('interviews.actions.again')}
                </Button>
              )}
            </Box>
          )}
        </Alert>
      )}

      {status === 'PROPOSED' && offered.length > 0 && (
        <Box component="ul" sx={{ listStyle: 'none', m: 0, p: 0, borderTop: 1, borderColor: 'divider' }}>
          {offered.map((slot) => (
            <Box
              component="li"
              key={slot.id}
              sx={{ display: 'flex', alignItems: 'center', gap: 1, py: 0.5, borderBottom: 1, borderColor: 'divider', minHeight: 40 }}
            >
              <Typography
                variant="body2"
                sx={{ flex: 1, ...(slot.status === 'UNAVAILABLE' && { color: 'text.secondary', textDecoration: 'line-through' }) }}
              >
                {slotLabel(slot.start, slot.end)}
              </Typography>
              {slot.status === 'UNAVAILABLE' ? (
                <Typography variant="body2" color="textSecondary">
                  {t('interviews.card.taken')}
                </Typography>
              ) : (
                canWrite && (
                  <Button size="small" onClick={() => setDialog({ confirm: slot })}>
                    {t('interviews.actions.confirm')}
                  </Button>
                )
              )}
            </Box>
          ))}
        </Box>
      )}

      {canWrite && open && (
        <Box sx={{ display: 'flex', flexWrap: 'wrap', gap: 1 }}>
          <Button size="small" variant="outlined" color="secondary" onClick={() => setDialog('again')}>
            {t(confirmed ? 'interviews.actions.reschedule' : 'interviews.actions.again')}
          </Button>
          {confirmed && participants.some((p) => p.calendarState !== 'NONE') && (
            <Button
              size="small"
              color="secondary"
              disabled={isLoading}
              loading={running('sync')}
              onClick={() => void run({ action: 'sync' }, t('interviews.done.synced'))}
            >
              {t('interviews.actions.checkCalendars')}
            </Button>
          )}
          <Button size="small" color="error" onClick={() => setDialog('cancel')}>
            {t('interviews.actions.cancel')}
          </Button>
        </Box>
      )}

      {dialog === 'again' && (
        <ScheduleDialog
          applicationId={interview.applicationId}
          offerId={interview.offerId}
          candidateName={interview.candidateName}
          interview={interview}
          onClose={() => setDialog(null)}
        />
      )}
      {dialog === 'cancel' && (
        <CancelDialog
          onClose={() => setDialog(null)}
          onCancel={(notifyCandidate) =>
            void run({ action: 'cancel', body: { notifyCandidate } }, t('interviews.done.cancelled'))
          }
        />
      )}
      {typeof dialog === 'object' && dialog && (
        <ConfirmDialog
          title={t('interviews.confirmSlot.title')}
          text={t('interviews.confirmSlot.text', { slot: slotLabel(dialog.confirm.start, dialog.confirm.end) })}
          action={t('interviews.actions.confirm')}
          onClose={() => setDialog(null)}
          onConfirm={() => void run({ action: `slots/${dialog.confirm.id}/confirm` }, t('interviews.done.confirmed'))}
        />
      )}
    </Box>
  );
}

function CancelDialog({ onClose, onCancel }: { onClose: () => void; onCancel: (notifyCandidate: boolean) => void }) {
  const { t } = useTranslation();
  const titleId = useId();
  const [notify, setNotify] = useState(true);
  return (
    <Dialog open onClose={onClose} aria-labelledby={titleId} maxWidth="xs" fullWidth>
      <DialogTitle id={titleId}>{t('interviews.cancel.title')}</DialogTitle>
      <DialogContent>
        <DialogContentText>{t('interviews.cancel.text')}</DialogContentText>
        <FormControlLabel
          sx={{ mt: 1 }}
          control={<Checkbox checked={notify} onChange={(e) => setNotify(e.target.checked)} />}
          label={t('interviews.cancel.notify')}
        />
      </DialogContent>
      <DialogActions sx={{ px: 3, pb: 2 }}>
        <Button color="secondary" onClick={onClose}>
          {t('interviews.cancel.back')}
        </Button>
        <Button
          variant="contained"
          color="error"
          onClick={() => {
            onClose();
            onCancel(notify);
          }}
        >
          {t('interviews.actions.cancel')}
        </Button>
      </DialogActions>
    </Dialog>
  );
}
