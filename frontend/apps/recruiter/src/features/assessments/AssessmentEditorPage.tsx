import AddRounded from '@mui/icons-material/AddRounded';
import ArrowDownwardRounded from '@mui/icons-material/ArrowDownwardRounded';
import ArrowUpwardRounded from '@mui/icons-material/ArrowUpwardRounded';
import CloseRounded from '@mui/icons-material/CloseRounded';
import DeleteOutlineRounded from '@mui/icons-material/DeleteOutlineRounded';
import Alert from '@mui/material/Alert';
import Box from '@mui/material/Box';
import Button from '@mui/material/Button';
import Checkbox from '@mui/material/Checkbox';
import IconButton from '@mui/material/IconButton';
import LinearProgress from '@mui/material/LinearProgress';
import MenuItem from '@mui/material/MenuItem';
import Paper from '@mui/material/Paper';
import Radio from '@mui/material/Radio';
import TextField from '@mui/material/TextField';
import Typography from '@mui/material/Typography';
import { useId, useState, type FormEvent } from 'react';
import { useTranslation } from 'react-i18next';
import { useNavigate, useParams } from 'react-router';
import { useAssessmentQuery, useDeleteAssessmentMutation, useSaveAssessmentMutation } from '../../api/api';
import { errorMessage } from '../../api/errors';
import type { Assessment, Locale, TestQuestionType } from '../../api/types';
import { useAppSelector } from '../../app/store';
import { LANGUAGES } from '../../i18n';
import { ConfirmDialog } from '../../ui/ConfirmDialog';
import { PageHeader } from '../../ui/PageHeader';
import { useToast } from '../../ui/Toast';
import { BackLink } from '../../ui/BackLink';
import {
  draftProblems,
  emptyDraft,
  isChoice,
  isValid,
  MAX_OPTIONS,
  MAX_QUESTIONS,
  newOption,
  newQuestion,
  toDraft,
  toInput,
  totalPoints,
  TYPES,
  withType,
  type Draft,
  type QuestionDraft,
  type QuestionProblem,
} from './draft';

export function AssessmentEditorPage() {
  const { id } = useParams();
  const { t } = useTranslation();
  const { currentData, error } = useAssessmentQuery(id!, { skip: !id });

  if (error) return <Alert severity="error">{errorMessage(error, t)}</Alert>;
  if (id && !currentData) return <LinearProgress aria-label={t('common.loading')} />;
  return <Editor key={id ?? 'new'} assessment={currentData ?? null} />;
}

function Editor({ assessment }: { assessment: Assessment | null }) {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const toast = useToast();
  const defaultLocale = useAppSelector((s) => s.auth.company?.defaultLocale ?? 'fr') as Locale;
  const [draft, setDraft] = useState<Draft>(() => (assessment ? toDraft(assessment) : emptyDraft(defaultLocale)));
  const [checked, setChecked] = useState(false);
  const [confirming, setConfirming] = useState(false);
  const [save, { isLoading: saving, error }] = useSaveAssessmentMutation();
  const [remove] = useDeleteAssessmentMutation();
  const problems = checked ? draftProblems(draft) : null;
  const written = { dir: draft.language === 'ar' ? 'rtl' : 'ltr', lang: draft.language } as const;

  const set = <K extends keyof Draft>(key: K, value: Draft[K]) => setDraft((current) => ({ ...current, [key]: value }));
  const setQuestion = (key: string, change: (question: QuestionDraft) => QuestionDraft) =>
    setDraft((current) => ({
      ...current,
      questions: current.questions.map((question) => (question.key === key ? change(question) : question)),
    }));
  const move = (index: number, delta: number) =>
    setDraft((current) => {
      const questions = [...current.questions];
      const [question] = questions.splice(index, 1);
      questions.splice(index + delta, 0, question!);
      return { ...current, questions };
    });

  const submit = async (event: FormEvent) => {
    event.preventDefault();
    setChecked(true);
    if (!isValid(draft)) return;
    const result = await save({ id: assessment?.id ?? null, ...toInput(draft) });
    if (result.error) return;
    toast(t('assessments.editor.saved'));
    setChecked(false);
    // Les nouvelles questions ont reçu leur identifiant : on repart de la version enregistrée.
    setDraft(toDraft(result.data));
    if (!assessment) void navigate(`/modeles/tests/${result.data.id}`, { replace: true });
  };

  const archive = async () => {
    const result = await remove(assessment!.id);
    if (result.error) {
      toast(errorMessage(result.error, t));
      return;
    }
    toast(t('assessments.editor.deleted'));
    void navigate('/modeles?type=tests', { replace: true });
  };

  return (
    <Box sx={{ maxWidth: 760 }}>
      <Box sx={{ mb: 1 }}>
        <BackLink to="/modeles?type=tests" label={t('assessments.editor.back')} />
      </Box>
      <PageHeader title={assessment ? assessment.title : t('assessments.new')} />
      <Box component="form" noValidate onSubmit={(e: FormEvent) => void submit(e)} sx={{ display: 'grid', gap: 2 }}>
        <TextField
          label={t('assessments.editor.title')}
          value={draft.title}
          onChange={(e) => set('title', e.target.value)}
          error={problems?.title}
          required
          slotProps={{ htmlInput: { maxLength: 150, ...written } }}
        />
        <Box sx={{ display: 'grid', gap: 2, gridTemplateColumns: { sm: '1.4fr 1fr 1fr' } }}>
          <TextField
            select
            label={t('assessments.editor.language')}
            value={draft.language}
            onChange={(e) => set('language', e.target.value as Locale)}
          >
            {LANGUAGES.map((language) => (
              <MenuItem key={language.code} value={language.code}>
                {language.label}
              </MenuItem>
            ))}
          </TextField>
          <NumberField
            label={t('assessments.editor.duration')}
            value={draft.duration}
            error={problems?.duration}
            onChange={(value) => set('duration', value)}
          />
          <NumberField
            label={t('assessments.editor.passScore')}
            value={draft.passScore}
            error={problems?.passScore}
            onChange={(value) => set('passScore', value)}
          />
        </Box>
        <Typography variant="body2" color="textSecondary" sx={{ mt: -1 }}>
          {t('assessments.editor.passScoreHint')}
        </Typography>
        <TextField
          label={t('assessments.editor.instructions')}
          helperText={t('assessments.editor.instructionsHint')}
          value={draft.instructions}
          onChange={(e) => set('instructions', e.target.value)}
          multiline
          minRows={2}
          slotProps={{ htmlInput: { maxLength: 3000, ...written } }}
        />

        <Box sx={{ display: 'flex', alignItems: 'baseline', justifyContent: 'space-between', gap: 2, mt: 2 }}>
          <Typography variant="h2">{t('assessments.editor.questions')}</Typography>
          <Typography variant="body2" color="textSecondary">
            {t('assessments.editor.total', { count: totalPoints(draft) })}
          </Typography>
        </Box>
        {draft.questions.map((question, index) => (
          <QuestionCard
            key={question.key}
            question={question}
            number={index + 1}
            count={draft.questions.length}
            problems={problems?.questions[index] ?? []}
            written={written}
            onChange={(change) => setQuestion(question.key, change)}
            onMove={(delta) => move(index, delta)}
            onRemove={() => set('questions', draft.questions.filter((q) => q.key !== question.key))}
          />
        ))}
        {problems?.noQuestion && <Alert severity="error">{t('assessments.editor.noQuestion')}</Alert>}
        <Box sx={{ display: 'flex', flexWrap: 'wrap', gap: 1, alignItems: 'center' }}>
          <Typography variant="body2" color="textSecondary">
            {t('assessments.editor.add')}
          </Typography>
          {TYPES.map((type) => (
            <Button
              key={type}
              size="small"
              variant="outlined"
              startIcon={<AddRounded />}
              disabled={draft.questions.length >= MAX_QUESTIONS}
              onClick={() => set('questions', [...draft.questions, newQuestion(type)])}
            >
              {t(`assessments.types.${type}`)}
            </Button>
          ))}
        </Box>

        {checked && !isValid(draft) && <Alert severity="error">{t('assessments.editor.incomplete')}</Alert>}
        {error !== undefined && <Alert severity="error">{errorMessage(error, t)}</Alert>}
        <Box sx={{ display: 'flex', flexWrap: 'wrap', gap: 1, mt: 1, borderTop: 1, borderColor: 'divider', pt: 2 }}>
          <Button type="submit" variant="contained" loading={saving}>
            {t('assessments.editor.save')}
          </Button>
          {assessment && (
            <Button color="error" startIcon={<DeleteOutlineRounded />} onClick={() => setConfirming(true)} sx={{ marginInlineStart: 'auto' }}>
              {t('assessments.editor.delete')}
            </Button>
          )}
        </Box>
      </Box>
      {confirming && (
        <ConfirmDialog
          title={t('assessments.editor.deleteTitle')}
          text={t('assessments.editor.deleteText')}
          action={t('assessments.editor.delete')}
          destructive
          onConfirm={() => void archive()}
          onClose={() => setConfirming(false)}
        />
      )}
    </Box>
  );
}

function NumberField({
  label,
  value,
  error,
  onChange,
  width,
}: {
  label: string;
  value: string;
  error?: boolean;
  onChange: (value: string) => void;
  width?: number;
}) {
  return (
    <TextField
      label={label}
      value={value}
      error={error}
      onChange={(e) => onChange(e.target.value.replace(/\D/g, '').slice(0, 3))}
      slotProps={{ htmlInput: { inputMode: 'numeric', dir: 'ltr' } }}
      sx={width ? { width } : undefined}
    />
  );
}

interface CardProps {
  question: QuestionDraft;
  number: number;
  count: number;
  problems: QuestionProblem[];
  written: { dir: 'rtl' | 'ltr'; lang: Locale };
  onChange: (change: (question: QuestionDraft) => QuestionDraft) => void;
  onMove: (delta: number) => void;
  onRemove: () => void;
}

function QuestionCard({ question, number, count, problems, written, onChange, onMove, onRemove }: CardProps) {
  const { t } = useTranslation();
  const headingId = useId();
  const has = (problem: QuestionProblem) => problems.includes(problem);
  const single = question.type === 'SINGLE_CHOICE';
  const patch = (changes: Partial<QuestionDraft>) => onChange((current) => ({ ...current, ...changes }));
  const mark = (key: string, correct: boolean) =>
    patch({
      options: question.options.map((option) =>
        option.key === key ? { ...option, correct } : single ? { ...option, correct: false } : option,
      ),
    });

  return (
    <Paper variant="outlined" role="group" aria-labelledby={headingId} sx={{ p: 2, display: 'grid', gap: 1.5, minWidth: 0 }}>
      <Box sx={{ display: 'flex', flexWrap: 'wrap', gap: 1.5, alignItems: 'center' }}>
        <Typography id={headingId} variant="h3" sx={{ marginInlineEnd: 'auto' }}>
          {t('assessments.editor.question', { number })}
        </Typography>
        <TextField
          select
          size="small"
          label={t('assessments.editor.type')}
          value={question.type}
          onChange={(e) => onChange((current) => withType(current, e.target.value as TestQuestionType))}
          sx={{ width: 180 }}
        >
          {TYPES.map((type) => (
            <MenuItem key={type} value={type}>
              {t(`assessments.types.${type}`)}
            </MenuItem>
          ))}
        </TextField>
        <TextField
          size="small"
          label={t('assessments.editor.points')}
          value={question.points}
          error={has('points')}
          onChange={(e) => patch({ points: e.target.value.replace(/\D/g, '').slice(0, 3) })}
          slotProps={{ htmlInput: { inputMode: 'numeric', dir: 'ltr' } }}
          sx={{ width: 90 }}
        />
        <Box sx={{ display: 'flex' }}>
          <IconButton size="small" disabled={number === 1} onClick={() => onMove(-1)} aria-label={t('assessments.editor.up', { number })}>
            <ArrowUpwardRounded fontSize="small" />
          </IconButton>
          <IconButton size="small" disabled={number === count} onClick={() => onMove(1)} aria-label={t('assessments.editor.down', { number })}>
            <ArrowDownwardRounded fontSize="small" />
          </IconButton>
          <IconButton size="small" disabled={count === 1} onClick={onRemove} aria-label={t('assessments.editor.remove', { number })}>
            <DeleteOutlineRounded fontSize="small" />
          </IconButton>
        </Box>
      </Box>
      <TextField
        label={t('assessments.editor.prompt')}
        value={question.prompt}
        error={has('prompt')}
        onChange={(e) => patch({ prompt: e.target.value })}
        multiline
        minRows={2}
        slotProps={{ htmlInput: { maxLength: 4000, ...written } }}
      />

      {isChoice(question.type) && (
        <Box sx={{ display: 'grid', gap: 1 }}>
          <Typography variant="body2" color={has('correct') || has('options') ? 'error' : 'textSecondary'}>
            {t(single ? 'assessments.editor.singleHint' : 'assessments.editor.multipleHint')}
          </Typography>
          {question.options.map((option, index) => {
            const Control = single ? Radio : Checkbox;
            return (
              <Box key={option.key} sx={{ display: 'flex', gap: 0.5, alignItems: 'center' }}>
                <Control
                  checked={option.correct}
                  onChange={(e) => mark(option.key, e.target.checked)}
                  name={`correct-${question.key}`}
                  slotProps={{ input: { 'aria-label': t('assessments.editor.correct', { number: index + 1 }) } }}
                />
                <TextField
                  size="small"
                  label={t('assessments.editor.option', { number: index + 1 })}
                  value={option.label}
                  error={has('options') && !option.label.trim()}
                  onChange={(e) =>
                    patch({
                      options: question.options.map((o) => (o.key === option.key ? { ...o, label: e.target.value } : o)),
                    })
                  }
                  slotProps={{ htmlInput: { maxLength: 500, ...written } }}
                />
                <IconButton
                  size="small"
                  disabled={question.options.length <= 2}
                  onClick={() => patch({ options: question.options.filter((o) => o.key !== option.key) })}
                  aria-label={t('assessments.editor.removeOption', { number: index + 1 })}
                >
                  <CloseRounded fontSize="small" />
                </IconButton>
              </Box>
            );
          })}
          <Button
            size="small"
            startIcon={<AddRounded />}
            disabled={question.options.length >= MAX_OPTIONS}
            onClick={() => patch({ options: [...question.options, newOption()] })}
            sx={{ justifySelf: 'start' }}
          >
            {t('assessments.editor.addOption')}
          </Button>
        </Box>
      )}

      {question.type === 'CODE' && (
        <>
          <Typography variant="body2" color="textSecondary">
            {t('assessments.editor.codeNote')}
          </Typography>
          <TextField
            label={t('assessments.editor.codeLanguage')}
            value={question.codeLanguage}
            onChange={(e) => patch({ codeLanguage: e.target.value })}
            slotProps={{ htmlInput: { maxLength: 30, dir: 'ltr' } }}
            sx={{ maxWidth: 240 }}
          />
          <TextField
            label={t('assessments.editor.starterCode')}
            value={question.starterCode}
            onChange={(e) => patch({ starterCode: e.target.value })}
            multiline
            minRows={3}
            slotProps={{
              htmlInput: { maxLength: 10_000, dir: 'ltr', spellCheck: false, style: { fontFamily: 'ui-monospace, monospace' } },
            }}
          />
        </>
      )}
    </Paper>
  );
}
