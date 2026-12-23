import ContentCopyRounded from '@mui/icons-material/ContentCopyRounded';
import ShareRounded from '@mui/icons-material/ShareRounded';
import Alert from '@mui/material/Alert';
import Box from '@mui/material/Box';
import Button from '@mui/material/Button';
import LinearProgress from '@mui/material/LinearProgress';
import Tab from '@mui/material/Tab';
import Tabs from '@mui/material/Tabs';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { useNavigate, useParams, useSearchParams } from 'react-router';
import {
  useDeleteOfferMutation,
  useOfferActionMutation,
  useOfferApprovalQuery,
  useOfferQuery,
  useUpdateOfferMutation,
} from '../../api/api';
import { errorMessage } from '../../api/errors';
import type { Offer, OfferData } from '../../api/types';
import { useAppSelector } from '../../app/store';
import { formatDate } from '../../i18n/format';
import { ConfirmDialog } from '../../ui/ConfirmDialog';
import { ApplicationsBoard } from '../applications/ApplicationsBoard';
import { ApprovalBanner } from '../approvals/ApprovalBanner';
import { RequestDialog } from '../approvals/RequestDialog';
import { OfferPipeline } from '../pipeline/OfferPipeline';
import { PageHeader } from '../../ui/PageHeader';
import { useToast } from '../../ui/Toast';
import { OfferEditor } from './OfferEditor';
import { toForm } from './offerForm';
import { ShareDialog } from './ShareDialog';
import { StatusLabel } from './StatusLabel';

type TabName = 'candidatures' | 'annonce' | 'etapes';

export function OfferPage() {
  const { id = '' } = useParams();
  const { t } = useTranslation();
  // « currentData » ne montre jamais l'offre précédente pendant qu'une autre se charge.
  const { currentData: offer, error } = useOfferQuery(id);

  if (!offer) {
    if (error) return <Alert severity="error">{errorMessage(error, t)}</Alert>;
    return <LinearProgress aria-label={t('common.loading')} />;
  }
  // La clé repart d'un état propre quand on passe d'une offre à une autre.
  return <OfferDetails key={offer.id} offer={offer} />;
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
  const [sharing, setSharing] = useState(false);
  const [requesting, setRequesting] = useState(false);
  const { data: approval } = useOfferApprovalQuery(offer.id);
  const canWrite = role !== 'HIRING_MANAGER';
  const [params, setParams] = useSearchParams();
  // Un brouillon s'ouvre sur l'annonce ; ensuite, ce sont les candidatures qui comptent.
  const tab: TabName =
    (['candidatures', 'annonce', 'etapes'] as const).find((name) => name === params.get('onglet')) ??
    (offer.status === 'DRAFT' && !params.has('candidature') ? 'annonce' : 'candidatures');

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

  // Publier (ou demander la validation) enregistre d'abord les changements affichés, pour ne pas
  // porter sur une version ancienne.
  const publish = async (data: OfferData, dirty: boolean) => {
    if (dirty && !(await save(data))) return;
    await run('publish');
  };
  const askApproval = async (data: OfferData, dirty: boolean) => {
    if (dirty && !(await save(data))) return;
    setRequesting(true);
  };

  const status = offer.status;
  const notPublished = status === 'DRAFT' || status === 'CLOSED';
  const needsApproval = approval?.required && !approval.publishable;
  return (
    <Box sx={{ maxWidth: tab === 'candidatures' ? 'none' : 760 }}>
      <PageHeader
        title={offer.title}
        actions={
          canWrite && (
            <Box sx={{ display: 'flex', flexWrap: 'wrap', gap: 1 }}>
              <Button startIcon={<ContentCopyRounded />} disabled={acting} onClick={() => void run('duplicate')}>
                {t('offers.duplicate')}
              </Button>
              {status === 'PUBLISHED' && (
                <Button startIcon={<ShareRounded />} onClick={() => setSharing(true)}>
                  {t('offers.share')}
                </Button>
              )}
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

      {notPublished && approval?.required && (
        <ApprovalBanner
          offerId={offer.id}
          state={approval}
          canWrite={canWrite}
          onPrepare={tab === 'annonce' ? undefined : () => setParams({ onglet: 'annonce' }, { replace: true })}
        />
      )}
      <Tabs
        value={tab}
        onChange={(_, value: TabName) => setParams({ onglet: value }, { replace: true })}
        sx={{ borderBottom: 1, borderColor: 'divider', mb: 3 }}
      >
        <Tab value="candidatures" label={t('applications.tabs.applications')} />
        <Tab value="annonce" label={t('applications.tabs.ad')} />
        <Tab value="etapes" label={t('applications.tabs.stages')} />
      </Tabs>

      {tab === 'candidatures' && <ApplicationsBoard offer={offer} canWrite={canWrite} />}
      {tab === 'etapes' && <OfferPipeline offerId={offer.id} readOnly={!canWrite || status === 'ARCHIVED'} />}
      {/* L'éditeur reste monté : changer d'onglet ne doit pas perdre une saisie non enregistrée. */}
      <Box hidden={tab !== 'annonce'}>
        <OfferEditor
          key={offer.version}
          initial={toForm(offer)}
          version={offer.version}
          readOnly={!canWrite || status === 'ARCHIVED'}
          saving={saving}
          error={error}
          onSubmit={(data) => void save(data)}
          actions={(data, dirty) => {
            if (!canWrite || !notPublished) return false;
            if (needsApproval) {
              return (
                approval.approval?.status !== 'PENDING' && (
                  <Button variant="contained" disabled={saving} onClick={() => void askApproval(data(), dirty)}>
                    {t('approvals.request')}
                  </Button>
                )
              );
            }
            return (
              <Button variant="contained" disabled={acting || saving} onClick={() => void publish(data(), dirty)}>
                {t(status === 'DRAFT' ? 'offers.publish' : 'offers.republish')}
              </Button>
            );
          }}
        />
      </Box>

      {requesting && (
        <RequestDialog offerId={offer.id} currency={offer.salaryCurrency} onClose={() => setRequesting(false)} />
      )}
      {sharing && <ShareDialog slug={offer.slug} onClose={() => setSharing(false)} />}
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
