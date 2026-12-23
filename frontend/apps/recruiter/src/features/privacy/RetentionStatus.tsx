import Alert from '@mui/material/Alert';
import Box from '@mui/material/Box';
import Button from '@mui/material/Button';
import LinearProgress from '@mui/material/LinearProgress';
import Table from '@mui/material/Table';
import TableBody from '@mui/material/TableBody';
import TableCell from '@mui/material/TableCell';
import TableHead from '@mui/material/TableHead';
import TableRow from '@mui/material/TableRow';
import Typography from '@mui/material/Typography';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { useRetentionQuery, useRunRetentionMutation } from '../../api/api';
import { errorMessage } from '../../api/errors';
import { formatDate } from '../../i18n/format';
import { ConfirmDialog } from '../../ui/ConfirmDialog';
import { useToast } from '../../ui/Toast';

const SHOWN = 8;

/** Les dossiers bientôt effacés, et la purge à la demande. Réservé à l'administrateur. */
export function RetentionStatus() {
  const { t, i18n } = useTranslation();
  const toast = useToast();
  const { data, error } = useRetentionQuery();
  const [run, { isLoading: running }] = useRunRetentionMutation();
  const [confirming, setConfirming] = useState(false);

  if (error) return <Alert severity="error">{errorMessage(error, t)}</Alert>;
  if (!data) return <LinearProgress aria-label={t('common.loading')} />;

  const today = new Date().toLocaleDateString('sv-SE');
  const due = data.expiringSoon.filter((person) => person.expiresOn <= today).length;

  const purge = async () => {
    const result = await run();
    toast(result.error ? errorMessage(result.error, t) : t('privacy.retention.ran', { count: result.data.erased }));
  };

  return (
    <Box sx={{ display: 'grid', gap: 1.5, justifyItems: 'start' }}>
      <Typography>
        {data.expiringSoon.length === 0
          ? t('privacy.retention.none')
          : t('privacy.retention.soon', { count: data.expiringSoon.length })}
      </Typography>
      {data.expiringSoon.length > 0 && (
        <Table size="small">
          <TableHead>
            <TableRow>
              <TableCell>{t('privacy.retention.person')}</TableCell>
              <TableCell>{t('privacy.retention.lastActivity')}</TableCell>
              <TableCell>{t('privacy.retention.expiresOn')}</TableCell>
            </TableRow>
          </TableHead>
          <TableBody>
            {data.expiringSoon.slice(0, SHOWN).map((person) => (
              <TableRow key={person.candidateId}>
                <TableCell>
                  <bdi>
                    {person.firstName} {person.lastName}
                  </bdi>
                </TableCell>
                <TableCell>{formatDate(person.lastActivity, i18n.language)}</TableCell>
                <TableCell>{formatDate(person.expiresOn, i18n.language)}</TableCell>
              </TableRow>
            ))}
          </TableBody>
        </Table>
      )}
      {data.expiringSoon.length > SHOWN && (
        <Typography variant="body2" color="text.secondary">
          {t('privacy.retention.more', { count: data.expiringSoon.length - SHOWN })}
        </Typography>
      )}
      <Typography variant="body2" color="text.secondary">
        {t('privacy.retention.erased', { count: data.erased })}
      </Typography>
      {due > 0 && (
        <Button variant="outlined" color="error" loading={running} onClick={() => setConfirming(true)}>
          {t('privacy.retention.run')}
        </Button>
      )}
      {confirming && (
        <ConfirmDialog
          title={t('privacy.retention.runTitle')}
          text={t('privacy.retention.runText', { count: due })}
          action={t('privacy.eraseConfirm')}
          destructive
          onConfirm={() => void purge()}
          onClose={() => setConfirming(false)}
        />
      )}
    </Box>
  );
}
