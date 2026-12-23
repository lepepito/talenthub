import AddRounded from '@mui/icons-material/AddRounded';
import DeleteOutlined from '@mui/icons-material/DeleteOutlined';
import Box from '@mui/material/Box';
import Button from '@mui/material/Button';
import Checkbox from '@mui/material/Checkbox';
import FormControlLabel from '@mui/material/FormControlLabel';
import FormGroup from '@mui/material/FormGroup';
import FormLabel from '@mui/material/FormLabel';
import IconButton from '@mui/material/IconButton';
import MenuItem from '@mui/material/MenuItem';
import Paper from '@mui/material/Paper';
import Radio from '@mui/material/Radio';
import RadioGroup from '@mui/material/RadioGroup';
import TextField from '@mui/material/TextField';
import Typography from '@mui/material/Typography';
import { useTranslation } from 'react-i18next';
import type { QuestionType } from '../../api/types';
import { newKey, optionList, type QuestionDraft } from './offerForm';

const TYPES: QuestionType[] = ['YES_NO', 'CHOICE', 'NUMBER', 'TEXT'];
const MAX = 10;

const newQuestion = (): QuestionDraft => ({
  key: newKey(),
  id: null,
  label: '',
  type: 'YES_NO',
  options: '',
  required: true,
  eliminatory: false,
  acceptedAnswers: [],
  minimum: '',
});

export function QuestionsField({ value, onChange }: { value: QuestionDraft[]; onChange: (next: QuestionDraft[]) => void }) {
  const { t } = useTranslation();
  const update = (key: string, patch: Partial<QuestionDraft>) =>
    onChange(value.map((q) => (q.key === key ? { ...q, ...patch } : q)));

  return (
    <Box sx={{ display: 'grid', gap: 1.5 }}>
      {value.map((question, index) => (
        <Paper key={question.key} variant="outlined" sx={{ p: 2, display: 'grid', gap: 1.5 }}>
          <Box sx={{ display: 'flex', alignItems: 'center', gap: 1 }}>
            <Typography variant="h3" component="h3" sx={{ flex: 1 }}>
              {t('offers.questions.number', { number: index + 1 })}
            </Typography>
            <IconButton
              onClick={() => onChange(value.filter((q) => q.key !== question.key))}
              aria-label={t('offers.questions.remove', { number: index + 1 })}
            >
              <DeleteOutlined fontSize="small" />
            </IconButton>
          </Box>
          <Box sx={{ display: 'grid', gap: 1.5, gridTemplateColumns: { sm: '1fr 200px' } }}>
            <TextField
              label={t('offers.questions.label')}
              value={question.label}
              onChange={(e) => update(question.key, { label: e.target.value })}
              slotProps={{ htmlInput: { maxLength: 300 } }}
            />
            <TextField
              select
              label={t('offers.questions.type')}
              value={question.type}
              onChange={(e) =>
                update(question.key, { type: e.target.value as QuestionType, acceptedAnswers: [], eliminatory: false })
              }
            >
              {TYPES.map((type) => (
                <MenuItem key={type} value={type}>
                  {t(`offers.questions.types.${type}`)}
                </MenuItem>
              ))}
            </TextField>
          </Box>
          {question.type === 'CHOICE' && (
            <TextField
              label={t('offers.questions.options')}
              helperText={t('offers.questions.optionsHint')}
              value={question.options}
              onChange={(e) => update(question.key, { options: e.target.value })}
              multiline
              minRows={3}
            />
          )}
          <Box sx={{ display: 'flex', flexWrap: 'wrap', columnGap: 3 }}>
            <FormControlLabel
              control={
                <Checkbox
                  checked={question.required || question.eliminatory}
                  disabled={question.eliminatory}
                  onChange={(e) => update(question.key, { required: e.target.checked })}
                />
              }
              label={t('offers.questions.required')}
            />
            {question.type !== 'TEXT' && (
              <FormControlLabel
                control={
                  <Checkbox
                    checked={question.eliminatory}
                    onChange={(e) => update(question.key, { eliminatory: e.target.checked })}
                  />
                }
                label={t('offers.questions.eliminatory')}
              />
            )}
          </Box>
          {question.eliminatory && <Expected question={question} update={(patch) => update(question.key, patch)} />}
        </Paper>
      ))}
      {value.length < MAX && (
        <Box>
          <Button startIcon={<AddRounded />} onClick={() => onChange([...value, newQuestion()])}>
            {t('offers.questions.add')}
          </Button>
        </Box>
      )}
    </Box>
  );
}

/** La réponse attendue d'une question éliminatoire. */
function Expected({ question, update }: { question: QuestionDraft; update: (patch: Partial<QuestionDraft>) => void }) {
  const { t } = useTranslation();
  const label = t('offers.questions.expected');

  if (question.type === 'NUMBER') {
    return (
      <TextField
        label={t('offers.questions.minimum')}
        type="number"
        value={question.minimum}
        onChange={(e) => update({ minimum: e.target.value })}
        sx={{ maxWidth: 240 }}
      />
    );
  }
  if (question.type === 'YES_NO') {
    return (
      <Box>
        <FormLabel id={`${question.key}-expected`}>{label}</FormLabel>
        <RadioGroup
          row
          aria-labelledby={`${question.key}-expected`}
          value={question.acceptedAnswers[0] ?? ''}
          onChange={(e) => update({ acceptedAnswers: [e.target.value] })}
        >
          <FormControlLabel value="yes" control={<Radio />} label={t('common.yes')} />
          <FormControlLabel value="no" control={<Radio />} label={t('common.no')} />
        </RadioGroup>
      </Box>
    );
  }
  return (
    <Box component="fieldset" sx={{ border: 0, m: 0, p: 0 }}>
      <FormLabel component="legend">{label}</FormLabel>
      <FormGroup row>
        {optionList(question.options).map((option) => (
          <FormControlLabel
            key={option}
            control={
              <Checkbox
                checked={question.acceptedAnswers.includes(option)}
                onChange={(e) =>
                  update({
                    acceptedAnswers: e.target.checked
                      ? [...question.acceptedAnswers, option]
                      : question.acceptedAnswers.filter((a) => a !== option),
                  })
                }
              />
            }
            label={option}
          />
        ))}
      </FormGroup>
    </Box>
  );
}
