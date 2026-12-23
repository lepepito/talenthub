import InputAdornment from '@mui/material/InputAdornment';
import TextField from '@mui/material/TextField';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { useRequestApprovalMutation } from '../../api/api';
import { FormDialog } from '../../ui/FormDialog';
import { useToast } from '../../ui/Toast';

/** Demande de validation : un message et le budget aident les valideurs à décider. */
export function RequestDialog({ offerId, currency, onClose }: { offerId: string; currency: string; onClose: () => void }) {
  const { t } = useTranslation();
  const toast = useToast();
  const [request, { isLoading, error }] = useRequestApprovalMutation();
  const [note, setNote] = useState('');
  const [budget, setBudget] = useState('');

  const submit = async () => {
    const result = await request({
      offerId,
      note: note.trim() || undefined,
      budget: budget ? Number(budget) : undefined,
    });
    if (!result.error) {
      toast(t('approvals.sent'));
      onClose();
    }
  };

  return (
    <FormDialog
      title={t('approvals.request')}
      action={t('approvals.send')}
      loading={isLoading}
      error={error}
      onSubmit={() => void submit()}
      onClose={onClose}
    >
      <TextField
        label={t('approvals.budget')}
        value={budget}
        onChange={(e) => setBudget(e.target.value.replace(/\D/g, '').slice(0, 9))}
        helperText={t('approvals.budgetHint')}
        slotProps={{
          htmlInput: { inputMode: 'numeric', dir: 'ltr' },
          input: { endAdornment: <InputAdornment position="end">{currency}</InputAdornment> },
        }}
      />
      <TextField
        label={t('approvals.note')}
        value={note}
        onChange={(e) => setNote(e.target.value)}
        multiline
        minRows={3}
        slotProps={{ htmlInput: { maxLength: 1000, dir: 'auto' } }}
      />
    </FormDialog>
  );
}
