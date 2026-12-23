import Box from '@mui/material/Box';
import Checkbox from '@mui/material/Checkbox';
import FormControl from '@mui/material/FormControl';
import FormControlLabel from '@mui/material/FormControlLabel';
import FormGroup from '@mui/material/FormGroup';
import FormHelperText from '@mui/material/FormHelperText';
import FormLabel from '@mui/material/FormLabel';
import TextField from '@mui/material/TextField';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { useOpenDecisionMutation, useUsersQuery } from '../../api/api';
import type { Offer } from '../../api/types';
import { FormDialog } from '../../ui/FormDialog';
import { useToast } from '../../ui/Toast';

/** Choisir qui donne son avis : les recruteurs, les administrateurs et le responsable de l'offre. */
export function AskDialog({
  applicationId,
  offer,
  onClose,
}: {
  applicationId: string;
  offer: Offer | undefined;
  onClose: () => void;
}) {
  const { t } = useTranslation();
  const toast = useToast();
  const { data: users = [] } = useUsersQuery();
  const [open, { isLoading, error }] = useOpenDecisionMutation();
  const [chosen, setChosen] = useState<string[] | null>(null);
  const [question, setQuestion] = useState('');
  const team = users.filter(
    (user) => user.active && (user.role === 'COMPANY_ADMIN' || user.role === 'RECRUITER' || user.id === offer?.managerId),
  );
  // Par défaut, le responsable du recrutement, s'il y en a un.
  const selected = chosen ?? team.filter((user) => user.id === offer?.managerId).map((user) => user.id);

  const toggle = (id: string) =>
    setChosen(selected.includes(id) ? selected.filter((value) => value !== id) : [...selected, id]);

  const submit = async () => {
    const result = await open({ applicationId, participantIds: selected, question: question.trim() || undefined });
    if (!result.error) {
      toast(t('hiring.decision.asked'));
      onClose();
    }
  };

  return (
    <FormDialog
      title={t('hiring.decision.ask')}
      action={t('hiring.decision.send')}
      loading={isLoading}
      disabled={!selected.length}
      error={error}
      onSubmit={() => void submit()}
      onClose={onClose}
    >
      <FormControl component="fieldset">
        <FormLabel component="legend">{t('hiring.decision.participants')}</FormLabel>
        <FormHelperText sx={{ m: 0 }}>{t('hiring.decision.participantsHint')}</FormHelperText>
        <FormGroup sx={{ mt: 0.5 }}>
          {team.map((user) => (
            <FormControlLabel
              key={user.id}
              control={<Checkbox checked={selected.includes(user.id)} onChange={() => toggle(user.id)} />}
              label={
                <Box component="span">
                  <bdi>{user.fullName}</bdi>
                  <Box component="span" sx={{ color: 'text.secondary' }}>
                    , {t(`roles.${user.role}`)}
                  </Box>
                </Box>
              }
            />
          ))}
        </FormGroup>
      </FormControl>
      <TextField
        label={t('hiring.decision.question')}
        value={question}
        onChange={(e) => setQuestion(e.target.value)}
        multiline
        minRows={2}
        slotProps={{ htmlInput: { maxLength: 500, dir: 'auto' } }}
      />
    </FormDialog>
  );
}
