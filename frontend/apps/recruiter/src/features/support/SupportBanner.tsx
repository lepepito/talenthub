import SupportAgentOutlined from '@mui/icons-material/SupportAgentOutlined';
import Alert from '@mui/material/Alert';
import Button from '@mui/material/Button';
import { useCallback, useEffect } from 'react';
import { useTranslation } from 'react-i18next';
import { useNavigate } from 'react-router';
import { useEndSupportMutation } from '../../api/api';
import { useAppSelector } from '../../app/store';
import { formatTime } from '../../i18n/format';

/**
 * Rappelle, sur chaque page, que l'on consulte l'espace d'un client. Reste monté même hors accès :
 * c'est lui qui ramène à la console quand l'accès se termine.
 */
export function SupportBanner() {
  const { t, i18n } = useTranslation();
  const navigate = useNavigate();
  const support = useAppSelector((s) => s.auth.support);
  const company = useAppSelector((s) => s.auth.company);
  const [endSupport, { isLoading }] = useEndSupportMutation();

  const end = useCallback(async () => {
    const companyId = company?.id;
    await endSupport();
    if (companyId) void navigate(`/plateforme/entreprises/${companyId}`);
  }, [company?.id, endSupport, navigate]);

  // À l'heure dite, on revient à la console sans attendre qu'une requête échoue.
  useEffect(() => {
    if (!support) return;
    const timer = window.setTimeout(() => void end(), Math.max(0, support.until - Date.now()));
    return () => window.clearTimeout(timer);
  }, [support, end]);

  if (!support || !company) return null;
  return (
    <Alert
      severity="warning"
      icon={<SupportAgentOutlined />}
      sx={{ mb: 3, alignItems: 'center', '@media print': { display: 'none' } }}
      action={
        <Button color="inherit" variant="outlined" size="small" loading={isLoading} onClick={() => void end()}>
          {t('support.end')}
        </Button>
      }
    >
      {t('support.banner', { company: company.name, time: formatTime(support.until, i18n.language) })}
    </Alert>
  );
}
