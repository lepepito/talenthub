import Box from '@mui/material/Box';
import Button from '@mui/material/Button';
import Dialog from '@mui/material/Dialog';
import DialogActions from '@mui/material/DialogActions';
import DialogContent from '@mui/material/DialogContent';
import DialogContentText from '@mui/material/DialogContentText';
import DialogTitle from '@mui/material/DialogTitle';
import Typography from '@mui/material/Typography';
import { useId } from 'react';
import { useTranslation } from 'react-i18next';
import { useCompanySiteQuery } from '../../api/api';
import { CopyButton, CopyField } from '../../ui/CopyField';

/** Un lien de l'offre par canal : la source des candidatures est reconnue à l'arrivée (A4). */
export function ShareDialog({ slug, onClose }: { slug: string; onClose: () => void }) {
  const { t } = useTranslation();
  const titleId = useId();
  const { data: site } = useCompanySiteQuery();
  const link = site ? `${site.url}/offres/${slug}` : '';
  const channels = [
    { label: 'LinkedIn', source: 'linkedin' },
    { label: 'Rekrute', source: 'rekrute' },
    { label: 'ANAPEC', source: 'anapec' },
    { label: 'Indeed', source: 'indeed' },
    { label: 'Facebook', source: 'facebook' },
    { label: t('distribution.referral'), source: 'cooptation' },
  ];

  return (
    <Dialog open onClose={onClose} fullWidth maxWidth="sm" aria-labelledby={titleId}>
      <DialogTitle id={titleId}>{t('distribution.share')}</DialogTitle>
      <DialogContent sx={{ display: 'grid', gap: 2, pt: '8px !important' }}>
        <DialogContentText>{t('distribution.shareText')}</DialogContentText>
        {site && (
          <>
            <CopyField label={t('distribution.direct')} value={link} />
            <Box component="ul" sx={{ m: 0, p: 0, listStyle: 'none', borderTop: 1, borderColor: 'divider' }}>
              {channels.map((channel) => (
                <Box
                  component="li"
                  key={channel.source}
                  sx={{ display: 'flex', alignItems: 'center', gap: 2, py: 0.75, borderBottom: 1, borderColor: 'divider' }}
                >
                  <Box sx={{ flex: 1, minWidth: 0 }}>
                    <Typography variant="subtitle2">{channel.label}</Typography>
                    <Typography variant="body2" color="textSecondary">
                      <bdi dir="ltr">?source={channel.source}</bdi>
                    </Typography>
                  </Box>
                  <CopyButton
                    value={`${link}?source=${channel.source}`}
                    text={t('distribution.copy')}
                    label={t('common.copyOf', { label: channel.label })}
                  />
                </Box>
              ))}
            </Box>
          </>
        )}
      </DialogContent>
      <DialogActions sx={{ px: 3, pb: 2.5 }}>
        <Button onClick={onClose}>{t('common.close')}</Button>
      </DialogActions>
    </Dialog>
  );
}
