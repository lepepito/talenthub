import Box from '@mui/material/Box';
import Button from '@mui/material/Button';
import MuiLink from '@mui/material/Link';
import MenuItem from '@mui/material/MenuItem';
import TextField from '@mui/material/TextField';
import Typography from '@mui/material/Typography';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { Link } from 'react-router';
import { useCancelShareMutation, usePartnershipsQuery, useRequestShareMutation, useSharesQuery } from '../../api/api';
import { errorMessage } from '../../api/errors';
import type { ApplicationDetail, Partnership, ProfileShare } from '../../api/types';
import { comma, formatDate } from '../../i18n/format';
import { ConfirmDialog } from '../../ui/ConfirmDialog';
import { FormDialog } from '../../ui/FormDialog';
import { useToast } from '../../ui/Toast';

/** Chez un cabinet : proposer la personne à un client, et suivre sa réponse. */
export function ShareSection({ application }: { application: ApplicationDetail }) {
  const { t } = useTranslation();
  const { data: shares = [] } = useSharesQuery(application.id);
  const { data: partnerships } = usePartnershipsQuery();
  const [asking, setAsking] = useState(false);
  const linked = (partnerships ?? []).filter((p) => p.side === 'AGENCY' && p.status === 'ACTIVE');
  // Un client qui attend une réponse ou qui a déjà le profil ne peut pas le recevoir une seconde fois.
  const taken = new Set(
    shares
      .filter((s) => s.status === 'ACCEPTED' || (s.status === 'REQUESTED' && !s.unavailable))
      .map((s) => s.clientId),
  );
  const clients = linked.filter((p) => !taken.has(p.partnerId));

  return (
    <Box sx={{ display: 'grid', gap: 1.5 }}>
      {shares.map((share) => (
        <ShareLine key={share.id} share={share} />
      ))}
      {!application.candidate.email ? null : clients.length > 0 ? (
        <Box>
          <Button size="small" variant="outlined" onClick={() => setAsking(true)}>
            {t('share.button')}
          </Button>
        </Box>
      ) : (
        partnerships &&
        linked.length === 0 && (
          <Typography variant="body2" color="textSecondary">
            {t('share.noClient')}{' '}
            <MuiLink component={Link} to="/clients">
              {t('share.goClients')}
            </MuiLink>
          </Typography>
        )
      )}
      {asking && <ShareDialog application={application} clients={clients} onClose={() => setAsking(false)} />}
    </Box>
  );
}

const statusKey = (share: ProfileShare) => {
  if (share.unavailable) return 'UNAVAILABLE';
  if (share.status === 'ACCEPTED' && share.delivered) return 'DELIVERED';
  return share.status;
};

function ShareLine({ share }: { share: ProfileShare }) {
  const { t, i18n } = useTranslation();
  const toast = useToast();
  const [confirming, setConfirming] = useState(false);
  const [cancel, { isLoading }] = useCancelShareMutation();
  const pending = share.status === 'REQUESTED' && !share.unavailable;

  const run = async () => {
    const result = await cancel(share.id);
    if (result.error) toast(errorMessage(result.error, t));
  };

  return (
    <Box sx={{ display: 'flex', flexWrap: 'wrap', gap: 1, alignItems: 'center' }}>
      <Box sx={{ flex: '1 1 220px' }}>
        <Typography variant="body2" sx={{ fontWeight: 650 }}>
          <bdi>{share.clientName}</bdi>
        </Typography>
        <Typography variant="body2" color="textSecondary">
          {t(`share.status.${statusKey(share)}`)}
          {comma(i18n.language)}
          {t('share.requestedOn', { date: formatDate(share.requestedAt, i18n.language) })}
        </Typography>
      </Box>
      {pending && (
        <Button size="small" color="secondary" loading={isLoading} onClick={() => void run()}>
          {t('share.cancel')}
        </Button>
      )}
      {share.status === 'ACCEPTED' && (
        <Button size="small" color="error" loading={isLoading} onClick={() => setConfirming(true)}>
          {t('share.revoke')}
        </Button>
      )}
      {confirming && (
        <ConfirmDialog
          title={t('share.revokeTitle', { client: share.clientName })}
          text={t('share.revokeText')}
          action={t('share.revoke')}
          destructive
          onConfirm={() => void run()}
          onClose={() => setConfirming(false)}
        />
      )}
    </Box>
  );
}

function ShareDialog({ application, clients, onClose }: {
  application: ApplicationDetail;
  clients: Partnership[];
  onClose: () => void;
}) {
  const { t } = useTranslation();
  const toast = useToast();
  const [partnershipId, setPartnershipId] = useState(clients.length === 1 ? (clients[0]?.id ?? '') : '');
  const [documentId, setDocumentId] = useState(application.cvDocumentId ?? '');
  const [presentation, setPresentation] = useState('');
  const [request, { isLoading, error }] = useRequestShareMutation();
  const name = application.candidate.firstName;

  const submit = async () => {
    const result = await request({
      applicationId: application.id,
      partnershipId,
      documentId: documentId || null,
      presentation,
    });
    if (result.error) return;
    toast(t('share.sent'));
    onClose();
  };

  return (
    <FormDialog
      title={t('share.title', { name })}
      action={t('share.send')}
      loading={isLoading}
      error={error}
      disabled={!partnershipId}
      onSubmit={() => void submit()}
      onClose={onClose}
    >
      <Typography variant="body2" color="textSecondary">
        {t('share.intro', { name })}
      </Typography>
      <TextField select label={t('share.client')} value={partnershipId} onChange={(e) => setPartnershipId(e.target.value)}>
        {clients.map((client) => (
          <MenuItem key={client.id} value={client.id}>
            <bdi>{client.partnerName}</bdi>
          </MenuItem>
        ))}
      </TextField>
      <TextField
        select
        label={t('share.cv')}
        value={documentId}
        onChange={(e) => setDocumentId(e.target.value)}
        slotProps={{ select: { displayEmpty: true }, inputLabel: { shrink: true } }}
      >
        {application.documents.map((document) => (
          <MenuItem key={document.id} value={document.id}>
            <bdi>{document.filename}</bdi>
          </MenuItem>
        ))}
        <MenuItem value="">{t('share.noCv')}</MenuItem>
      </TextField>
      <TextField
        label={t('share.presentation')}
        helperText={t('share.presentationHint')}
        value={presentation}
        onChange={(e) => setPresentation(e.target.value)}
        multiline
        minRows={3}
        slotProps={{ htmlInput: { maxLength: 2000 } }}
      />
    </FormDialog>
  );
}
