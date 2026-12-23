import MenuItem from '@mui/material/MenuItem';
import TextField from '@mui/material/TextField';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { useCreateReminderMutation, useUsersQuery } from '../../api/api';
import { useAppSelector } from '../../app/store';
import { FormDialog } from '../../ui/FormDialog';
import { useToast } from '../../ui/Toast';
import { isoDay, inDays } from './dates';

/** Une relance datée : la personne choisie reçoit un e-mail le jour venu. */
export function ReminderDialog({ candidateId, applicationId, onClose }: {
  candidateId: string;
  applicationId: string | null;
  onClose: () => void;
}) {
  const { t } = useTranslation();
  const toast = useToast();
  const me = useAppSelector((s) => s.auth.user?.id ?? '');
  const { data: users = [] } = useUsersQuery();
  const team = users.filter((u) => u.active && (u.role === 'COMPANY_ADMIN' || u.role === 'RECRUITER'));
  const [create, { isLoading, error }] = useCreateReminderMutation();
  const [dueOn, setDueOn] = useState(() => isoDay(inDays(new Date(), 7)));
  const [assignee, setAssignee] = useState(me);
  const [note, setNote] = useState('');
  const [today] = useState(() => isoDay(new Date()));

  const submit = async () => {
    const result = await create({ candidateId, applicationId, assigneeId: assignee || null, dueOn, note });
    if (result.error) return;
    toast(t('talent.reminderAdded'));
    onClose();
  };

  return (
    <FormDialog
      title={t('talent.newReminder')}
      action={t('talent.saveReminder')}
      loading={isLoading}
      error={error}
      disabled={!note.trim() || !dueOn}
      onSubmit={() => void submit()}
      onClose={onClose}
    >
      <TextField
        type="date"
        label={t('talent.dueOn')}
        value={dueOn}
        onChange={(e) => setDueOn(e.target.value)}
        slotProps={{ inputLabel: { shrink: true }, htmlInput: { min: today } }}
      />
      <TextField
        label={t('talent.reminderNote')}
        value={note}
        onChange={(e) => setNote(e.target.value)}
        multiline
        minRows={2}
        autoFocus
        slotProps={{ htmlInput: { maxLength: 500 } }}
      />
      <TextField select label={t('talent.assignee')} value={team.some((u) => u.id === assignee) ? assignee : ''} onChange={(e) => setAssignee(e.target.value)}>
        {team.map((user) => (
          <MenuItem key={user.id} value={user.id}>
            <bdi>{user.fullName}</bdi>
          </MenuItem>
        ))}
      </TextField>
    </FormDialog>
  );
}
