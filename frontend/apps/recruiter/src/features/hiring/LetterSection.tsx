import DescriptionOutlined from '@mui/icons-material/DescriptionOutlined';
import Alert from '@mui/material/Alert';
import Box from '@mui/material/Box';
import Button from '@mui/material/Button';
import Chip from '@mui/material/Chip';
import LinearProgress from '@mui/material/LinearProgress';
import Typography from '@mui/material/Typography';
import { useId, useState } from 'react';
import { useTranslation } from 'react-i18next';
import {
  useCancelLetterMutation,
  useLetterPdfMutation,
  useLettersQuery,
  useSendLetterMutation,
} from '../../api/api';
import { errorMessage } from '../../api/errors';
import type { ApplicationDetail, Letter, LetterStatus, LetterTerms, Locale, Offer } from '../../api/types';
import { useAppSelector } from '../../app/store';
import { LANGUAGES } from '../../i18n';
import { formatDate } from '../../i18n/format';
import { ConfirmDialog } from '../../ui/ConfirmDialog';
import { useToast } from '../../ui/Toast';
import { saveFile } from './download';
import { LetterDialog } from './LetterDialog';

const COLORS: Record<LetterStatus, 'default' | 'info' | 'success' | 'error' | 'warning'> = {
  DRAFT: 'default',
  SENT: 'info',
  VIEWED: 'info',
  SIGNED: 'success',
  DECLINED: 'error',
  EXPIRED: 'warning',
  CANCELLED: 'default',
};

interface Props {
  application: ApplicationDetail;
  offer: Offer | undefined;
  canWrite: boolean;
}

type Editing = { letter: Letter | null; defaults: LetterTerms };
type Confirm = { kind: 'send' | 'delete' | 'withdraw'; letter: Letter };

const day = (offset: number) => new Date(Date.now() + offset * 86_400_000).toISOString().slice(0, 10);

/** La lettre d'offre : préparée ici, signée en ligne par le candidat. */
export function LetterSection({ application, offer, canWrite }: Props) {
  const { t } = useTranslation();
  const toast = useToast();
  const titleId = useId();
  const userName = useAppSelector((s) => s.auth.user?.fullName ?? '');
  const { currentData, error } = useLettersQuery(application.id);
  // Un brouillon annulé à la clôture de la candidature n'a été vu par personne : inutile de l'afficher.
  const letters = currentData?.filter((letter) => letter.status !== 'CANCELLED' || letter.sentAt);
  const [send] = useSendLetterMutation();
  const [cancel] = useCancelLetterMutation();
  const [editing, setEditing] = useState<Editing | null>(null);
  const [confirm, setConfirm] = useState<Confirm | null>(null);
  const { candidate, status } = application;
  const current = letters?.find((letter) => ['DRAFT', 'SENT', 'VIEWED'].includes(letter.status));
  const canPrepare = canWrite && letters !== undefined && !current && (status === 'ACTIVE' || status === 'HIRED');

  const prepare = (letter: Letter | null) =>
    setEditing({
      letter,
      defaults: {
        templateId: null,
        locale: application.locale as Locale,
        startDate: day(30),
        salary: application.expectedSalary ?? offer?.salaryMin ?? 0,
        currency: offer?.salaryCurrency ?? 'MAD',
        period: offer?.salaryPeriod ?? 'MONTH',
        trialPeriod: '',
        location: offer?.city ?? '',
        respondBy: day(7),
        signatoryName: userName,
        signatoryRole: '',
      },
    });

  const apply = async ({ kind, letter }: Confirm) => {
    const target = { applicationId: application.id, id: letter.id };
    const result = kind === 'send' ? await send(target) : await cancel(target);
    if (result.error) toast(errorMessage(result.error, t));
    else if (kind === 'send') toast(t('hiring.letter.sent'));
  };

  return (
    <Box
      component="section"
      aria-labelledby={titleId}
      sx={{ display: 'grid', gap: 1.5, borderTop: 1, borderColor: 'divider', pt: 2 }}
    >
      <Typography id={titleId} variant="h3">
        {t('hiring.letter.title')}
      </Typography>
      {error !== undefined && <Alert severity="error">{errorMessage(error, t)}</Alert>}
      {letters === undefined && !error && <LinearProgress aria-label={t('common.loading')} />}
      {letters?.length === 0 && (
        <Typography variant="body2" color="textSecondary">
          {t('hiring.letter.none')}
        </Typography>
      )}
      {letters?.map((letter) => (
        <LetterCard
          key={letter.id}
          letter={letter}
          canWrite={canWrite}
          onEdit={() => prepare(letter)}
          onConfirm={(kind) => setConfirm({ kind, letter })}
        />
      ))}
      {canPrepare && (
        <Box>
          <Button
            variant={letters.length ? 'outlined' : 'contained'}
            startIcon={<DescriptionOutlined />}
            onClick={() => prepare(null)}
          >
            {letters.length ? t('hiring.letter.another') : t('hiring.letter.prepare')}
          </Button>
        </Box>
      )}

      {editing && (
        <LetterDialog
          applicationId={application.id}
          letter={editing.letter}
          defaults={editing.defaults}
          onClose={() => setEditing(null)}
        />
      )}
      {confirm?.kind === 'send' && (
        <ConfirmDialog
          title={t('hiring.letter.sendTitle', { name: `${candidate.firstName} ${candidate.lastName}` })}
          text={t('hiring.letter.sendText')}
          action={t('hiring.letter.send')}
          onConfirm={() => void apply(confirm)}
          onClose={() => setConfirm(null)}
        />
      )}
      {(confirm?.kind === 'delete' || confirm?.kind === 'withdraw') && (
        <ConfirmDialog
          title={t(`hiring.letter.${confirm.kind}Title`)}
          text={t(`hiring.letter.${confirm.kind}Text`)}
          action={t(`hiring.letter.${confirm.kind}`)}
          destructive
          onConfirm={() => void apply(confirm)}
          onClose={() => setConfirm(null)}
        />
      )}
    </Box>
  );
}

function LetterCard({
  letter,
  canWrite,
  onEdit,
  onConfirm,
}: {
  letter: Letter;
  canWrite: boolean;
  onEdit: () => void;
  onConfirm: (kind: Confirm['kind']) => void;
}) {
  const { t, i18n } = useTranslation();
  const toast = useToast();
  const [download, { isLoading }] = useLetterPdfMutation();
  const date = (value: string) => formatDate(value, i18n.language);
  const awaiting = letter.status === 'SENT' || letter.status === 'VIEWED';
  const language = LANGUAGES.find((item) => item.code === letter.locale)?.label;

  const save = async () => {
    const result = await download(letter.id);
    if (result.error) toast(errorMessage(result.error, t));
    else saveFile(result.data.url, letter.status === 'SIGNED' ? 'lettre-signee.pdf' : 'lettre-d-offre.pdf');
  };

  const lines = [
    letter.status === 'SIGNED' && t('hiring.letter.signedBy', { name: letter.signerName, date: date(letter.signedAt!) }),
    letter.status === 'DECLINED' && t('hiring.letter.declinedOn', { date: date(letter.declinedAt!) }),
    letter.sentAt && t('hiring.letter.sentOn', { date: date(letter.sentAt) }),
    awaiting && letter.viewedAt && t('hiring.letter.viewedOn', { date: date(letter.viewedAt) }),
    (awaiting || letter.status === 'DRAFT' || letter.status === 'EXPIRED') &&
      t('hiring.letter.dueBy', { date: date(letter.respondBy) }),
    t('hiring.letter.by', { name: letter.createdByName ?? '' }),
  ].filter((line): line is string => Boolean(line));

  return (
    <Box sx={{ border: 1, borderColor: 'divider', borderRadius: 1, p: 2, display: 'grid', gap: 1 }}>
      <Box sx={{ display: 'flex', flexWrap: 'wrap', alignItems: 'center', gap: 1 }}>
        <Chip size="small" color={COLORS[letter.status]} label={t(`hiring.letter.status.${letter.status}`)} />
        <Typography variant="body2" color="textSecondary">
          <bdi>{language}</bdi>
        </Typography>
      </Box>
      <Box>
        {lines.map((line) => (
          <Typography key={line} variant="body2">
            {line}
          </Typography>
        ))}
      </Box>
      {letter.status === 'DECLINED' && letter.declineReason && (
        <Box component="blockquote" sx={{ m: 0, ps: 1.5, borderInlineStart: '3px solid', borderColor: 'divider' }}>
          <Typography variant="body2" dir="auto" sx={{ whiteSpace: 'pre-line' }}>
            {letter.declineReason}
          </Typography>
        </Box>
      )}
      <Box sx={{ display: 'flex', flexWrap: 'wrap', gap: 1 }}>
        {canWrite && letter.status === 'DRAFT' && (
          <>
            <Button size="small" variant="contained" onClick={() => onConfirm('send')}>
              {t('hiring.letter.send')}
            </Button>
            <Button size="small" variant="outlined" onClick={onEdit}>
              {t('hiring.letter.edit')}
            </Button>
          </>
        )}
        <Button size="small" variant="outlined" loading={isLoading} onClick={() => void save()}>
          {t(letter.status === 'SIGNED' ? 'hiring.letter.signedPdf' : 'hiring.letter.pdf')}
        </Button>
        {canWrite && letter.status === 'DRAFT' && (
          <Button size="small" color="secondary" onClick={() => onConfirm('delete')}>
            {t('hiring.letter.delete')}
          </Button>
        )}
        {canWrite && awaiting && (
          <Button size="small" color="error" onClick={() => onConfirm('withdraw')}>
            {t('hiring.letter.withdraw')}
          </Button>
        )}
      </Box>
    </Box>
  );
}
