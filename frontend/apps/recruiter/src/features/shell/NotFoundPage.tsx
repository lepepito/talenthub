import Button from '@mui/material/Button';
import { useTranslation } from 'react-i18next';
import { Link } from 'react-router';
import { PageHeader } from '../../ui/PageHeader';

export function NotFoundPage() {
  const { t } = useTranslation();
  return (
    <>
      <PageHeader title={t('common.notFoundTitle')} description={t('common.notFoundText')} />
      <Button component={Link} to="/" variant="outlined">
        {t('common.backHome')}
      </Button>
    </>
  );
}
