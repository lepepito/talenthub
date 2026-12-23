import DescriptionOutlined from '@mui/icons-material/DescriptionOutlined';
import Alert from '@mui/material/Alert';
import Box from '@mui/material/Box';
import Button from '@mui/material/Button';
import LinearProgress from '@mui/material/LinearProgress';
import MuiLink from '@mui/material/Link';
import MenuItem from '@mui/material/MenuItem';
import Paper from '@mui/material/Paper';
import TextField from '@mui/material/TextField';
import Typography from '@mui/material/Typography';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { Link } from 'react-router';
import {
  useAddReceivedMutation,
  useAnswerPartnershipMutation,
  useDismissReceivedMutation,
  useOffersQuery,
  usePartnershipsQuery,
  useReceivedCvMutation,
  useReceivedProfilesQuery,
} from '../../api/api';
import { errorMessage } from '../../api/errors';
import type { Partnership, ReceivedProfile } from '../../api/types';
import { useAppSelector } from '../../app/store';
import { formatDate } from '../../i18n/format';
import { ConfirmDialog } from '../../ui/ConfirmDialog';
import { FormDialog } from '../../ui/FormDialog';
import { PageHeader } from '../../ui/PageHeader';
import { useToast } from '../../ui/Toast';
import { NotFoundPage } from '../shell/NotFoundPage';

/** Chez un client : les invitations de cabinets et les personnes qu'ils proposent. */
export function ReceivedPage() {
  const { t } = useTranslation();
  const role = useAppSelector((s) => s.auth.user?.role);
  const support = useAppSelector((s) => Boolean(s.auth.support));
  const hidden = role === 'HIRING_MANAGER';
  const { data: profiles, error } = useReceivedProfilesQuery(undefined, { skip: hidden });
  const { data: partnerships = [] } = usePartnershipsQuery(undefined, { skip: hidden });
  if (hidden) return <NotFoundPage />;

  const agencies = partnerships.filter((p) => p.side === 'CLIENT');
  const invitations = agencies.filter((p) => p.status === 'INVITED');
  const linked = agencies.filter((p) => p.status === 'ACTIVE');
  // Les profils à traiter d'abord, puis l'historique.
  const sorted = [...(profiles ?? [])].sort((a, b) => Number(b.status === 'NEW') - Number(a.status === 'NEW'));

  return (
    <Box sx={{ maxWidth: 760 }}>
      <PageHeader title={t('received.title')} description={t('received.intro')} />
      {error && <Alert severity="error">{errorMessage(error, t)}</Alert>}
      {invitations.map((invitation) => (
        <Invitation key={invitation.id} invitation={invitation} />
      ))}
      {!profiles ? (
        !error && <LinearProgress aria-label={t('common.loading')} />
      ) : sorted.length === 0 ? (
        <Paper variant="outlined" sx={{ p: 4, textAlign: 'center' }}>
          <Typography color="textSecondary">{t('received.empty')}</Typography>
        </Paper>
      ) : (
        <Box component="ul" sx={{ listStyle: 'none', m: 0, p: 0, display: 'grid', gap: 1.5 }}>
          {sorted.map((profile) => (
            <li key={profile.id}>
              {profile.status === 'NEW' ? (
                <Waiting profile={profile} readOnly={support} />
              ) : (
                <Handled profile={profile} />
              )}
            </li>
          ))}
        </Box>
      )}
      {linked.length > 0 && <Agencies links={linked} />}
    </Box>
  );
}

function Invitation({ invitation }: { invitation: Partnership }) {
  const { t } = useTranslation();
  const toast = useToast();
  const admin = useAppSelector((s) => s.auth.user?.role === 'COMPANY_ADMIN' && !s.auth.support);
  const [answer, { isLoading }] = useAnswerPartnershipMutation();

  const reply = async (action: 'accept' | 'decline') => {
    const result = await answer({ id: invitation.id, action });
    if (result.error) toast(errorMessage(result.error, t));
  };

  return (
    <Alert severity="info" icon={false} sx={{ mb: 2 }}>
      <Typography variant="subtitle2">{t('received.invitation', { agency: invitation.partnerName })}</Typography>
      <Typography variant="body2">{t(admin ? 'received.invitationHint' : 'received.adminOnly')}</Typography>
      {admin && (
        <Box sx={{ display: 'flex', flexWrap: 'wrap', gap: 1, mt: 1.5 }}>
          <Button size="small" variant="contained" disabled={isLoading} onClick={() => void reply('accept')}>
            {t('received.accept')}
          </Button>
          <Button size="small" color="secondary" disabled={isLoading} onClick={() => void reply('decline')}>
            {t('received.decline')}
          </Button>
        </Box>
      )}
    </Alert>
  );
}

function Waiting({ profile, readOnly }: { profile: ReceivedProfile; readOnly: boolean }) {
  const { t, i18n } = useTranslation();
  const toast = useToast();
  const [dialog, setDialog] = useState<'add' | 'dismiss' | null>(null);
  const [getCv, { isLoading }] = useReceivedCvMutation();
  const [dismiss] = useDismissReceivedMutation();
  const name = `${profile.firstName} ${profile.lastName}`;

  const openCv = async () => {
    const pdf = profile.cvFilename?.toLowerCase().endsWith('.pdf');
    // L'onglet est ouvert pendant le clic, sinon le navigateur le bloque.
    const tab = pdf ? window.open('', '_blank') : null;
    if (tab) tab.opener = null;
    const result = await getCv(profile.id);
    if (result.error) {
      tab?.close();
      toast(errorMessage(result.error, t));
      return;
    }
    if (tab) {
      tab.location.replace(result.data.url);
    } else {
      const link = document.createElement('a');
      link.href = result.data.url;
      link.download = profile.cvFilename ?? 'cv';
      link.click();
    }
    // Le temps que le navigateur lise le fichier.
    setTimeout(() => URL.revokeObjectURL(result.data.url), 60_000);
  };

  const remove = async () => {
    const result = await dismiss(profile.id);
    if (result.error) toast(errorMessage(result.error, t));
  };

  return (
    <Paper variant="outlined" component="article" aria-label={name} sx={{ p: 2.5 }}>
      <Typography variant="h2">
        <bdi>{name}</bdi>
      </Typography>
      <Typography variant="body2" color="textSecondary">
        {t('received.from', { agency: profile.agencyName, date: formatDate(profile.receivedAt, i18n.language) })}
      </Typography>
      <Box sx={{ display: 'flex', flexWrap: 'wrap', columnGap: 3, rowGap: 0.5, mt: 1.5 }}>
        {profile.email && (
          <MuiLink href={`mailto:${profile.email}`}>
            <bdi>{profile.email}</bdi>
          </MuiLink>
        )}
        {profile.phone && (
          <MuiLink href={`tel:${profile.phone}`}>
            <bdi dir="ltr">{profile.phone}</bdi>
          </MuiLink>
        )}
        {profile.city && <Typography>{profile.city}</Typography>}
      </Box>
      {profile.presentation && (
        <Box sx={{ mt: 1.5, pl: 1.5, borderInlineStart: '3px solid', borderColor: 'divider' }}>
          <Typography variant="body2" color="textSecondary">
            {t('received.note')}
          </Typography>
          <Typography dir="auto" sx={{ whiteSpace: 'pre-wrap', overflowWrap: 'anywhere' }}>
            {profile.presentation}
          </Typography>
        </Box>
      )}
      <Box sx={{ display: 'flex', flexWrap: 'wrap', gap: 1, mt: 2, alignItems: 'center' }}>
        {!readOnly && (
          <Button variant="contained" onClick={() => setDialog('add')}>
            {t('received.addToOffer')}
          </Button>
        )}
        {profile.cvFilename ? (
          <Button variant="outlined" startIcon={<DescriptionOutlined />} loading={isLoading} onClick={() => void openCv()}>
            {t('received.cv')}
          </Button>
        ) : (
          <Typography variant="body2" color="textSecondary">
            {t('received.noCv')}
          </Typography>
        )}
        {!readOnly && (
          <Button color="secondary" onClick={() => setDialog('dismiss')} sx={{ marginInlineStart: 'auto' }}>
            {t('received.dismiss')}
          </Button>
        )}
      </Box>
      {dialog === 'add' && <AddDialog profile={profile} name={name} onClose={() => setDialog(null)} />}
      {dialog === 'dismiss' && (
        <ConfirmDialog
          title={t('received.dismissTitle', { name })}
          text={t('received.dismissText')}
          action={t('received.dismiss')}
          destructive
          onConfirm={() => void remove()}
          onClose={() => setDialog(null)}
        />
      )}
    </Paper>
  );
}

function AddDialog({ profile, name, onClose }: { profile: ReceivedProfile; name: string; onClose: () => void }) {
  const { t } = useTranslation();
  const toast = useToast();
  const { data } = useOffersQuery({ page: 0, size: 100 });
  const offers = (data?.items ?? []).filter((offer) => offer.status !== 'ARCHIVED');
  const [offerId, setOfferId] = useState('');
  const [add, { isLoading, error }] = useAddReceivedMutation();

  const submit = async () => {
    const result = await add({ id: profile.id, offerId });
    if (result.error) return;
    toast(t('received.addedToast'));
    onClose();
  };

  return (
    <FormDialog
      title={t('received.addTitle', { name })}
      action={t('received.add')}
      loading={isLoading}
      error={error}
      disabled={!offerId}
      onSubmit={() => void submit()}
      onClose={onClose}
    >
      <TextField
        select
        label={t('received.offer')}
        value={offerId}
        onChange={(e) => setOfferId(e.target.value)}
        helperText={data && offers.length === 0 ? t('received.noOffer') : undefined}
      >
        {offers.map((offer) => (
          <MenuItem key={offer.id} value={offer.id}>
            <bdi>{offer.title}</bdi>
          </MenuItem>
        ))}
      </TextField>
    </FormDialog>
  );
}

/** Ajouté à une offre, ou accord retiré : une ligne suffit. */
function Handled({ profile }: { profile: ReceivedProfile }) {
  const { t, i18n } = useTranslation();
  const date = formatDate(profile.receivedAt, i18n.language);
  if (profile.status === 'WITHDRAWN') {
    return (
      <Typography variant="body2" color="textSecondary" sx={{ px: 0.5 }}>
        {t('received.withdrawn', { agency: profile.agencyName, date })}
      </Typography>
    );
  }
  return (
    <Paper variant="outlined" sx={{ px: 2.5, py: 1.5, display: 'flex', flexWrap: 'wrap', gap: 1.5, alignItems: 'center' }}>
      <Box sx={{ flex: '1 1 240px' }}>
        <Typography sx={{ fontWeight: 650 }}>
          <bdi>{`${profile.firstName} ${profile.lastName}`}</bdi>
        </Typography>
        <Typography variant="body2" color="textSecondary">
          {t('received.from', { agency: profile.agencyName, date })}
        </Typography>
      </Box>
      <Typography variant="body2" sx={{ color: 'success.main', fontWeight: 650 }}>
        {t('received.added')}
      </Typography>
      {profile.applicationId && profile.offerId && (
        <Button size="small" component={Link} to={`/offres/${profile.offerId}?candidature=${profile.applicationId}`}>
          {t('received.openFile')}
        </Button>
      )}
    </Paper>
  );
}

function Agencies({ links }: { links: Partnership[] }) {
  const { t, i18n } = useTranslation();
  const toast = useToast();
  const admin = useAppSelector((s) => s.auth.user?.role === 'COMPANY_ADMIN' && !s.auth.support);
  const [ending, setEnding] = useState<Partnership | null>(null);
  const [answer] = useAnswerPartnershipMutation();

  const end = async (id: string) => {
    const result = await answer({ id, action: 'end' });
    if (result.error) toast(errorMessage(result.error, t));
  };

  return (
    <Box component="section" sx={{ mt: 4, borderTop: 1, borderColor: 'divider', pt: 2.5 }}>
      <Typography variant="h2" sx={{ mb: 1.5 }}>
        {t('received.agencies')}
      </Typography>
      {links.map((link) => (
        <Box key={link.id} sx={{ display: 'flex', flexWrap: 'wrap', gap: 1.5, alignItems: 'center', py: 0.75 }}>
          <Box sx={{ flex: '1 1 240px' }}>
            <Typography>
              <bdi>{link.partnerName}</bdi>
            </Typography>
            <Typography variant="body2" color="textSecondary">
              {t('received.since', { date: formatDate(link.updatedAt, i18n.language) })}
            </Typography>
          </Box>
          {admin && (
            <Button size="small" color="error" onClick={() => setEnding(link)}>
              {t('received.end')}
            </Button>
          )}
        </Box>
      ))}
      {ending && (
        <ConfirmDialog
          title={t('received.endTitle', { agency: ending.partnerName })}
          text={t('received.endText')}
          action={t('received.end')}
          destructive
          onConfirm={() => void end(ending.id)}
          onClose={() => setEnding(null)}
        />
      )}
    </Box>
  );
}
