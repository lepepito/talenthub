import AddRounded from '@mui/icons-material/AddRounded';
import Alert from '@mui/material/Alert';
import Box from '@mui/material/Box';
import Button from '@mui/material/Button';
import Dialog from '@mui/material/Dialog';
import DialogActions from '@mui/material/DialogActions';
import DialogContent from '@mui/material/DialogContent';
import DialogTitle from '@mui/material/DialogTitle';
import MenuItem from '@mui/material/MenuItem';
import TextField from '@mui/material/TextField';
import Typography from '@mui/material/Typography';
import { useId, useState } from 'react';
import { useTranslation } from 'react-i18next';
import { useApiKeysQuery, useCompanySiteQuery, useCreateApiKeyMutation, useRevokeApiKeyMutation } from '../../api/api';
import type { ApiKey, PartnerChannel } from '../../api/types';
import { useAppSelector } from '../../app/store';
import { ConfirmDialog } from '../../ui/ConfirmDialog';
import { CopyField } from '../../ui/CopyField';
import { FormDialog } from '../../ui/FormDialog';
import { Section } from '../../ui/Section';
import { comma, formatDate } from '../../i18n/format';

const CHANNELS: PartnerChannel[] = ['JOB_BOARD', 'AGENCY', 'SOCIAL_NETWORK', 'REFERRAL'];

/** Flux d'offres pour les sites d'emploi, et clés des partenaires qui envoient des candidatures. */
export function Distribution() {
  const { t } = useTranslation();
  const isAdmin = useAppSelector((s) => s.auth.user?.role === 'COMPANY_ADMIN');
  const { data: site } = useCompanySiteQuery();

  return (
    <Section title={t('distribution.title')} hint={t('distribution.hint')}>
      {site && (
        <>
          <CopyField label={t('distribution.feedXml')} value={`${site.url}/flux.xml`} />
          <CopyField label={t('distribution.feedJson')} value={`${site.url}/flux.json`} />
          <Typography variant="body2" color="textSecondary">
            {t('distribution.sourceHint')}
          </Typography>
        </>
      )}
      {isAdmin && <PartnerKeys />}
    </Section>
  );
}

function PartnerKeys() {
  const { t, i18n } = useTranslation();
  const { data: keys } = useApiKeysQuery();
  const [creating, setCreating] = useState(false);
  const [secret, setSecret] = useState<string | null>(null);
  const [revoking, setRevoking] = useState<ApiKey | null>(null);
  const [revoke] = useRevokeApiKeyMutation();
  const date = (value: string) => formatDate(value, i18n.language);

  return (
    <Box sx={{ display: 'grid', gap: 1.5, mt: 1 }}>
      <Typography variant="h3">{t('distribution.keys')}</Typography>
      <Typography variant="body2" color="textSecondary">
        {t('distribution.keysHint')}
      </Typography>
      {keys && keys.length > 0 && (
        <Box component="ul" sx={{ m: 0, p: 0, listStyle: 'none', border: 1, borderColor: 'divider', borderRadius: 1, bgcolor: 'background.paper' }}>
          {keys.map((key) => (
            <Box
              component="li"
              key={key.id}
              sx={{ display: 'flex', flexWrap: 'wrap', alignItems: 'center', gap: 2, px: 2, py: 1.5, '& + &': { borderTop: 1, borderColor: 'divider' } }}
            >
              <Box sx={{ flex: 1, minWidth: 200, color: key.revokedAt ? 'text.secondary' : undefined }}>
                <Typography variant="subtitle2">
                  <bdi>{key.name}</bdi>
                </Typography>
                <Typography variant="body2" color="textSecondary">
                  {t(`applications.sources.${key.channel}`)}
                  {comma(i18n.language)}
                  <bdi dir="ltr">…{key.hint}</bdi>
                </Typography>
                <Typography variant="body2" color="textSecondary">
                  {key.revokedAt
                    ? t('distribution.revokedOn', { date: date(key.revokedAt) })
                    : key.lastUsedAt
                      ? t('distribution.lastUsed', { date: date(key.lastUsedAt) })
                      : t('distribution.neverUsed', { date: date(key.createdAt) })}
                </Typography>
              </Box>
              {!key.revokedAt && (
                <Button color="error" onClick={() => setRevoking(key)}>
                  {t('distribution.revoke')}
                </Button>
              )}
            </Box>
          ))}
        </Box>
      )}
      <Box>
        <Button variant="outlined" startIcon={<AddRounded />} onClick={() => setCreating(true)}>
          {t('distribution.newKey')}
        </Button>
      </Box>
      {creating && <CreateKeyDialog onClose={() => setCreating(false)} onCreated={setSecret} />}
      {secret && <SecretDialog secret={secret} onClose={() => setSecret(null)} />}
      {revoking && (
        <ConfirmDialog
          title={t('distribution.revokeTitle', { name: revoking.name })}
          text={t('distribution.revokeText')}
          action={t('distribution.revoke')}
          destructive
          onConfirm={() => void revoke(revoking.id)}
          onClose={() => setRevoking(null)}
        />
      )}
    </Box>
  );
}

function CreateKeyDialog({ onClose, onCreated }: { onClose: () => void; onCreated: (secret: string) => void }) {
  const { t } = useTranslation();
  const [create, { isLoading, error, reset }] = useCreateApiKeyMutation();
  const [name, setName] = useState('');
  const [channel, setChannel] = useState<PartnerChannel>('JOB_BOARD');

  const submit = async () => {
    const result = await create({ name: name.trim(), channel });
    if (result.data) {
      onCreated(result.data.secret);
      // La clé n'est gardée nulle part une fois la fenêtre fermée.
      reset();
      onClose();
    }
  };

  return (
    <FormDialog
      title={t('distribution.newKey')}
      action={t('distribution.create')}
      disabled={!name.trim()}
      loading={isLoading}
      error={error}
      onSubmit={() => void submit()}
      onClose={onClose}
    >
      <TextField
        label={t('distribution.partnerName')}
        value={name}
        onChange={(e) => setName(e.target.value)}
        helperText={t('distribution.partnerNameHint')}
        autoFocus
        required
        slotProps={{ htmlInput: { maxLength: 60, dir: 'auto' } }}
      />
      <TextField select label={t('distribution.channel')} value={channel} onChange={(e) => setChannel(e.target.value as PartnerChannel)}>
        {CHANNELS.map((value) => (
          <MenuItem key={value} value={value}>
            {t(`applications.sources.${value}`)}
          </MenuItem>
        ))}
      </TextField>
    </FormDialog>
  );
}

function SecretDialog({ secret, onClose }: { secret: string; onClose: () => void }) {
  const { t } = useTranslation();
  const titleId = useId();
  const example = [
    `curl -X POST ${window.location.origin}/api/v1/integrations/offers/<offre>/applications`,
    `  -H "Authorization: Bearer ${secret}"`,
    `  -F 'application={"firstName":"…","lastName":"…","email":"…","consent":true};type=application/json'`,
    `  -F 'cv=@cv.pdf'`,
  ].join(' \\\n');

  return (
    <Dialog open fullWidth maxWidth="sm" aria-labelledby={titleId}>
      <DialogTitle id={titleId}>{t('distribution.secretTitle')}</DialogTitle>
      <DialogContent sx={{ display: 'grid', gap: 2, pt: '8px !important' }}>
        <Alert severity="warning">{t('distribution.secretWarning')}</Alert>
        <CopyField label={t('distribution.secret')} value={secret} />
        <Typography variant="subtitle2">{t('distribution.example')}</Typography>
        <Box
          component="pre"
          dir="ltr"
          tabIndex={0}
          sx={{ m: 0, p: 1.5, overflowX: 'auto', fontSize: 12.5, lineHeight: 1.6, bgcolor: 'background.default', border: 1, borderColor: 'divider', borderRadius: 1 }}
        >
          {example}
        </Box>
        <Typography variant="body2" color="textSecondary">
          {t('distribution.exampleHint')}
        </Typography>
      </DialogContent>
      <DialogActions sx={{ px: 3, pb: 2.5 }}>
        <Button variant="contained" onClick={onClose}>
          {t('distribution.copiedDone')}
        </Button>
      </DialogActions>
    </Dialog>
  );
}
