import CloseRounded from '@mui/icons-material/CloseRounded';
import Alert from '@mui/material/Alert';
import Box from '@mui/material/Box';
import Button from '@mui/material/Button';
import Checkbox from '@mui/material/Checkbox';
import Dialog from '@mui/material/Dialog';
import DialogActions from '@mui/material/DialogActions';
import DialogContent from '@mui/material/DialogContent';
import DialogTitle from '@mui/material/DialogTitle';
import FormControlLabel from '@mui/material/FormControlLabel';
import IconButton from '@mui/material/IconButton';
import LinearProgress from '@mui/material/LinearProgress';
import { useTheme } from '@mui/material/styles';
import TextField from '@mui/material/TextField';
import ToggleButton from '@mui/material/ToggleButton';
import ToggleButtonGroup from '@mui/material/ToggleButtonGroup';
import Typography from '@mui/material/Typography';
import useMediaQuery from '@mui/material/useMediaQuery';
import { useId, useMemo, useState, type FormEvent, type ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import {
  useInterviewActionMutation,
  useInterviewersQuery,
  useOfferQuery,
  useScheduleInterviewMutation,
  useSuggestSlotsQuery,
} from '../../api/api';
import { errorMessage } from '../../api/errors';
import type { Interview, InterviewMode, Member } from '../../api/types';
import { useAppSelector } from '../../app/store';
import { useToast } from '../../ui/Toast';
import { comma } from '../../i18n/format';
import { zoneCity } from './format';
import { SlotPicker } from './SlotPicker';

const DURATIONS = [30, 45, 60, 90];
const MODES: InterviewMode[] = ['VIDEO', 'ONSITE', 'PHONE'];
const MAX_SLOTS = 12;
const PEOPLE_SHOWN = 6;

interface Props {
  applicationId: string;
  offerId: string;
  candidateName: string;
  /** L'entretien dont on remplace les créneaux : intervenants, durée et forme ne changent pas. */
  interview?: Interview;
  onSent?: () => void;
  onClose: () => void;
}

/**
 * Planification en deux clics : l'équipe de l'offre et les meilleurs créneaux sont déjà choisis,
 * il reste à envoyer.
 */
export function ScheduleDialog({ applicationId, offerId, candidateName, interview, onSent, onClose }: Props) {
  const { t, i18n } = useTranslation();
  const titleId = useId();
  const formId = useId();
  const theme = useTheme();
  const small = useMediaQuery(theme.breakpoints.down('sm'));
  const toast = useToast();
  const me = useAppSelector((s) => s.auth.user?.id);
  const { data: offer } = useOfferQuery(offerId, { skip: !!interview });
  const { data: interviewers } = useInterviewersQuery();

  const [chosen, setChosen] = useState<Member[] | null>(null);
  const [duration, setDuration] = useState(interview?.durationMinutes ?? 60);
  const [mode, setMode] = useState<InterviewMode>(interview?.mode ?? 'VIDEO');
  const [location, setLocation] = useState('');
  const [note, setNote] = useState(interview?.note ?? '');
  const [picked, setPicked] = useState<string[] | null>(null);
  const [showAll, setShowAll] = useState(false);

  // Par défaut : le recruteur et le responsable de l'offre, à défaut la personne connectée.
  const team = useMemo<Member[] | null>(() => {
    if (interview) return interview.participants.map((p) => ({ userId: p.userId, mandatory: p.mandatory }));
    if (chosen) return chosen;
    if (!interviewers || !offer) return null;
    const known = new Set(interviewers.map((person) => person.userId));
    const ids = [...new Set([offer.recruiterId ?? me, offer.managerId])].filter(
      (id): id is string => !!id && known.has(id),
    );
    return (ids.length ? ids : me ? [me] : []).map((userId) => ({ userId, mandatory: true }));
  }, [interview, chosen, interviewers, offer, me]);

  const ready = !!team && team.some((member) => member.mandatory);
  const {
    data: suggestions,
    currentData: current,
    isFetching,
    error: suggestError,
    refetch,
  } = useSuggestSlotsQuery(
    { applicationId, request: { participants: team ?? [], durationMinutes: duration, days: 21, replacing: interview?.id } },
    { skip: !ready },
  );

  const free = useMemo(() => (ready ? (suggestions?.slots ?? []) : []), [ready, suggestions]);
  const selected = useMemo(() => {
    const available = new Set(free.map((slot) => slot.start));
    const starts = picked ?? free.filter((slot) => slot.recommended).map((slot) => slot.start);
    return new Set(starts.filter((start) => available.has(start)));
  }, [free, picked]);

  const [schedule, scheduling] = useScheduleInterviewMutation();
  const [act, acting] = useInterviewActionMutation();
  const sending = scheduling.isLoading || acting.isLoading;
  const error = scheduling.error ?? acting.error;

  const toggleSlot = (start: string) => {
    const next = new Set(selected);
    if (next.has(start)) next.delete(start);
    else if (next.size >= MAX_SLOTS) {
      toast(t('interviews.form.tooMany', { count: MAX_SLOTS }));
      return;
    } else next.add(start);
    setPicked([...next].sort());
  };

  const submit = async (event: FormEvent) => {
    event.preventDefault();
    if (!team || !selected.size) return;
    const slots = [...selected].sort();
    const result = interview
      ? await act({ id: interview.id, applicationId, action: 'slots', body: { slots, note: note.trim() } })
      : await schedule({
          applicationId,
          request: { participants: team, mode, location: location.trim(), durationMinutes: duration, note: note.trim(), slots },
        });
    if (result.error) {
      // Un créneau a pu être pris entre-temps : on relit les agendas.
      void refetch();
      return;
    }
    toast(t('interviews.form.sent', { name: candidateName }));
    onSent?.();
    onClose();
  };

  const checks = new Map((current ?? suggestions)?.calendars.map((check) => [check.userId, check]));
  const unreachable = team?.filter((member) => member.mandatory && checks.get(member.userId)?.reachable === false) ?? [];
  const people = [...(interviewers ?? [])].sort(
    (a, b) => Number(!!team?.some((m) => m.userId === b.userId)) - Number(!!team?.some((m) => m.userId === a.userId)),
  );
  const listed = showAll ? people : people.slice(0, Math.max(PEOPLE_SHOWN, team?.length ?? 0));

  const toggleMember = (userId: string) => {
    if (!team) return;
    setChosen(
      team.some((m) => m.userId === userId)
        ? team.filter((m) => m.userId !== userId)
        : [...team, { userId, mandatory: true }],
    );
  };

  return (
    <Dialog open onClose={sending ? undefined : onClose} aria-labelledby={titleId} maxWidth="md" fullWidth fullScreen={small}>
      <DialogTitle id={titleId} sx={{ display: 'flex', alignItems: 'flex-start', gap: 2 }}>
        <Box sx={{ flex: 1 }}>
          {t(interview ? 'interviews.form.titleAgain' : 'interviews.form.title')}
          <Typography color="textSecondary">
            <bdi>{candidateName}</bdi>
          </Typography>
        </Box>
        <IconButton onClick={onClose} aria-label={t('common.close')} disabled={sending}>
          <CloseRounded />
        </IconButton>
      </DialogTitle>
      <DialogContent dividers>
        <Box
          component="form"
          id={formId}
          onSubmit={(e) => void submit(e)}
          sx={{ display: 'grid', gridTemplateColumns: { xs: '1fr', md: 'minmax(0, 300px) minmax(0, 1fr)' }, gap: 3 }}
        >
          <Box sx={{ display: 'grid', gap: 2.5, alignContent: 'start' }}>
            {interview ? (
              <Box>
                <Typography variant="body2" color="textSecondary">
                  {t('interviews.form.unchanged')}
                </Typography>
                <Typography variant="body2">
                  {interview.participants.map((p) => p.name).join(comma(i18n.language))}
                </Typography>
                <Typography variant="body2">
                  {t(`interviews.modes.${interview.mode}`)}
                  {comma(i18n.language)}
                  {t('interviews.minutes', { count: interview.durationMinutes })}
                </Typography>
              </Box>
            ) : (
              <>
                <Field label={t('interviews.form.people')}>
                  {!interviewers && <LinearProgress aria-label={t('common.loading')} />}
                  <Box sx={{ display: 'grid' }}>
                    {listed.map((person) => {
                      const member = team?.find((m) => m.userId === person.userId);
                      const check = member ? checks.get(person.userId) : undefined;
                      const connected = check ? check.connected : person.status === 'CONNECTED';
                      return (
                        <Box key={person.userId} sx={{ display: 'grid', justifyItems: 'start' }}>
                          <FormControlLabel
                            sx={{ m: 0, alignItems: 'flex-start', py: 0.5 }}
                            control={
                              <Checkbox size="small" checked={!!member} onChange={() => toggleMember(person.userId)} sx={{ p: 0.25, mr: 1 }} />
                            }
                            label={
                              <Box>
                                <Typography variant="body2" sx={{ fontWeight: member ? 600 : 400 }}>
                                  <bdi>{person.name}</bdi>
                                  {person.userId === me && ` (${t('interviews.form.you')})`}
                                </Typography>
                                <Typography variant="body2" color={check?.reachable === false ? 'error' : 'textSecondary'}>
                                  {t(`roles.${person.role}`)}
                                  {check?.reachable === false
                                    ? `, ${t('interviews.form.unreachableShort')}`
                                    : !connected && `, ${t('interviews.form.noCalendar')}`}
                                </Typography>
                              </Box>
                            }
                          />
                          {member && (
                            <ToggleButtonGroup
                              exclusive
                              size="small"
                              aria-label={t('interviews.form.presence', { name: person.name })}
                              sx={{ ml: 4, mb: 0.5 }}
                              value={member.mandatory}
                              onChange={(_, mandatory: boolean | null) =>
                                mandatory !== null &&
                                setChosen(team!.map((m) => (m.userId === person.userId ? { ...m, mandatory } : m)))
                              }
                            >
                              {[true, false].map((value) => (
                                <ToggleButton key={String(value)} value={value} sx={{ py: 0, px: 1, fontSize: '0.8125rem' }}>
                                  {t(value ? 'interviews.required' : 'interviews.optional')}
                                </ToggleButton>
                              ))}
                            </ToggleButtonGroup>
                          )}
                        </Box>
                      );
                    })}
                  </Box>
                  {people.length > listed.length && (
                    <Button size="small" color="secondary" onClick={() => setShowAll(true)} sx={{ justifySelf: 'start' }}>
                      {t('interviews.form.morePeople', { count: people.length - listed.length })}
                    </Button>
                  )}
                </Field>
                <Field label={t('interviews.form.duration')}>
                  <ToggleButtonGroup
                    exclusive
                    size="small"
                    color="primary"
                    value={duration}
                    onChange={(_, value: number | null) => value && setDuration(value)}
                    aria-label={t('interviews.form.duration')}
                  >
                    {DURATIONS.map((value) => (
                      <ToggleButton key={value} value={value} sx={{ px: 1.5 }}>
                        {t('interviews.minutes', { count: value })}
                      </ToggleButton>
                    ))}
                  </ToggleButtonGroup>
                </Field>
                <Field label={t('interviews.form.mode')}>
                  <ToggleButtonGroup
                    exclusive
                    size="small"
                    color="primary"
                    value={mode}
                    onChange={(_, value: InterviewMode | null) => value && setMode(value)}
                    aria-label={t('interviews.form.mode')}
                  >
                    {MODES.map((value) => (
                      <ToggleButton key={value} value={value} sx={{ px: 1.5 }}>
                        {t(`interviews.modes.${value}`)}
                      </ToggleButton>
                    ))}
                  </ToggleButtonGroup>
                  {mode === 'VIDEO' && (
                    <TextField
                      label={t('interviews.form.link')}
                      helperText={t('interviews.form.linkHint')}
                      value={location}
                      onChange={(e) => setLocation(e.target.value)}
                      slotProps={{ htmlInput: { maxLength: 500, dir: 'ltr' } }}
                      type="url"
                    />
                  )}
                  {mode === 'ONSITE' && (
                    <TextField
                      label={t('interviews.form.address')}
                      required
                      value={location}
                      onChange={(e) => setLocation(e.target.value)}
                      slotProps={{ htmlInput: { maxLength: 500 } }}
                    />
                  )}
                </Field>
              </>
            )}
            <TextField
              label={t('interviews.form.note')}
              multiline
              minRows={2}
              value={note}
              onChange={(e) => setNote(e.target.value)}
              slotProps={{ htmlInput: { maxLength: 1000, dir: 'auto' } }}
            />
          </Box>

          <Box sx={{ minWidth: 0 }}>
            <Typography variant="h3">{t('interviews.form.slots')}</Typography>
            <Typography variant="body2" color="textSecondary" sx={{ mb: 1.5 }}>
              {t('interviews.form.slotsHint', { zone: suggestions ? zoneCity(suggestions.timeZone) : '…' })}
            </Typography>
            <Box sx={{ height: 4, mb: 1 }}>{(isFetching || !team) && <LinearProgress aria-label={t('common.loading')} />}</Box>
            {suggestError && <Alert severity="error">{errorMessage(suggestError, t)}</Alert>}
            {team && !ready && <Alert severity="info">{t('interviews.form.needMandatory')}</Alert>}
            {unreachable.length > 0 && !isFetching && (
              <Alert
                severity="warning"
                action={
                  <Button color="inherit" size="small" onClick={() => void refetch()}>
                    {t('interviews.form.retry')}
                  </Button>
                }
              >
                {t('interviews.form.unreachable', {
                  names: unreachable.map((m) => checks.get(m.userId)?.name).join(comma(i18n.language)),
                })}
              </Alert>
            )}
            {ready && current && !unreachable.length && !current.slots.length && (
              <Alert severity="info">{t('interviews.form.noSlot')}</Alert>
            )}
            {ready && suggestions && (
              <Box sx={{ opacity: isFetching ? 0.5 : 1 }}>
                <SlotPicker slots={suggestions.slots} timeZone={suggestions.timeZone} selected={selected} onToggle={toggleSlot} />
              </Box>
            )}
          </Box>
        </Box>
      </DialogContent>
      <DialogActions sx={{ px: 3, py: 2, flexWrap: 'wrap', gap: 1 }}>
        {error && (
          <Alert severity="error" sx={{ flex: '1 1 100%' }}>
            {errorMessage(error, t)}
          </Alert>
        )}
        <Button color="secondary" onClick={onClose} disabled={sending}>
          {t('common.cancel')}
        </Button>
        <Button
          type="submit"
          form={formId}
          variant="contained"
          loading={sending}
          disabled={!selected.size || isFetching}
        >
          {t('interviews.form.propose', { count: selected.size })}
        </Button>
      </DialogActions>
    </Dialog>
  );
}

function Field({ label, hint, children }: { label: string; hint?: string; children: ReactNode }) {
  return (
    <Box sx={{ display: 'grid', gap: 0.75, justifyItems: 'stretch' }}>
      <Box>
        <Typography variant="subtitle2">{label}</Typography>
        {hint && (
          <Typography variant="body2" color="textSecondary">
            {hint}
          </Typography>
        )}
      </Box>
      {children}
    </Box>
  );
}
