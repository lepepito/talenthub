import CheckRounded from '@mui/icons-material/CheckRounded';
import DeleteOutlineRounded from '@mui/icons-material/DeleteOutlineRounded';
import Box from '@mui/material/Box';
import Button from '@mui/material/Button';
import IconButton from '@mui/material/IconButton';
import MuiLink from '@mui/material/Link';
import Typography from '@mui/material/Typography';
import { useTranslation } from 'react-i18next';
import { Link } from 'react-router';
import { useCompleteReminderMutation, useDeleteReminderMutation } from '../../api/api';
import { errorMessage } from '../../api/errors';
import type { Reminder } from '../../api/types';
import { formatDate } from '../../i18n/format';
import { useToast } from '../../ui/Toast';

/** Relances à faire ; {@code showCandidate} hors de la fiche du candidat. */
export function ReminderList({ reminders, showCandidate, readOnly }: {
  reminders: Reminder[];
  showCandidate?: boolean;
  readOnly?: boolean;
}) {
  const { t, i18n } = useTranslation();
  const toast = useToast();
  const [complete] = useCompleteReminderMutation();
  const [remove] = useDeleteReminderMutation();
  const report = (result: { error?: unknown }) => {
    if (result.error) toast(errorMessage(result.error, t));
  };

  return (
    <Box component="ul" sx={{ listStyle: 'none', m: 0, p: 0 }}>
      {reminders.map((reminder) => (
        <Box
          component="li"
          key={reminder.id}
          sx={{ display: 'flex', flexWrap: 'wrap', alignItems: 'flex-start', gap: 1.5, borderTop: 1, borderColor: 'divider', py: 1.25, '&:first-of-type': { borderTop: 0 } }}
        >
          <Box sx={{ flex: '1 1 220px', minWidth: 0 }}>
            {showCandidate && (
              <Typography variant="subtitle2">
                {reminder.applicationId && reminder.offerId ? (
                  <MuiLink component={Link} to={`/offres/${reminder.offerId}?candidature=${reminder.applicationId}`} color="inherit">
                    <bdi>{reminder.candidateName}</bdi>
                  </MuiLink>
                ) : (
                  <bdi>{reminder.candidateName}</bdi>
                )}
              </Typography>
            )}
            <Typography variant="body2" dir="auto" sx={{ whiteSpace: 'pre-wrap', overflowWrap: 'anywhere', textDecoration: reminder.done ? 'line-through' : 'none' }}>
              {reminder.note}
            </Typography>
            <Typography variant="body2" color={reminder.overdue ? 'error' : 'textSecondary'}>
              {t(reminder.overdue ? 'talent.overdueSince' : 'talent.dueDate', { date: formatDate(reminder.dueOn, i18n.language) })}
              {reminder.assigneeName && `, ${t('talent.forWhom', { name: reminder.assigneeName })}`}
            </Typography>
          </Box>
          {!readOnly && (
            <Box sx={{ display: 'flex', gap: 0.5, alignItems: 'center' }}>
              {!reminder.done && (
                <Button size="small" variant="outlined" startIcon={<CheckRounded />} onClick={() => void complete(reminder.id).then(report)}>
                  {t('talent.done')}
                </Button>
              )}
              <IconButton size="small" aria-label={t('talent.deleteReminder')} onClick={() => void remove(reminder.id).then(report)}>
                <DeleteOutlineRounded fontSize="small" />
              </IconButton>
            </Box>
          )}
        </Box>
      ))}
    </Box>
  );
}
