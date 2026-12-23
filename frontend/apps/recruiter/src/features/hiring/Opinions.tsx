import Alert from '@mui/material/Alert';
import Box from '@mui/material/Box';
import Button from '@mui/material/Button';
import Chip from '@mui/material/Chip';
import LinearProgress from '@mui/material/LinearProgress';
import TextField from '@mui/material/TextField';
import ToggleButton from '@mui/material/ToggleButton';
import ToggleButtonGroup from '@mui/material/ToggleButtonGroup';
import Typography from '@mui/material/Typography';
import { useId, useState, type FormEvent } from 'react';
import { useTranslation } from 'react-i18next';
import { useCancelDecisionMutation, useCastVoteMutation, useDecisionQuery } from '../../api/api';
import { errorMessage } from '../../api/errors';
import type { ApplicationDetail, Decision, DecisionVote, Offer, VoteChoice } from '../../api/types';
import { useAppSelector } from '../../app/store';
import { formatDate } from '../../i18n/format';
import { ConfirmDialog } from '../../ui/ConfirmDialog';
import { useToast } from '../../ui/Toast';
import { AskDialog } from './AskDialog';
import { ConcludeDialog } from './ConcludeDialog';

const CHOICES: VoteChoice[] = ['FAVOR', 'RESERVED', 'AGAINST'];
const CHOICE_COLORS = { FAVOR: 'success', RESERVED: 'warning', AGAINST: 'error' } as const;

interface Props {
  application: ApplicationDetail;
  offer: Offer | undefined;
  canWrite: boolean;
  onReject: () => void;
}

/** Chacun donne son avis sans voir ceux des autres, puis le recruteur ou le responsable conclut. */
export function Opinions({ application, offer, canWrite, onReject }: Props) {
  const { t, i18n } = useTranslation();
  const toast = useToast();
  const titleId = useId();
  const me = useAppSelector((s) => s.auth.user?.id);
  const { currentData: decision, error } = useDecisionQuery(application.id);
  const [cancel] = useCancelDecisionMutation();
  const [dialog, setDialog] = useState<'ask' | 'conclude' | 'cancel' | null>(null);
  const active = application.status === 'ACTIVE';
  const mine = decision?.votes.find((vote) => vote.userId === me);

  const drop = async () => {
    const result = await cancel({ applicationId: application.id, id: decision!.id });
    if (result.error) toast(errorMessage(result.error, t));
  };

  return (
    <Box component="section" aria-labelledby={titleId} sx={{ display: 'grid', gap: 1.5, pb: 3 }}>
      <Typography id={titleId} variant="h3">
        {t('hiring.decision.title')}
      </Typography>
      {error !== undefined && <Alert severity="error">{errorMessage(error, t)}</Alert>}
      {decision === undefined && !error && <LinearProgress aria-label={t('common.loading')} />}

      {decision === null && (
        <Typography variant="body2" color="textSecondary">
          {t('hiring.decision.none')}
        </Typography>
      )}
      {decision?.status === 'DECIDED' && <Outcome decision={decision} />}
      {decision && (
        <>
          {decision.question && (
            <Typography dir="auto" sx={{ fontWeight: 600, whiteSpace: 'pre-line' }}>
              {decision.question}
            </Typography>
          )}
          <Typography variant="body2" color="textSecondary">
            {t('hiring.decision.openedBy', {
              name: decision.openedByName ?? '',
              date: formatDate(decision.openedAt, i18n.language),
            })}
          </Typography>
          {decision.canVote && <VoteForm key={decision.id} decision={decision} mine={mine} />}
          <Votes votes={decision.votes} me={me} />
          {decision.othersHidden && (
            <Typography variant="body2" color="textSecondary">
              {t('hiring.decision.hidden')}
            </Typography>
          )}
        </>
      )}

      <Box sx={{ display: 'flex', flexWrap: 'wrap', gap: 1 }}>
        {decision?.canConclude && (
          <Button variant="contained" onClick={() => setDialog('conclude')}>
            {t('hiring.decision.conclude')}
          </Button>
        )}
        {decision?.status === 'DECIDED' && decision.outcome === 'REJECT' && canWrite && active && (
          <Button variant="contained" color="error" onClick={onReject}>
            {t('hiring.decision.rejectApplication')}
          </Button>
        )}
        {canWrite && active && (decision === null || decision?.status === 'DECIDED') && (
          <Button variant={decision === null ? 'contained' : 'outlined'} onClick={() => setDialog('ask')}>
            {decision === null ? t('hiring.decision.ask') : t('hiring.decision.restart')}
          </Button>
        )}
        {canWrite && decision?.status === 'OPEN' && (
          <Button color="secondary" onClick={() => setDialog('cancel')}>
            {t('hiring.decision.cancel')}
          </Button>
        )}
      </Box>

      {dialog === 'ask' && (
        <AskDialog applicationId={application.id} offer={offer} onClose={() => setDialog(null)} />
      )}
      {dialog === 'conclude' && decision && (
        <ConcludeDialog decision={decision} onClose={() => setDialog(null)} />
      )}
      {dialog === 'cancel' && (
        <ConfirmDialog
          title={t('hiring.decision.cancelTitle')}
          text={t('hiring.decision.cancelText')}
          action={t('hiring.decision.cancel')}
          destructive
          onConfirm={() => void drop()}
          onClose={() => setDialog(null)}
        />
      )}
    </Box>
  );
}

function Outcome({ decision }: { decision: Decision }) {
  const { t, i18n } = useTranslation();
  const hired = decision.outcome === 'HIRE';
  return (
    <Alert severity={hired ? 'success' : 'warning'}>
      <Typography variant="subtitle2">
        {t(hired ? 'hiring.decision.decidedHire' : 'hiring.decision.decidedReject')}
      </Typography>
      {decision.conclusion && (
        <Typography variant="body2" dir="auto" sx={{ whiteSpace: 'pre-line', mt: 0.5 }}>
          {decision.conclusion}
        </Typography>
      )}
      <Typography variant="body2" sx={{ mt: 0.5 }}>
        {t('hiring.decision.decidedBy', {
          name: decision.decidedByName ?? '',
          date: formatDate(decision.decidedAt!, i18n.language),
        })}
      </Typography>
    </Alert>
  );
}

function VoteForm({ decision, mine }: { decision: Decision; mine: DecisionVote | undefined }) {
  const { t } = useTranslation();
  const toast = useToast();
  const labelId = useId();
  const [cast, { isLoading, error }] = useCastVoteMutation();
  const [choice, setChoice] = useState<VoteChoice | null>(mine?.choice ?? null);
  const [comment, setComment] = useState(mine?.comment ?? '');

  const submit = async (event: FormEvent) => {
    event.preventDefault();
    if (!choice) return;
    const result = await cast({
      applicationId: decision.applicationId,
      id: decision.id,
      choice,
      comment: comment.trim() || undefined,
    });
    if (!result.error) toast(t('hiring.decision.voted'));
  };

  return (
    <Box
      component="form"
      noValidate
      onSubmit={(e: FormEvent) => void submit(e)}
      sx={{ display: 'grid', gap: 1.25, border: 1, borderColor: 'divider', borderRadius: 1, p: 2 }}
    >
      <Typography id={labelId} variant="subtitle2">
        {t('hiring.decision.myVote')}
      </Typography>
      {error !== undefined && <Alert severity="error">{errorMessage(error, t)}</Alert>}
      <ToggleButtonGroup
        exclusive
        size="small"
        value={choice}
        onChange={(_, value: VoteChoice | null) => value && setChoice(value)}
        aria-labelledby={labelId}
        sx={{ flexWrap: 'wrap' }}
      >
        {CHOICES.map((value) => (
          <ToggleButton key={value} value={value} color={CHOICE_COLORS[value]}>
            {t(`hiring.decision.choices.${value}`)}
          </ToggleButton>
        ))}
      </ToggleButtonGroup>
      <TextField
        label={t('hiring.decision.comment')}
        value={comment}
        onChange={(e) => setComment(e.target.value)}
        multiline
        minRows={2}
        slotProps={{ htmlInput: { maxLength: 2000, dir: 'auto' } }}
      />
      <Box>
        <Button type="submit" variant={mine?.voted ? 'outlined' : 'contained'} disabled={!choice} loading={isLoading}>
          {mine?.voted ? t('hiring.decision.changeVote') : t('hiring.decision.vote')}
        </Button>
      </Box>
    </Box>
  );
}

function Votes({ votes, me }: { votes: DecisionVote[]; me: string | undefined }) {
  const { t } = useTranslation();
  return (
    <Box component="ul" sx={{ listStyle: 'none', m: 0, p: 0 }}>
      {votes.map((vote) => (
        <Box component="li" key={vote.userId} sx={{ borderTop: 1, borderColor: 'divider', py: 1 }}>
          <Box sx={{ display: 'flex', alignItems: 'center', gap: 1, justifyContent: 'space-between' }}>
            <Typography variant="body2" sx={{ fontWeight: vote.userId === me ? 700 : 500 }}>
              <bdi>{vote.name}</bdi>
            </Typography>
            {vote.choice ? (
              <Chip
                size="small"
                variant="outlined"
                color={CHOICE_COLORS[vote.choice]}
                label={t(`hiring.decision.choices.${vote.choice}`)}
              />
            ) : (
              <Typography variant="body2" color="textSecondary">
                {t(vote.voted ? 'hiring.decision.answered' : 'hiring.decision.waiting')}
              </Typography>
            )}
          </Box>
          {vote.comment && (
            <Typography variant="body2" color="textSecondary" dir="auto" sx={{ mt: 0.5, whiteSpace: 'pre-line' }}>
              {vote.comment}
            </Typography>
          )}
        </Box>
      ))}
    </Box>
  );
}
