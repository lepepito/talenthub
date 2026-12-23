import CheckRounded from '@mui/icons-material/CheckRounded';
import CloseRounded from '@mui/icons-material/CloseRounded';
import Alert from '@mui/material/Alert';
import Box from '@mui/material/Box';
import Button from '@mui/material/Button';
import Dialog from '@mui/material/Dialog';
import DialogActions from '@mui/material/DialogActions';
import DialogContent from '@mui/material/DialogContent';
import DialogTitle from '@mui/material/DialogTitle';
import LinearProgress from '@mui/material/LinearProgress';
import TextField from '@mui/material/TextField';
import Typography from '@mui/material/Typography';
import useMediaQuery from '@mui/material/useMediaQuery';
import { useTheme } from '@mui/material/styles';
import { useId, useState, type FormEvent } from 'react';
import { useTranslation } from 'react-i18next';
import { useAssessmentCopyQuery, useGradeAssessmentMutation } from '../../api/api';
import { errorMessage } from '../../api/errors';
import type { AssessmentCopy, Question } from '../../api/types';
import { useAppSelector } from '../../app/store';
import { comma, formatDateTime, formatNumber } from '../../i18n/format';
import { useToast } from '../../ui/Toast';
import { visuallyHidden } from '../../ui/visuallyHidden';
import { gradesToSend, parsePoints } from './grading';

/** La copie d'un candidat, question par question, avec la note de chacune. */
export function GradingDialog({ sessionId, onClose }: { sessionId: string; onClose: () => void }) {
  const { t } = useTranslation();
  const titleId = useId();
  const theme = useTheme();
  const small = useMediaQuery(theme.breakpoints.down('sm'));
  const { currentData: copy, error } = useAssessmentCopyQuery(sessionId, { refetchOnMountOrArgChange: true });

  return (
    <Dialog open onClose={onClose} fullWidth fullScreen={small} maxWidth="md" aria-labelledby={titleId}>
      {copy ? (
        <Copy key={sessionId} copy={copy} titleId={titleId} onClose={onClose} />
      ) : (
        <>
          <DialogTitle id={titleId}>{t('assessments.grading.loading')}</DialogTitle>
          <DialogContent>
            {error ? <Alert severity="error">{errorMessage(error, t)}</Alert> : <LinearProgress aria-label={t('common.loading')} />}
          </DialogContent>
          <DialogActions>
            <Button onClick={onClose}>{t('assessments.grading.close')}</Button>
          </DialogActions>
        </>
      )}
    </Dialog>
  );
}

function Copy({ copy, titleId, onClose }: { copy: AssessmentCopy; titleId: string; onClose: () => void }) {
  const { t, i18n } = useTranslation();
  const toast = useToast();
  const timeZone = useAppSelector((s) => s.auth.company?.timezone);
  const [grade, { isLoading, error }] = useGradeAssessmentMutation();
  const [points, setPoints] = useState<Record<string, string>>(() =>
    Object.fromEntries(Object.entries(copy.grades).map(([id, value]) => [id, String(value.points)])),
  );
  const [comments, setComments] = useState<Record<string, string>>(() =>
    Object.fromEntries(Object.entries(copy.grades).map(([id, value]) => [id, value.comment ?? ''])),
  );
  const [overall, setOverall] = useState(copy.gradingComment ?? '');
  const grades = gradesToSend(copy.questions, points, comments);
  const missing = copy.questions.length - (grades?.length ?? 0);
  const { summary } = copy;

  const submit = async (event: FormEvent) => {
    event.preventDefault();
    if (!grades) return;
    const result = await grade({
      applicationId: copy.applicationId,
      offerId: copy.offerId,
      id: summary.id,
      grades,
      comment: overall.trim() || null,
    });
    if (!result.error) {
      toast(t('assessments.grading.saved'));
      onClose();
    }
  };

  return (
    <Box component="form" noValidate onSubmit={(e: FormEvent) => void submit(e)} sx={{ display: 'contents' }}>
      <DialogTitle id={titleId}>
        {t('assessments.grading.title', { name: copy.candidateName })}
        <Typography variant="body2" color="textSecondary" component="span" sx={{ display: 'block' }}>
          <bdi>{summary.title}</bdi>
          {summary.score !== null && comma(i18n.language) + t('assessments.panel.score', { score: summary.score })}
        </Typography>
      </DialogTitle>
      <DialogContent dividers sx={{ display: 'grid', gap: 3, alignContent: 'start' }}>
        {copy.gradedByName && copy.gradedAt && (
          <Typography variant="body2" color="textSecondary">
            {t('assessments.grading.gradedBy', {
              name: copy.gradedByName,
              date: formatDateTime(copy.gradedAt, i18n.language, timeZone),
            })}
          </Typography>
        )}
        {copy.questions.map((question, index) => (
          <Box key={question.id} component="section" aria-labelledby={`q-${question.id}`} sx={{ display: 'grid', gap: 1 }}>
            <Typography id={`q-${question.id}`} variant="h3">
              {t('assessments.editor.question', { number: index + 1 })}
            </Typography>
            <Typography dir="auto" sx={{ whiteSpace: 'pre-wrap', overflowWrap: 'anywhere' }}>
              {question.prompt}
            </Typography>
            <Answered question={question} answer={copy.answers[question.id]} />
            <Box sx={{ display: 'grid', gap: 1, gridTemplateColumns: { sm: '150px 1fr' }, alignItems: 'start' }}>
              <TextField
                size="small"
                label={t('assessments.grading.points', { max: formatNumber(question.points, i18n.language) })}
                value={points[question.id] ?? ''}
                error={parsePoints(points[question.id], question.points) === 'invalid'}
                onChange={(e) => setPoints((current) => ({ ...current, [question.id]: e.target.value.slice(0, 6) }))}
                disabled={!copy.canGrade}
                slotProps={{ htmlInput: { inputMode: 'decimal', dir: 'ltr' } }}
              />
              <TextField
                size="small"
                label={t('assessments.grading.comment')}
                value={comments[question.id] ?? ''}
                onChange={(e) => setComments((current) => ({ ...current, [question.id]: e.target.value }))}
                disabled={!copy.canGrade}
                multiline
                slotProps={{ htmlInput: { maxLength: 1000, dir: 'auto' } }}
              />
            </Box>
          </Box>
        ))}
        <TextField
          label={t('assessments.grading.overall')}
          value={overall}
          onChange={(e) => setOverall(e.target.value)}
          disabled={!copy.canGrade}
          multiline
          minRows={2}
          slotProps={{ htmlInput: { maxLength: 2000, dir: 'auto' } }}
        />
        {error !== undefined && <Alert severity="error">{errorMessage(error, t)}</Alert>}
        {copy.canGrade && grades && missing > 0 && (
          <Alert severity="info">{t('assessments.grading.missing', { count: missing })}</Alert>
        )}
      </DialogContent>
      <DialogActions sx={{ px: 3, py: 2 }}>
        <Button color="secondary" onClick={onClose}>
          {t('assessments.grading.close')}
        </Button>
        {copy.canGrade && (
          <Button type="submit" variant="contained" loading={isLoading} disabled={!grades || grades.length === 0}>
            {t('assessments.grading.save')}
          </Button>
        )}
      </DialogActions>
    </Box>
  );
}

function Answered({ question, answer }: { question: Question; answer: AssessmentCopy['answers'][string] | undefined }) {
  const { t } = useTranslation();
  if (question.type === 'SINGLE_CHOICE' || question.type === 'MULTIPLE_CHOICE') {
    return (
      <Box component="ul" sx={{ listStyle: 'none', m: 0, p: 0, display: 'grid', gap: 0.5 }}>
        {question.options.map((option) => {
          const chosen = answer?.choices.includes(option.id) ?? false;
          return (
            <Box
              component="li"
              key={option.id}
              sx={{
                display: 'flex',
                alignItems: 'flex-start',
                gap: 1,
                px: 1.25,
                py: 0.5,
                border: 1,
                borderRadius: 1,
                borderColor: chosen ? (option.correct ? 'success.main' : 'error.main') : 'divider',
              }}
            >
              <Box sx={{ width: 20, display: 'flex', pt: 0.25 }}>
                {chosen ? (
                  option.correct ? (
                    <CheckRounded fontSize="small" color="success" />
                  ) : (
                    <CloseRounded fontSize="small" color="error" />
                  )
                ) : null}
              </Box>
              <Typography variant="body2" dir="auto" sx={{ flex: 1, overflowWrap: 'anywhere' }}>
                {option.label}
                {chosen && (
                  <Box component="span" sx={visuallyHidden}>
                    {' '}
                    ({t('assessments.grading.chosen')})
                  </Box>
                )}
              </Typography>
              {option.correct && (
                <Typography variant="body2" color="textSecondary">
                  {t('assessments.grading.expected')}
                </Typography>
              )}
            </Box>
          );
        })}
      </Box>
    );
  }
  if (!answer?.text) {
    return (
      <Typography variant="body2" color="textSecondary">
        {t('assessments.grading.noAnswer')}
      </Typography>
    );
  }
  return (
    <Box
      component={question.type === 'CODE' ? 'pre' : 'p'}
      dir={question.type === 'CODE' ? 'ltr' : 'auto'}
      tabIndex={question.type === 'CODE' ? 0 : undefined}
      sx={{
        m: 0,
        p: 1.25,
        bgcolor: 'background.default',
        borderRadius: 1,
        whiteSpace: 'pre-wrap',
        overflowWrap: 'anywhere',
        fontSize: question.type === 'CODE' ? '0.85rem' : '0.9rem',
        fontFamily: question.type === 'CODE' ? 'ui-monospace, SFMono-Regular, Consolas, monospace' : 'inherit',
      }}
    >
      {answer.text}
    </Box>
  );
}
