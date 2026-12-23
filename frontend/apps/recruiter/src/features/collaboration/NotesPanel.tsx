import AttachFileRounded from '@mui/icons-material/AttachFileRounded';
import DeleteOutlineRounded from '@mui/icons-material/DeleteOutlineRounded';
import Alert from '@mui/material/Alert';
import Box from '@mui/material/Box';
import Button from '@mui/material/Button';
import Chip from '@mui/material/Chip';
import IconButton from '@mui/material/IconButton';
import LinearProgress from '@mui/material/LinearProgress';
import Typography from '@mui/material/Typography';
import { useEffect, useRef, useState, type FormEvent } from 'react';
import { useTranslation } from 'react-i18next';
import {
  useAddNoteMutation,
  useDeleteNoteMutation,
  useMarkNotesReadMutation,
  useMentionsQuery,
  useNoteAttachmentLinkMutation,
  useNotesQuery,
} from '../../api/api';
import { errorMessage } from '../../api/errors';
import type { Note, NoteAttachment } from '../../api/types';
import { useAppSelector } from '../../app/store';
import { formatDateTime } from '../../i18n/format';
import { ConfirmDialog } from '../../ui/ConfirmDialog';
import { useToast } from '../../ui/Toast';
import { MentionField } from './MentionField';
import { parts, toBody, type Picked } from './mentionText';

const MAX_FILES = 3;
/** Le serveur refuse un envoi de plus de 12 Mo en tout. */
const MAX_TOTAL = 11 * 1024 * 1024;
const ACCEPT = '.pdf,.docx,.png,.jpg,.jpeg';

/** Annotations d'équipe sur une candidature : mentions de collègues et pièces jointes. */
export function NotesPanel({ applicationId }: { applicationId: string }) {
  const { t } = useTranslation();
  const { currentData: data, error } = useNotesQuery(applicationId);
  const support = useAppSelector((s) => Boolean(s.auth.support));
  const { data: mentions = [] } = useMentionsQuery(undefined, { skip: support });
  const unread = mentions.some((m) => m.applicationId === applicationId && m.unread);
  const [markRead] = useMarkNotesReadMutation();
  useEffect(() => {
    if (unread) void markRead(applicationId);
  }, [unread, applicationId, markRead]);

  if (error) return <Alert severity="error" sx={{ mt: 2 }}>{errorMessage(error, t)}</Alert>;
  if (!data) return <LinearProgress aria-label={t('common.loading')} sx={{ mt: 2 }} />;

  return (
    <Box sx={{ mt: 2, display: 'grid', gap: 2.5 }}>
      {!support && <Composer applicationId={applicationId} colleagues={data.mentionable} />}
      {data.notes.length === 0 ? (
        <Typography color="textSecondary">{t('notes.empty')}</Typography>
      ) : (
        <Box component="ul" sx={{ listStyle: 'none', m: 0, p: 0 }}>
          {data.notes.map((note) => (
            <NoteItem key={note.id} note={note} applicationId={applicationId} canDelete={note.canDelete && !support} />
          ))}
        </Box>
      )}
    </Box>
  );
}

function Composer({ applicationId, colleagues }: { applicationId: string; colleagues: Parameters<typeof MentionField>[0]['colleagues'] }) {
  const { t, i18n } = useTranslation();
  const [add, { isLoading, error, reset }] = useAddNoteMutation();
  const [text, setText] = useState('');
  const [picked, setPicked] = useState<Picked[]>([]);
  const [files, setFiles] = useState<File[]>([]);
  const [fileError, setFileError] = useState<string | null>(null);
  const chooser = useRef<HTMLInputElement>(null);
  const size = fileSize(i18n.language);

  const choose = (chosen: FileList | null) => {
    const next = [...files, ...Array.from(chosen ?? [])];
    if (next.length > MAX_FILES) setFileError(t('notes.tooMany', { max: MAX_FILES }));
    else if (next.reduce((sum, f) => sum + f.size, 0) > MAX_TOTAL) setFileError(t('notes.tooBig'));
    else {
      setFiles(next);
      setFileError(null);
    }
    if (chooser.current) chooser.current.value = '';
  };

  const submit = async (event: FormEvent) => {
    event.preventDefault();
    const result = await add({ applicationId, body: toBody(text.trim(), picked), files });
    if (result.error) return;
    setText('');
    setPicked([]);
    setFiles([]);
  };

  return (
    <Box component="form" noValidate onSubmit={(e: FormEvent) => void submit(e)} sx={{ display: 'grid', gap: 1 }}>
      {error && <Alert severity="error" onClose={reset}>{errorMessage(error, t)}</Alert>}
      <MentionField
        label={t('notes.label')}
        value={text}
        onChange={setText}
        colleagues={colleagues}
        onPick={(colleague) => setPicked((all) => [...all.filter((p) => p.id !== colleague.id), colleague])}
      />
      {fileError && <Alert severity="warning">{fileError}</Alert>}
      {files.length > 0 && (
        <Box sx={{ display: 'flex', flexWrap: 'wrap', gap: 1 }}>
          {files.map((file, index) => (
            <Chip
              key={`${file.name}-${index}`}
              label={
                <>
                  <bdi>{file.name}</bdi> <span>{size(file.size)}</span>
                </>
              }
              onDelete={() => setFiles(files.filter((_, i) => i !== index))}
            />
          ))}
        </Box>
      )}
      <Box sx={{ display: 'flex', flexWrap: 'wrap', gap: 1, justifyContent: 'space-between' }}>
        <Button startIcon={<AttachFileRounded />} color="secondary" onClick={() => chooser.current?.click()}>
          {t('notes.attach')}
        </Button>
        <input ref={chooser} type="file" hidden multiple accept={ACCEPT} onChange={(e) => choose(e.target.files)} data-testid="note-files" />
        <Button type="submit" variant="contained" loading={isLoading} disabled={!text.trim() && files.length === 0}>
          {t('notes.add')}
        </Button>
      </Box>
    </Box>
  );
}

function NoteItem({ note, applicationId, canDelete }: { note: Note; applicationId: string; canDelete: boolean }) {
  const { t, i18n } = useTranslation();
  const toast = useToast();
  const timeZone = useAppSelector((s) => s.auth.company?.timezone);
  const [remove] = useDeleteNoteMutation();
  const [confirming, setConfirming] = useState(false);
  const names = new Map(note.mentions.map((m) => [m.userId, m.name]));

  return (
    <Box component="li" sx={{ borderTop: 1, borderColor: 'divider', py: 1.5, display: 'grid', gap: 0.75 }}>
      <Box sx={{ display: 'flex', alignItems: 'flex-start', gap: 1 }}>
        <Box sx={{ flex: 1, minWidth: 0 }}>
          <Typography variant="subtitle2">
            <bdi>{note.authorName}</bdi>
          </Typography>
          <Typography variant="body2" color="textSecondary">
            {formatDateTime(note.createdAt, i18n.language, timeZone)}
          </Typography>
        </Box>
        {canDelete && (
          <IconButton size="small" aria-label={t('notes.delete')} onClick={() => setConfirming(true)}>
            <DeleteOutlineRounded fontSize="small" />
          </IconButton>
        )}
      </Box>
      {note.body && (
        <Typography dir="auto" sx={{ whiteSpace: 'pre-wrap', overflowWrap: 'anywhere' }}>
          {parts(note.body, names, t('notes.someone')).map((part, i) =>
            part.type === 'text' ? (
              <span key={i}>{part.text}</span>
            ) : (
              <Box component="bdi" key={i} sx={{ fontWeight: 650, color: 'primary.main' }}>
                @{part.name}
              </Box>
            ),
          )}
        </Typography>
      )}
      {note.attachments.map((attachment) => (
        <AttachmentLine key={attachment.id} attachment={attachment} />
      ))}
      {confirming && (
        <ConfirmDialog
          title={t('notes.deleteTitle')}
          text={t('notes.deleteText')}
          action={t('notes.delete')}
          destructive
          onClose={() => setConfirming(false)}
          onConfirm={() =>
            void remove({ noteId: note.id, applicationId }).then((result) => {
              if (result.error) toast(errorMessage(result.error, t));
            })
          }
        />
      )}
    </Box>
  );
}

function AttachmentLine({ attachment }: { attachment: NoteAttachment }) {
  const { t, i18n } = useTranslation();
  const toast = useToast();
  const [getLink, { isLoading }] = useNoteAttachmentLinkMutation();

  const open = async () => {
    // L'onglet est ouvert pendant le clic, sinon le navigateur le bloque.
    const tab = window.open('', '_blank');
    if (tab) tab.opener = null;
    const result = await getLink(attachment.id);
    if (result.error) {
      tab?.close();
      toast(errorMessage(result.error, t));
      return;
    }
    const url = new URL(result.data.url, window.location.origin).href;
    if (tab) tab.location.replace(url);
    else window.location.assign(url);
  };

  return (
    <Box>
      <Button size="small" variant="outlined" color="secondary" startIcon={<AttachFileRounded />} disabled={isLoading} onClick={() => void open()} sx={{ maxWidth: '100%', textAlign: 'start' }}>
        <Box component="bdi" sx={{ overflow: 'hidden', textOverflow: 'ellipsis', whiteSpace: 'nowrap' }}>
          {attachment.filename}
        </Box>
        <Box component="span" sx={{ marginInlineStart: 1, color: 'text.secondary', whiteSpace: 'nowrap' }}>
          {fileSize(i18n.language)(attachment.size)}
        </Box>
      </Button>
    </Box>
  );
}

function fileSize(language: string) {
  const format = new Intl.NumberFormat(language, { style: 'unit', unit: 'kilobyte', maximumFractionDigits: 0 });
  return (bytes: number) => format.format(Math.max(1, bytes / 1024));
}
