import Box from '@mui/material/Box';
import Button from '@mui/material/Button';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { useNavigate } from 'react-router';
import { useCompanyQuery, useCreateOfferMutation, useOfferActionMutation } from '../../api/api';
import { errorMessage } from '../../api/errors';
import type { OfferData } from '../../api/types';
import { useAppSelector } from '../../app/store';
import { PageHeader } from '../../ui/PageHeader';
import { useToast } from '../../ui/Toast';
import { OfferEditor } from './OfferEditor';
import { emptyForm } from './offerForm';

export function NewOfferPage() {
  const { t } = useTranslation();
  const toast = useToast();
  const navigate = useNavigate();
  const userId = useAppSelector((s) => s.auth.user?.id ?? '');
  const { data: company } = useCompanyQuery();
  const [createOffer, { isLoading, error }] = useCreateOfferMutation();
  const [offerAction] = useOfferActionMutation();
  const [publishing, setPublishing] = useState(false);

  const create = async (data: OfferData, publish: boolean) => {
    setPublishing(publish);
    const created = await createOffer(data);
    if (created.error) return;
    const offer = created.data;
    if (publish) {
      const published = await offerAction({ id: offer.id, action: 'publish' });
      toast(published.error ? errorMessage(published.error, t) : t('offers.done.publish'));
    } else {
      toast(t('offers.done.create'));
    }
    void navigate(`/offres/${offer.id}`, { replace: true });
  };

  return (
    <Box sx={{ maxWidth: 760 }}>
      <PageHeader title={t('offers.new')} />
      {company && (
        <OfferEditor
          initial={emptyForm(company.defaultLocale, userId)}
          saving={isLoading && !publishing}
          error={error}
          onSubmit={(data) => void create(data, false)}
          actions={(data) => (
            <Button variant="contained" loading={isLoading && publishing} onClick={() => void create(data(), true)}>
              {t('offers.publish')}
            </Button>
          )}
        />
      )}
    </Box>
  );
}
