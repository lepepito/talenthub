import AddRounded from '@mui/icons-material/AddRounded';
import ArrowDownwardRounded from '@mui/icons-material/ArrowDownwardRounded';
import ArrowUpwardRounded from '@mui/icons-material/ArrowUpwardRounded';
import DeleteOutlineRounded from '@mui/icons-material/DeleteOutlineRounded';
import FactCheckOutlined from '@mui/icons-material/FactCheckOutlined';
import Alert from '@mui/material/Alert';
import Box from '@mui/material/Box';
import Button from '@mui/material/Button';
import Checkbox from '@mui/material/Checkbox';
import FormControlLabel from '@mui/material/FormControlLabel';
import IconButton from '@mui/material/IconButton';
import MenuItem from '@mui/material/MenuItem';
import TextField from '@mui/material/TextField';
import Typography from '@mui/material/Typography';
import { useState, type FormEvent } from 'react';
import { useTranslation } from 'react-i18next';
import { useAssessmentsQuery, useMessageTemplatesQuery } from '../../api/api';
import { errorMessage } from '../../api/errors';
import type { Stage, StageInput, StageKind } from '../../api/types';

const KINDS: StageKind[] = ['SCREENING', 'PHONE', 'TEST', 'INTERVIEW', 'OFFER', 'HIRED', 'OTHER'];
const MAX = 12;

/** Une étape en cours d'édition ; `key` reste stable même pour une étape pas encore enregistrée. */
type Row = StageInput & { key: string };

const toRows = (stages: Stage[]): Row[] =>
  stages.map(({ id, name, kind, emailTemplate, autoAdvance, assessmentId }) => ({
    key: id,
    id,
    name,
    kind,
    emailTemplate,
    autoAdvance,
    assessmentId,
  }));

const toInput = (rows: Row[]): StageInput[] =>
  rows.map(({ id, name, kind, emailTemplate, autoAdvance, assessmentId }, index) => {
    const test = kind === 'TEST' ? assessmentId : null;
    // Après les critères : depuis les premières étapes seulement. Après un test : depuis l'étape qui l'envoie.
    // Jamais depuis la dernière étape.
    const kept =
      autoAdvance === 'KNOCKOUT_PASSED'
        ? isReachable(rows, index)
        : autoAdvance === 'TEST_PASSED' && test !== null && index < rows.length - 1;
    return { id, name: name.trim(), kind, emailTemplate, autoAdvance: kept ? autoAdvance : 'NONE', assessmentId: test };
  });

const isReachable = (rows: Row[], index: number) =>
  index < rows.length - 1 && rows.slice(0, index).every((row) => row.autoAdvance === 'KNOCKOUT_PASSED');

interface Props {
  stages: Stage[];
  readOnly?: boolean;
  saving: boolean;
  error?: unknown;
  onSave: (stages: StageInput[]) => void;
  /** Ouvre la grille d'évaluation d'une étape enregistrée. */
  onScorecard?: (stage: { id: string; name: string }) => void;
}

export function PipelineEditor({ stages, readOnly, saving, error, onSave, onScorecard }: Props) {
  const { t, i18n } = useTranslation();
  const [rows, setRows] = useState(() => toRows(stages));
  const { data: templates = [] } = useMessageTemplatesQuery();
  const { data: assessments = [] } = useAssessmentsQuery();
  const dirty = JSON.stringify(toInput(rows)) !== JSON.stringify(toInput(toRows(stages)));

  // Seuls les messages d'avancement et les modèles de l'entreprise conviennent à une étape.
  const choices = [...new Set(templates.map((item) => item.key))]
    .filter((key) => key === 'stage-advanced' || key.startsWith('custom-') || rows.some((r) => r.emailTemplate === key))
    .map((key) => ({
      key,
      name: (templates.find((item) => item.key === key && item.locale === i18n.language) ??
        templates.find((item) => item.key === key))!.name,
    }));

  const patch = (key: string, changes: Partial<StageInput>) =>
    setRows((current) => current.map((row) => (row.key === key ? { ...row, ...changes } : row)));
  const move = (index: number, delta: number) =>
    setRows((current) => {
      const next = [...current];
      const [row] = next.splice(index, 1);
      next.splice(index + delta, 0, row!);
      return next;
    });

  const submit = (event: FormEvent) => {
    event.preventDefault();
    onSave(toInput(rows));
  };

  return (
    <Box component="form" onSubmit={submit} noValidate sx={{ display: 'grid', gap: 2, maxWidth: 760 }}>
      <Box component="ol" sx={{ listStyle: 'none', m: 0, p: 0, display: 'grid' }}>
        {rows.map((row, index) => {
          const name = row.name || String(index + 1);
          return (
            <Box component="li" key={row.key} sx={{ borderTop: 1, borderColor: 'divider', py: 2, display: 'grid', gap: 1 }}>
              <Box sx={{ display: 'flex', flexWrap: 'wrap', gap: 1, alignItems: 'center' }}>
                <Typography aria-hidden sx={{ width: 24, fontWeight: 700, color: 'text.secondary' }}>
                  {index + 1}
                </Typography>
                <TextField
                  label={t('pipeline.name')}
                  value={row.name}
                  onChange={(e) => patch(row.key, { name: e.target.value })}
                  disabled={readOnly}
                  slotProps={{ htmlInput: { maxLength: 60, dir: 'auto' } }}
                  sx={{ flex: '2 1 180px', width: 'auto' }}
                />
                <TextField
                  select
                  label={t('pipeline.kind')}
                  value={row.kind}
                  onChange={(e) => patch(row.key, { kind: e.target.value as StageKind })}
                  disabled={readOnly}
                  sx={{ flex: '1 1 130px', width: 'auto' }}
                >
                  {KINDS.map((kind) => (
                    <MenuItem key={kind} value={kind}>
                      {t(`pipeline.kinds.${kind}`)}
                    </MenuItem>
                  ))}
                </TextField>
                <TextField
                  select
                  label={t('pipeline.email')}
                  value={choices.some((c) => c.key === row.emailTemplate) ? row.emailTemplate : ''}
                  onChange={(e) => patch(row.key, { emailTemplate: e.target.value || null })}
                  disabled={readOnly}
                  slotProps={{ select: { displayEmpty: true }, inputLabel: { shrink: true } }}
                  sx={{ flex: '3 1 270px', width: 'auto' }}
                >
                  <MenuItem value="">{t('pipeline.noEmail')}</MenuItem>
                  {choices.map((choice) => (
                    <MenuItem key={choice.key} value={choice.key}>
                      {choice.name}
                    </MenuItem>
                  ))}
                </TextField>
                {!readOnly && (
                  <Box sx={{ display: 'flex', marginInlineStart: 'auto' }}>
                    <IconButton size="small" disabled={index === 0} onClick={() => move(index, -1)} aria-label={t('pipeline.up', { name })}>
                      <ArrowUpwardRounded fontSize="small" />
                    </IconButton>
                    <IconButton size="small" disabled={index === rows.length - 1} onClick={() => move(index, 1)} aria-label={t('pipeline.down', { name })}>
                      <ArrowDownwardRounded fontSize="small" />
                    </IconButton>
                    <IconButton
                      size="small"
                      disabled={rows.length === 1}
                      onClick={() => setRows((current) => current.filter((r) => r.key !== row.key))}
                      aria-label={t('pipeline.remove', { name })}
                    >
                      <DeleteOutlineRounded fontSize="small" />
                    </IconButton>
                  </Box>
                )}
              </Box>
              {onScorecard && row.id && (
                <Button
                  size="small"
                  startIcon={<FactCheckOutlined />}
                  onClick={() => onScorecard({ id: row.id!, name: row.name })}
                  sx={{ justifySelf: 'start', marginInlineStart: 3 }}
                >
                  {t('evaluations.grid.button')}
                </Button>
              )}
              {row.kind === 'TEST' && (
                <Box sx={{ display: 'flex', flexWrap: 'wrap', gap: 1, alignItems: 'center', marginInlineStart: 3 }}>
                  <TextField
                    select
                    size="small"
                    label={t('pipeline.test')}
                    value={assessments.some((a) => a.id === row.assessmentId) ? row.assessmentId : ''}
                    onChange={(e) => {
                      const test = assessments.find((a) => a.id === e.target.value);
                      // Sans seuil de réussite, rien ne peut faire avancer le candidat.
                      patch(row.key, {
                        assessmentId: test?.id ?? null,
                        ...(row.autoAdvance === 'TEST_PASSED' && !test?.passScore && { autoAdvance: 'NONE' }),
                      });
                    }}
                    disabled={readOnly}
                    slotProps={{ select: { displayEmpty: true }, inputLabel: { shrink: true } }}
                    sx={{ flex: '1 1 260px', maxWidth: 420, width: 'auto' }}
                  >
                    <MenuItem value="">{t('pipeline.noTest')}</MenuItem>
                    {assessments.map((assessment) => (
                      <MenuItem key={assessment.id} value={assessment.id}>
                        <bdi>{assessment.title}</bdi>
                      </MenuItem>
                    ))}
                  </TextField>
                  {index < rows.length - 1 &&
                    assessments.some((a) => a.id === row.assessmentId && a.passScore !== null) && (
                      <FormControlLabel
                        disabled={readOnly}
                        control={
                          <Checkbox
                            size="small"
                            checked={row.autoAdvance === 'TEST_PASSED'}
                            onChange={(e) => patch(row.key, { autoAdvance: e.target.checked ? 'TEST_PASSED' : 'NONE' })}
                          />
                        }
                        label={<Typography variant="body2">{t('pipeline.afterPass')}</Typography>}
                      />
                    )}
                </Box>
              )}
              {isReachable(rows, index) && row.autoAdvance !== 'TEST_PASSED' && (
                <FormControlLabel
                  sx={{ marginInlineStart: 3 }}
                  disabled={readOnly}
                  control={
                    <Checkbox
                      size="small"
                      checked={row.autoAdvance === 'KNOCKOUT_PASSED'}
                      onChange={(e) => patch(row.key, { autoAdvance: e.target.checked ? 'KNOCKOUT_PASSED' : 'NONE' })}
                    />
                  }
                  label={<Typography variant="body2">{t('pipeline.auto')}</Typography>}
                />
              )}
            </Box>
          );
        })}
      </Box>
      {error !== undefined && <Alert severity="error">{errorMessage(error, t)}</Alert>}
      {!readOnly && (
        <Box sx={{ display: 'flex', flexWrap: 'wrap', gap: 1 }}>
          <Button
            startIcon={<AddRounded />}
            disabled={rows.length >= MAX}
            onClick={() =>
              setRows((current) => {
                const row: Row = {
                  key: crypto.randomUUID(),
                  id: null,
                  name: '',
                  kind: 'OTHER',
                  emailTemplate: null,
                  autoAdvance: 'NONE',
                  assessmentId: null,
                };
                // L'embauche reste la dernière étape.
                const at = current.at(-1)?.kind === 'HIRED' ? current.length - 1 : current.length;
                return current.toSpliced(at, 0, row);
              })
            }
          >
            {t('pipeline.add')}
          </Button>
          <Button
            type="submit"
            variant="contained"
            loading={saving}
            disabled={!dirty || rows.some((row) => !row.name.trim())}
          >
            {t('pipeline.save')}
          </Button>
        </Box>
      )}
    </Box>
  );
}
