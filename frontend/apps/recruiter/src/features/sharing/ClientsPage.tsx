import AddRounded from '@mui/icons-material/AddRounded';
import DeleteOutlineRounded from '@mui/icons-material/DeleteOutlineRounded';
import EditOutlined from '@mui/icons-material/EditOutlined';
import Alert from '@mui/material/Alert';
import Box from '@mui/material/Box';
import Button from '@mui/material/Button';
import IconButton from '@mui/material/IconButton';
import LinearProgress from '@mui/material/LinearProgress';
import Paper from '@mui/material/Paper';
import TextField from '@mui/material/TextField';
import Typography from '@mui/material/Typography';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { Link } from 'react-router';
import {
  useAnswerPartnershipMutation,
  useClientsQuery,
  useCreateClientMutation,
  useDeleteClientMutation,
  useInvitePartnerMutation,
  usePartnershipsQuery,
  useRenameClientMutation,
} from '../../api/api';
import { errorMessage } from '../../api/errors';
import type { AgencyClient, Partnership } from '../../api/types';
import { useAppSelector } from '../../app/store';
import { ConfirmDialog } from '../../ui/ConfirmDialog';
import { FormDialog } from '../../ui/FormDialog';
import { PageHeader } from '../../ui/PageHeader';
import { useToast } from '../../ui/Toast';
import { NotFoundPage } from '../shell/NotFoundPage';

/** Le carnet du cabinet : ses clients, et le lien avec leur espace pour leur proposer des profils. */
export function ClientsPage() {
  const { t } = useTranslation();
  const agency = useAppSelector((s) => s.auth.company?.type === 'AGENCY');
  const role = useAppSelector((s) => s.auth.user?.role);
  const support = useAppSelector((s) => Boolean(s.auth.support));
  const canWrite = !support && role !== 'HIRING_MANAGER';
  const [creating, setCreating] = useState(false);
  const { data: clients, error } = useClientsQuery(undefined, { skip: !agency });
  const { data: partnerships = [] } = usePartnershipsQuery(undefined, { skip: !agency || role === 'HIRING_MANAGER' });
  if (!agency) return <NotFoundPage />;

  // La liste arrive de la plus récente à la plus ancienne : le premier lien trouvé est l'actuel.
  const link = (client: AgencyClient) => partnerships.find((p) => p.side === 'AGENCY' && p.contactId === client.id);

  return (
    <>
      <PageHeader
        title={t('clients.title')}
        description={t('clients.intro')}
        actions={
          canWrite && (
            <Button variant="contained" startIcon={<AddRounded />} onClick={() => setCreating(true)}>
              {t('clients.new')}
            </Button>
          )
        }
      />
      {error && <Alert severity="error">{errorMessage(error, t)}</Alert>}
      {!clients ? (
        !error && <LinearProgress aria-label={t('common.loading')} />
      ) : clients.length === 0 ? (
        <Paper variant="outlined" sx={{ p: 4, textAlign: 'center', maxWidth: 760 }}>
          <Typography color="textSecondary">{t('clients.empty')}</Typography>
        </Paper>
      ) : (
        <Paper component="ul" variant="outlined" sx={{ listStyle: 'none', m: 0, p: 0, maxWidth: 760 }}>
          {clients.map((client) => (
            <ClientRow key={client.id} client={client} link={link(client)} canWrite={canWrite} />
          ))}
        </Paper>
      )}
      {creating && <ClientDialog onClose={() => setCreating(false)} />}
    </>
  );
}

type Dialog = 'rename' | 'delete' | 'invite' | 'end' | null;

function ClientRow({ client, link, canWrite }: { client: AgencyClient; link?: Partnership; canWrite: boolean }) {
  const { t } = useTranslation();
  const toast = useToast();
  const admin = useAppSelector((s) => s.auth.user?.role === 'COMPANY_ADMIN');
  const [dialog, setDialog] = useState<Dialog>(null);
  const [remove] = useDeleteClientMutation();
  const [answer] = useAnswerPartnershipMutation();
  const open = link?.status === 'INVITED' || link?.status === 'ACTIVE';

  const run = async (action: Promise<{ error?: unknown }>) => {
    const result = await action;
    if (result.error) toast(errorMessage(result.error, t));
  };

  return (
    <Box
      component="li"
      sx={{ display: 'flex', flexWrap: 'wrap', gap: 1.5, alignItems: 'center', px: 2.5, py: 2, borderTop: 1, borderColor: 'divider', '&:first-of-type': { borderTop: 0 } }}
    >
      <Box sx={{ flex: '1 1 240px', minWidth: 0 }}>
        <Typography variant="h3" component="h2">
          <bdi>{client.name}</bdi>
        </Typography>
        <Typography variant="body2" sx={{ color: link?.status === 'ACTIVE' ? 'success.main' : 'text.secondary', fontWeight: link?.status === 'ACTIVE' ? 650 : 400 }}>
          {link ? t(`clients.${statusKey(link)}`, { partner: link.partnerName }) : t('clients.notLinked')}
        </Typography>
      </Box>
      <Box sx={{ display: 'flex', flexWrap: 'wrap', gap: 0.5, alignItems: 'center' }}>
        <Button size="small" component={Link} to={`/offres?client=${client.id}`}>
          {t('clients.offers')}
        </Button>
        {canWrite && !open && (
          <Button size="small" variant="outlined" onClick={() => setDialog('invite')}>
            {t('clients.link')}
          </Button>
        )}
        {canWrite && admin && open && (
          <Button size="small" color="error" onClick={() => setDialog('end')}>
            {t(link.status === 'INVITED' ? 'clients.cancelInvite' : 'clients.end')}
          </Button>
        )}
        {canWrite && (
          <>
            <IconButton size="small" aria-label={t('clients.renameLabel', { name: client.name })} onClick={() => setDialog('rename')}>
              <EditOutlined fontSize="small" />
            </IconButton>
            <IconButton size="small" aria-label={t('clients.deleteLabel', { name: client.name })} onClick={() => setDialog('delete')}>
              <DeleteOutlineRounded fontSize="small" />
            </IconButton>
          </>
        )}
      </Box>
      {dialog === 'rename' && <ClientDialog client={client} onClose={() => setDialog(null)} />}
      {dialog === 'invite' && <InviteDialog client={client} onClose={() => setDialog(null)} />}
      {dialog === 'delete' && (
        <ConfirmDialog
          title={t('clients.deleteTitle', { name: client.name })}
          text={t('clients.deleteText')}
          action={t('clients.delete')}
          destructive
          onConfirm={() => void run(remove(client.id))}
          onClose={() => setDialog(null)}
        />
      )}
      {dialog === 'end' && link && (
        <ConfirmDialog
          title={t('clients.endTitle', { partner: link.partnerName })}
          text={t('clients.endText')}
          action={t(link.status === 'INVITED' ? 'clients.cancelInvite' : 'clients.end')}
          destructive
          onConfirm={() => void run(answer({ id: link.id, action: 'end' }))}
          onClose={() => setDialog(null)}
        />
      )}
    </Box>
  );
}

function statusKey(link: Partnership) {
  return { INVITED: 'invited', ACTIVE: 'active', DECLINED: 'declined', ENDED: 'ended' }[link.status];
}

function ClientDialog({ client, onClose }: { client?: AgencyClient; onClose: () => void }) {
  const { t } = useTranslation();
  const [create, creation] = useCreateClientMutation();
  const [rename, renaming] = useRenameClientMutation();
  const [name, setName] = useState(client?.name ?? '');

  const submit = async () => {
    const result = client ? await rename({ id: client.id, name }) : await create(name);
    if (!result.error) onClose();
  };

  return (
    <FormDialog
      title={t(client ? 'clients.rename' : 'clients.new')}
      action={t(client ? 'common.save' : 'clients.create')}
      loading={creation.isLoading || renaming.isLoading}
      error={creation.error ?? renaming.error}
      disabled={!name.trim()}
      onSubmit={() => void submit()}
      onClose={onClose}
    >
      <TextField
        label={t('clients.name')}
        value={name}
        onChange={(e) => setName(e.target.value)}
        autoFocus
        slotProps={{ htmlInput: { maxLength: 120 } }}
      />
    </FormDialog>
  );
}

function InviteDialog({ client, onClose }: { client: AgencyClient; onClose: () => void }) {
  const { t } = useTranslation();
  const toast = useToast();
  const [invite, { isLoading, error }] = useInvitePartnerMutation();
  const [address, setAddress] = useState('');

  const submit = async () => {
    const result = await invite({ clientId: client.id, address });
    if (result.error) return;
    toast(t('clients.invitedToast'));
    onClose();
  };

  return (
    <FormDialog
      title={t('clients.linkTitle', { name: client.name })}
      action={t('clients.sendInvite')}
      loading={isLoading}
      error={error}
      disabled={!address.trim()}
      onSubmit={() => void submit()}
      onClose={onClose}
    >
      <TextField
        label={t('clients.address')}
        helperText={t('clients.addressHint')}
        value={address}
        onChange={(e) => setAddress(e.target.value)}
        autoFocus
        slotProps={{ htmlInput: { maxLength: 300, dir: 'ltr' } }}
      />
    </FormDialog>
  );
}
