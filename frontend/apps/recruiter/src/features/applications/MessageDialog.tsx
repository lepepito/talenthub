import Alert from '@mui/material/Alert';
import Box from '@mui/material/Box';
import Button from '@mui/material/Button';
import Dialog from '@mui/material/Dialog';
import DialogActions from '@mui/material/DialogActions';
import DialogContent from '@mui/material/DialogContent';
import DialogTitle from '@mui/material/DialogTitle';
import LinearProgress from '@mui/material/LinearProgress';
import MenuItem from '@mui/material/MenuItem';
import TextField from '@mui/material/TextField';
import { useState, type FormEvent } from 'react';
import { useTranslation } from 'react-i18next';
import { useApplicationQuery, useMessageTemplatesQuery, useSendMessageMutation } from '../../api/api';
import { errorMessage } from '../../api/errors';
import type { ApplicationDetail, MessageTemplate } from '../../api/types';
import { useToast } from '../../ui/Toast';

/** Les variables que le serveur sait remplacer (voir TemplateRenderer). */
export const VARIABLES = [
  'candidate.firstName',
  'candidate.lastName',
  'offer.title',
  'company.name',
  'stage.name',
  'trackingUrl',
  'sender.name',
].map((name) => `{{${name}}}`);

/** Variables propres aux messages d'entretien. */
export const INTERVIEW_VARIABLES = [
  'interview.date',
  'interview.duration',
  'interview.mode',
  'interview.place',
  'interview.slots',
  'interview.note',
  'interview.reason',
].map((name) => `{{${name}}}`);

interface DialogProps {
  applicationId: string;
  /** Réponse à un message du candidat : l'objet est proposé, dans sa langue. */
  reply?: boolean;
  onClose: () => void;
}

export function MessageDialog({ applicationId, reply, onClose }: DialogProps) {
  const { t } = useTranslation();
  const { data: application, error } = useApplicationQuery(applicationId);
  const { data: templates } = useMessageTemplatesQuery();

  return (
    <Dialog open onClose={onClose} fullWidth maxWidth="sm" aria-labelledby="message-title">
      {application && templates ? (
        <MessageForm
          application={application}
          reply={reply}
          // Le message part dans la langue dans laquelle la personne a candidaté.
          // Les messages d'entretien partent avec leurs créneaux depuis « Planifier un entretien ».
          templates={templates.filter((template) => template.locale === application.locale && !template.key.startsWith('interview-'))}
          onClose={onClose}
        />
      ) : error ? (
        <Alert severity="error">{errorMessage(error, t)}</Alert>
      ) : (
        <LinearProgress aria-label={t('common.loading')} />
      )}
    </Dialog>
  );
}

interface FormProps {
  application: ApplicationDetail;
  templates: MessageTemplate[];
  reply?: boolean;
  onClose: () => void;
}

function MessageForm({ application, templates, reply, onClose }: FormProps) {
  const { t } = useTranslation();
  const toast = useToast();
  const [send, { isLoading, error }] = useSendMessageMutation();
  const [key, setKey] = useState('');
  const [subject, setSubject] = useState(() =>
    reply ? t('applications.messageDialog.replySubject', { lng: application.locale, offer: application.offerTitle }) : '',
  );
  const [body, setBody] = useState('');
  const template = templates.find((item) => item.key === key);
  const { candidate } = application;
  const written = { dir: application.locale === 'ar' ? 'rtl' : 'ltr', lang: application.locale };

  const choose = (value: string) => {
    const chosen = templates.find((item) => item.key === value);
    setKey(value);
    setSubject(chosen?.subject ?? '');
    setBody(chosen?.body ?? '');
  };

  const submit = async (event: FormEvent) => {
    event.preventDefault();
    // Un modèle envoyé tel quel reste rattaché à son nom dans l'historique.
    const unchanged = template && template.subject === subject && template.body === body;
    const result = await send({ id: application.id, ...(unchanged ? { templateKey: key } : { subject, body }) });
    if (result.error) return;
    toast(t('applications.messageDialog.sent'));
    onClose();
  };

  return (
    <Box component="form" onSubmit={(e: FormEvent) => void submit(e)} noValidate>
      <DialogTitle id="message-title">
        {t('applications.messageDialog.title', { name: `${candidate.firstName} ${candidate.lastName}` })}
      </DialogTitle>
      <DialogContent sx={{ display: 'grid', gap: 2, pt: '8px !important' }}>
        {error && <Alert severity="error">{errorMessage(error, t)}</Alert>}
        {!candidate.email && <Alert severity="warning">{t('applications.messageDialog.noEmail')}</Alert>}
        <TextField
          select
          autoFocus
          label={t('applications.messageDialog.template')}
          value={key}
          onChange={(e) => choose(e.target.value)}
          slotProps={{ select: { displayEmpty: true }, inputLabel: { shrink: true } }}
        >
          <MenuItem value="">{t('applications.messageDialog.free')}</MenuItem>
          {templates.map((item) => (
            <MenuItem key={item.key} value={item.key}>
              {item.name}
            </MenuItem>
          ))}
        </TextField>
        <TextField
          label={t('applications.messageDialog.subject')}
          value={subject}
          onChange={(e) => setSubject(e.target.value)}
          slotProps={{ htmlInput: { maxLength: 200, ...written } }}
        />
        <TextField
          label={t('applications.messageDialog.body')}
          value={body}
          onChange={(e) => setBody(e.target.value)}
          multiline
          minRows={8}
          maxRows={18}
          helperText={t('applications.messageDialog.variables', { list: VARIABLES.join(' ') })}
          slotProps={{ htmlInput: { maxLength: 10000, ...written } }}
        />
      </DialogContent>
      <DialogActions sx={{ px: 3, pb: 2.5 }}>
        <Button color="secondary" onClick={onClose}>
          {t('common.cancel')}
        </Button>
        <Button
          type="submit"
          variant="contained"
          loading={isLoading}
          disabled={!candidate.email || !subject.trim() || !body.trim()}
        >
          {t('applications.messageDialog.send')}
        </Button>
      </DialogActions>
    </Box>
  );
}
