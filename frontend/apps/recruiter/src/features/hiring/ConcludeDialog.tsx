import FormControl from '@mui/material/FormControl';
import FormControlLabel from '@mui/material/FormControlLabel';
import FormLabel from '@mui/material/FormLabel';
import Radio from '@mui/material/Radio';
import RadioGroup from '@mui/material/RadioGroup';
import TextField from '@mui/material/TextField';
import { useId, useState } from 'react';
import { useTranslation } from 'react-i18next';
import { useConcludeDecisionMutation } from '../../api/api';
import type { Decision, DecisionOutcome } from '../../api/types';
import { FormDialog } from '../../ui/FormDialog';

/** La conclusion clôt les votes : la proposition ou le refus, avec une synthèse. */
export function ConcludeDialog({ decision, onClose }: { decision: Decision; onClose: () => void }) {
  const { t } = useTranslation();
  const labelId = useId();
  const [conclude, { isLoading, error }] = useConcludeDecisionMutation();
  const [outcome, setOutcome] = useState<DecisionOutcome | ''>('');
  const [conclusion, setConclusion] = useState('');
  const missing = decision.votes.filter((vote) => !vote.voted).length;

  const submit = async () => {
    if (!outcome) return;
    const result = await conclude({
      applicationId: decision.applicationId,
      id: decision.id,
      outcome,
      conclusion: conclusion.trim() || undefined,
    });
    if (!result.error) onClose();
  };

  return (
    <FormDialog
      title={t('hiring.decision.concludeTitle')}
      action={t('hiring.decision.record')}
      loading={isLoading}
      disabled={!outcome}
      error={error}
      onSubmit={() => void submit()}
      onClose={onClose}
    >
      <FormControl>
        <FormLabel id={labelId}>{t('hiring.decision.outcome')}</FormLabel>
        <RadioGroup
          aria-labelledby={labelId}
          value={outcome}
          onChange={(e) => setOutcome(e.target.value as DecisionOutcome)}
        >
          {(['HIRE', 'REJECT'] as const).map((value) => (
            <FormControlLabel key={value} value={value} control={<Radio />} label={t(`hiring.decision.outcomes.${value}`)} />
          ))}
        </RadioGroup>
      </FormControl>
      <TextField
        label={t('hiring.decision.conclusion')}
        value={conclusion}
        onChange={(e) => setConclusion(e.target.value)}
        multiline
        minRows={3}
        helperText={missing ? t('hiring.decision.missingVotes', { count: missing }) : undefined}
        slotProps={{ htmlInput: { maxLength: 2000, dir: 'auto' } }}
      />
    </FormDialog>
  );
}
