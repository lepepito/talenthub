import ContentCopyRounded from '@mui/icons-material/ContentCopyRounded';
import Alert from '@mui/material/Alert';
import Box from '@mui/material/Box';
import Button from '@mui/material/Button';
import LinearProgress from '@mui/material/LinearProgress';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { useNavigate, useParams } from 'react-router';
import { useDeleteOfferMutation, useOfferActionMutation, useOfferQuery, useUpdateOfferMutation } from '../../api/api';
import { errorMessage } from '../../api/errors';
import type { Offer, OfferData } from '../../api/types';
import { useAppSelector } from '../../app/store';
import { formatDate } from '../../i18n/format';
import { ConfirmDialog } from '../../ui/ConfirmDialog';
import { PageHeader } from '../../ui/PageHeader';
import { useToast } from '../../ui/Toast';
import { OfferEditor } from './OfferEditor';
import { toForm } from './offerForm';
import { StatusLabel } from './StatusLabel';

export function OfferPage() {
  const { id = '' } = useParams();
  const { t } = useTranslation();
  const { data: offer, isLoading, error } = useOfferQuery(id);

  if (isLoading) return <LinearProgress aria-label={t('common.loading')} />;
  if (!offer) return <Alert severity="error">{errorMessage(error, t)}</Alert>;
  return <OfferDetails offer={offer} />;
}

function OfferDetails({ offer }: { offer: Offer }) {
  const { t, i18n } = useTranslation();
  const toast = useToast();
  const navigate = useNavigate();
  const role = useAppSelector((s) => s.auth.user?.role);
  const [updateOffer, { isLoading: saving, error }] = useUpdateOfferMutation();
  const [offerAction, { isLoading: acting }] = useOfferActionMutation();
  const [deleteOffer] = useDeleteOfferMutation();
  const [confirm, setConfirm] = useState<'close' | 'delete' | null>(null);
  const canWrite = role !== 'HIRING_MANAGER';

  const save = async (data: OfferData) => {
    const result = await updateOffer({ ...data, id: offer.id });
    if (!result.error) toast(t('offers.done.save'));
    return !result.error;
  };

  const run = async (action: 'publish' | 'close' | 'archive' | 'duplicate') => {
    const result = await offerAction({ id: offer.id, action });
    if (result.error) {
      toast(errorMessage(result.error, t));
      return;
    }
    toast(t(`offers.done.${action}`));
    if (action === 'duplicate') void navigate(`/offres/${result.data.id}`);
  };

  const remove = async () => {
    const result = await deleteOffer(offer.id);
    if (result.error) {
      toast(errorMessage(result.error, t));
      return;
    }
    toast(t('offers.done.delete'));
    void navigate('/offres');
  };

  // Publier enregistre d'abord les changements affichés, pour ne pas publier une version ancienne.
  const publish = async (data: OfferData, dirty: boolean) => {
    if (dirty && !(await save(data))) return;
    await run('publish');
  };

  const status = offer.status;
  return (
    <Box sx={{ maxWidth: 760 }}>
      <PageHeader
        title={offer.title}
        actions={
          canWrite && (
            <Box sx={{ display: 'flex', flexWrap: 'wrap', gap: 1 }}>
              <Button startIcon={<ContentCopyRounded />} disabled={acting} onClick={() => void run('duplicate')}>
                {t('offers.duplicate')}
              </Button>
              {status === 'PUBLISHED' && (
                <Button color="warning" onClick={() => setConfirm('close')}>
                  {t('offers.close')}
                </Button>
              )}
              {status === 'CLOSED' && <Button onClick={() => void run('archive')}>{t('offers.archive')}</Button>}
              {status === 'DRAFT' && !offer.publishedAt && (
                <Button color="error" onClick={() => setConfirm('delete')}>
                  {t('common.delete')}
                </Button>
              )}
            </Box>
          )
        }
      />
      <Box sx={{ display: 'flex', flexWrap: 'wrap', gap: 3, mt: -2, mb: 3, color: 'text.secondary' }}>
        <StatusLabel status={status} />
        {offer.publishedAt && (
          <span>{t('offers.publishedOn', { date: formatDate(offer.publishedAt, i18n.language) })}</span>
        )}
        {offer.closesOn && <span>{t('offers.closesOnLabel', { date: formatDate(offer.closesOn, i18n.language) })}</span>}
      </Box>

      <OfferEditor
        key={offer.version}
        initial={toForm(offer)}
        version={offer.version}
        readOnly={!canWrite || status === 'ARCHIVED'}
        saving={saving}
        error={error}
        onSubmit={(data) => void save(data)}
        actions={(data, dirty) =>
          canWrite &&
          (status === 'DRAFT' || status === 'CLOSED') && (
            <Button variant="contained" disabled={acting || saving} onClick={() => void publish(data(), dirty)}>
              {t(status === 'DRAFT' ? 'offers.publish' : 'offers.republish')}
            </Button>
          )
        }
      />

      {confirm === 'close' && (
        <ConfirmDialog
          title={t('offers.confirmClose.title')}
          text={t('offers.confirmClose.text')}
          action={t('offers.close')}
          onConfirm={() => void run('close')}
          onClose={() => setConfirm(null)}
        />
      )}
      {confirm === 'delete' && (
        <ConfirmDialog
          title={t('offers.confirmDelete.title')}
          text={t('offers.confirmDelete.text')}
          action={t('common.delete')}
          destructive
          onConfirm={() => void remove()}
          onClose={() => setConfirm(null)}
        />
      )}
    </Box>
  );
}
