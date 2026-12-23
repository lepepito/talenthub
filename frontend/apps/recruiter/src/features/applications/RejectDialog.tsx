import Alert from '@mui/material/Alert';
import Box from '@mui/material/Box';
import Button from '@mui/material/Button';
import Checkbox from '@mui/material/Checkbox';
import Dialog from '@mui/material/Dialog';
import DialogActions from '@mui/material/DialogActions';
import DialogContent from '@mui/material/DialogContent';
import DialogTitle from '@mui/material/DialogTitle';
import FormControlLabel from '@mui/material/FormControlLabel';
import MenuItem from '@mui/material/MenuItem';
import TextField from '@mui/material/TextField';
import Typography from '@mui/material/Typography';
import { useState, type FormEvent } from 'react';
import { useTranslation } from 'react-i18next';
import { useRejectApplicationsMutation } from '../../api/api';
import { errorMessage } from '../../api/errors';
import type { RejectionReason } from '../../api/types';
import { useToast } from '../../ui/Toast';

export const REASONS: RejectionReason[] = [
  'MISSING_SKILLS',
  'EXPERIENCE',
  'EDUCATION',
  'LANGUAGE',
  'LOCATION',
  'SALARY',
  'KNOCKOUT',
  'NOT_A_FIT',
  'NO_SHOW',
  'POSITION_FILLED',
  'OTHER',
];

interface Props {
  offerId: string;
  ids: string[];
  initialReason?: RejectionReason;
  onClose: () => void;
  onDone: () => void;
}

export function RejectDialog({ offerId, ids, initialReason, onClose, onDone }: Props) {
  const { t } = useTranslation();
  const toast = useToast();
  const [reason, setReason] = useState<RejectionReason>(initialReason ?? 'NOT_A_FIT');
  const [comment, setComment] = useState('');
  const [sendEmail, setSendEmail] = useState(true);
  const [reject, { isLoading, error }] = useRejectApplicationsMutation();

  const submit = async (event: FormEvent) => {
    event.preventDefault();
    const result = await reject({ offerId, ids, reason, comment: comment.trim(), sendEmail });
    if (result.error) return;
    const { updated, skipped } = result.data;
    toast(
      [t('applications.rejected', { count: updated }), skipped ? t('applications.skipped', { count: skipped }) : '']
        .filter(Boolean)
        .join('. '),
    );
    onDone();
  };

  return (
    <Dialog open onClose={onClose} fullWidth maxWidth="xs" aria-labelledby="reject-title">
      <Box component="form" onSubmit={(e: FormEvent) => void submit(e)} noValidate>
        <DialogTitle id="reject-title">{t('applications.rejectDialog.title', { count: ids.length })}</DialogTitle>
        <DialogContent sx={{ display: 'grid', gap: 2, pt: '8px !important' }}>
          {error && <Alert severity="error">{errorMessage(error, t)}</Alert>}
          <TextField
            select
            autoFocus
            label={t('applications.rejectDialog.reason')}
            value={reason}
            onChange={(e) => setReason(e.target.value as RejectionReason)}
          >
            {REASONS.map((value) => (
              <MenuItem key={value} value={value}>
                {t(`applications.reasons.${value}`)}
              </MenuItem>
            ))}
          </TextField>
          <TextField
            label={t('applications.rejectDialog.comment')}
            helperText={t('applications.rejectDialog.commentHint')}
            value={comment}
            onChange={(e) => setComment(e.target.value)}
            multiline
            minRows={2}
            slotProps={{ htmlInput: { maxLength: 2000, dir: 'auto' } }}
          />
          <Box>
            <FormControlLabel
              control={<Checkbox checked={sendEmail} onChange={(e) => setSendEmail(e.target.checked)} />}
              label={t('applications.rejectDialog.sendEmail')}
            />
            <Typography variant="body2" color="text.secondary">
              {t('applications.rejectDialog.sendEmailHint')}
            </Typography>
          </Box>
        </DialogContent>
        <DialogActions sx={{ px: 3, pb: 2.5 }}>
          <Button color="secondary" onClick={onClose}>
            {t('common.cancel')}
          </Button>
          <Button type="submit" variant="contained" color="error" loading={isLoading}>
            {t('applications.reject')}
          </Button>
        </DialogActions>
      </Box>
    </Dialog>
  );
}
