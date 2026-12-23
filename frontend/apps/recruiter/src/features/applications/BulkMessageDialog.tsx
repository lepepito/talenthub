import Alert from '@mui/material/Alert';
import LinearProgress from '@mui/material/LinearProgress';
import MenuItem from '@mui/material/MenuItem';
import TextField from '@mui/material/TextField';
import Typography from '@mui/material/Typography';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { useMessageTemplatesQuery, useSendMessageMutation } from '../../api/api';
import { errorMessage } from '../../api/errors';
import { FormDialog } from '../../ui/FormDialog';
import { useToast } from '../../ui/Toast';
import { VARIABLES } from './MessageDialog';

interface Props {
  /** Candidatures choisies ; celles sans adresse e-mail sont laissées de côté. */
  recipients: { id: string; email: string | null }[];
  onClose: () => void;
  onDone: () => void;
}

/**
 * Le même message à plusieurs candidats, envoyé un par un : avec un modèle, chacun le reçoit dans sa
 * langue ; les variables sont remplacées pour chaque personne.
 */
export function BulkMessageDialog({ recipients, onClose, onDone }: Props) {
  const { t, i18n } = useTranslation();
  const toast = useToast();
  const { data: templates = [] } = useMessageTemplatesQuery();
  const [send] = useSendMessageMutation();
  const [key, setKey] = useState('');
  const [subject, setSubject] = useState('');
  const [body, setBody] = useState('');
  const [sent, setSent] = useState<number | null>(null);
  const [failure, setFailure] = useState<string | null>(null);
  const reachable = recipients.filter((r) => r.email);
  const language = i18n.language.slice(0, 2);
  // Un nom par modèle, dans la langue de l'écran quand elle existe.
  const names = new Map<string, string>();
  for (const template of [...templates].sort((a, b) => Number(b.locale === language) - Number(a.locale === language))) {
    if (!template.key.startsWith('interview-') && !names.has(template.key)) names.set(template.key, template.name);
  }

  const submit = async () => {
    setFailure(null);
    let failed = 0;
    let last: unknown = null;
    for (const [index, recipient] of reachable.entries()) {
      setSent(index);
      const result = await send({ id: recipient.id, ...(key ? { templateKey: key } : { subject, body }) });
      if (result.error) {
        failed += 1;
        last = result.error;
      }
    }
    setSent(null);
    if (failed === reachable.length) {
      setFailure(errorMessage(last, t));
      return;
    }
    toast(
      failed > 0
        ? t('applications.bulk.partlySent', { count: failed })
        : t('applications.bulk.sent', { count: reachable.length }),
    );
    onDone();
  };

  return (
    <FormDialog
      title={t('applications.bulk.title', { count: reachable.length })}
      action={t('applications.messageDialog.send')}
      loading={sent !== null}
      disabled={reachable.length === 0 || (!key && (!subject.trim() || !body.trim()))}
      onSubmit={() => void submit()}
      onClose={onClose}
    >
      {failure && <Alert severity="error">{failure}</Alert>}
      {reachable.length < recipients.length && (
        <Alert severity="warning">{t('applications.bulk.withoutEmail', { count: recipients.length - reachable.length })}</Alert>
      )}
      <TextField
        select
        label={t('applications.messageDialog.template')}
        value={key}
        onChange={(e) => setKey(e.target.value)}
        slotProps={{ select: { displayEmpty: true }, inputLabel: { shrink: true } }}
      >
        <MenuItem value="">{t('applications.messageDialog.free')}</MenuItem>
        {[...names].map(([value, name]) => (
          <MenuItem key={value} value={value}>
            {name}
          </MenuItem>
        ))}
      </TextField>
      {key ? (
        <Typography variant="body2" color="textSecondary">
          {t('applications.bulk.ownLanguage')}
        </Typography>
      ) : (
        <>
          <TextField label={t('applications.messageDialog.subject')} value={subject} onChange={(e) => setSubject(e.target.value)} slotProps={{ htmlInput: { maxLength: 200, dir: 'auto' } }} />
          <TextField
            label={t('applications.messageDialog.body')}
            value={body}
            onChange={(e) => setBody(e.target.value)}
            multiline
            minRows={6}
            maxRows={14}
            helperText={t('applications.messageDialog.variables', { list: VARIABLES.join(' ') })}
            slotProps={{ htmlInput: { maxLength: 10000, dir: 'auto' } }}
          />
        </>
      )}
      {sent !== null && (
        <LinearProgress variant="determinate" value={(sent / reachable.length) * 100} aria-label={t('applications.bulk.sending')} />
      )}
    </FormDialog>
  );
}
