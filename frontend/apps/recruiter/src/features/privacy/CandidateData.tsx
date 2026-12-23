import DeleteForeverOutlined from '@mui/icons-material/DeleteForeverOutlined';
import DownloadOutlined from '@mui/icons-material/DownloadOutlined';
import Box from '@mui/material/Box';
import Button from '@mui/material/Button';
import Typography from '@mui/material/Typography';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { useEraseCandidateMutation, useExportCandidateMutation } from '../../api/api';
import { errorMessage } from '../../api/errors';
import type { Candidate } from '../../api/types';
import { useAppSelector } from '../../app/store';
import { ConfirmDialog } from '../../ui/ConfirmDialog';
import { useToast } from '../../ui/Toast';

/** Les demandes d'un candidat sur ses données : copie et suppression. */
export function CandidateData({ candidate }: { candidate: Candidate }) {
  const { t } = useTranslation();
  const toast = useToast();
  const isAdmin = useAppSelector((s) => s.auth.user?.role === 'COMPANY_ADMIN');
  const [exportData, { isLoading: exporting }] = useExportCandidateMutation();
  const [erase, { isLoading: erasing }] = useEraseCandidateMutation();
  const [confirming, setConfirming] = useState(false);
  const name = `${candidate.firstName} ${candidate.lastName}`;

  const download = async () => {
    const result = await exportData(candidate.id);
    if (result.error) {
      toast(errorMessage(result.error, t));
      return;
    }
    const link = document.createElement('a');
    link.href = result.data.url;
    link.download = result.data.filename;
    link.click();
    // Le temps que le navigateur lise le fichier.
    setTimeout(() => URL.revokeObjectURL(result.data.url), 60_000);
  };

  const confirm = async () => {
    const result = await erase(candidate.id);
    toast(result.error ? errorMessage(result.error, t) : t('privacy.erasedToast'));
  };

  return (
    <Box component="section" sx={{ borderTop: 1, borderColor: 'divider', pt: 2, mt: 2.5, display: 'grid', gap: 1.5 }}>
      <Box>
        <Typography variant="h3">{t('privacy.title')}</Typography>
        <Typography variant="body2" color="text.secondary" sx={{ mt: 0.5 }}>
          {t('privacy.hint')}
        </Typography>
      </Box>
      <Box sx={{ display: 'flex', flexWrap: 'wrap', gap: 1 }}>
        <Button variant="outlined" startIcon={<DownloadOutlined />} loading={exporting} onClick={() => void download()}>
          {t('privacy.export')}
        </Button>
        {isAdmin && (
          <Button color="error" startIcon={<DeleteForeverOutlined />} loading={erasing} onClick={() => setConfirming(true)}>
            {t('privacy.erase')}
          </Button>
        )}
      </Box>
      {confirming && (
        <ConfirmDialog
          title={t('privacy.eraseTitle', { name })}
          text={t('privacy.eraseText')}
          action={t('privacy.eraseConfirm')}
          destructive
          onConfirm={() => void confirm()}
          onClose={() => setConfirming(false)}
        />
      )}
    </Box>
  );
}
