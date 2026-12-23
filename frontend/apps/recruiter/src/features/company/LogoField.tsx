import UploadRounded from '@mui/icons-material/UploadRounded';
import Alert from '@mui/material/Alert';
import Box from '@mui/material/Box';
import Button from '@mui/material/Button';
import Typography from '@mui/material/Typography';
import type { ChangeEvent } from 'react';
import { useTranslation } from 'react-i18next';
import { useRemoveLogoMutation, useUploadLogoMutation } from '../../api/api';
import { errorMessage } from '../../api/errors';
import type { Company } from '../../api/types';
import { useToast } from '../../ui/Toast';

/** Logo affiché en tête du site carrière ; il change dès qu'un fichier est choisi. */
export function LogoField({ company, disabled }: { company: Company; disabled: boolean }) {
  const { t } = useTranslation();
  const toast = useToast();
  const [upload, { isLoading, error }] = useUploadLogoMutation();
  const [remove, { isLoading: removing }] = useRemoveLogoMutation();

  const choose = async (event: ChangeEvent<HTMLInputElement>) => {
    const file = event.target.files?.[0];
    event.target.value = '';
    if (file && !(await upload(file)).error) toast(t('company.logoSaved'));
  };

  return (
    <Box>
      <Typography variant="subtitle2">{t('company.logo')}</Typography>
      <Box sx={{ display: 'flex', flexWrap: 'wrap', alignItems: 'center', gap: 2, mt: 1 }}>
        {company.logoType && (
          <Box
            component="img"
            // La version dans l'adresse évite d'afficher l'ancien logo gardé en cache.
            src={`/api/v1/public/companies/${company.slug}/logo?v=${company.version}`}
            alt={company.name}
            sx={{ maxHeight: 48, maxWidth: 200, border: 1, borderColor: 'divider', borderRadius: 1, p: 0.5, bgcolor: 'background.paper' }}
          />
        )}
        {!disabled && (
          <>
            <Button component="label" variant="outlined" startIcon={<UploadRounded />} loading={isLoading}>
              {t('company.uploadLogo')}
              <input type="file" accept="image/png,image/jpeg" hidden onChange={(e) => void choose(e)} />
            </Button>
            {company.logoType && (
              <Button
                color="secondary"
                loading={removing}
                onClick={() => void remove().then((r) => !r.error && toast(t('company.logoRemoved')))}
              >
                {t('company.removeLogo')}
              </Button>
            )}
          </>
        )}
      </Box>
      <Typography variant="body2" color="text.secondary" sx={{ mt: 0.5 }}>
        {t('company.logoHint')}
      </Typography>
      {error && (
        <Alert severity="error" sx={{ mt: 1 }}>
          {errorMessage(error, t)}
        </Alert>
      )}
    </Box>
  );
}
