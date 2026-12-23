import ReplyRounded from '@mui/icons-material/ReplyRounded';
import Box from '@mui/material/Box';
import Button from '@mui/material/Button';
import Chip from '@mui/material/Chip';
import Typography from '@mui/material/Typography';
import { useCallback, useEffect, useState } from 'react';
import { useTranslation } from 'react-i18next';
import { useMarkMessagesReadMutation } from '../../api/api';
import type { ApplicationDetail, Message } from '../../api/types';

export const unread = (message: Message) => message.direction === 'INBOUND' && !message.readAt;

interface Props {
  application: ApplicationDetail;
  canWrite: boolean;
  onReply: () => void;
  dateTime: (value: string) => string;
}

/** Les e-mails envoyés au candidat et ses réponses, du plus ancien au plus récent. */
export function Conversation({ application, canWrite, onReply, dateTime }: Props) {
  const { t } = useTranslation();
  const { candidate } = application;
  const [markRead] = useMarkMessagesReadMutation();
  // Signalés « nouveau » tant que l'onglet reste ouvert, même une fois marqués comme lus.
  const [fresh] = useState(() => new Set(application.messages.filter(unread).map((message) => message.id)));
  const waiting = application.messages.some(unread);
  const thread = [...application.messages].reverse();
  const replied = thread.some((message) => message.direction === 'INBOUND');
  const firstNew = thread.find((message) => fresh.has(message.id))?.id;
  // L'historique se lit du plus ancien au plus récent : le premier message non lu est amené à l'écran.
  const reveal = useCallback((node: HTMLElement | null) => node?.scrollIntoView?.({ block: 'center' }), []);

  useEffect(() => {
    if (canWrite && waiting) {
      void markRead({ id: application.id, offerId: application.offerId });
    }
  }, [canWrite, waiting, application.id, application.offerId, markRead]);

  if (thread.length === 0) {
    return (
      <Typography variant="body2" color="textSecondary">
        {t('applications.panel.noMessages')}
      </Typography>
    );
  }

  return (
    <>
      {thread.map((message) =>
        message.direction === 'INBOUND' ? (
          <Box
            key={message.id}
            ref={message.id === firstNew ? reveal : undefined}
            sx={{ borderInlineStart: '3px solid', borderColor: 'primary.main', paddingInlineStart: '12px' }}
          >
            <Box sx={{ display: 'flex', flexWrap: 'wrap', alignItems: 'center', gap: 1 }}>
              <Typography variant="subtitle2">{t('applications.panel.replyFrom', { name: candidate.firstName })}</Typography>
              {fresh.has(message.id) && <Chip size="small" color="primary" label={t('applications.panel.unread')} />}
            </Box>
            <Typography variant="body2" color="textSecondary">
              {dateTime(message.queuedAt)}
            </Typography>
            <Typography variant="body2" dir="auto" sx={{ whiteSpace: 'pre-wrap', overflowWrap: 'anywhere', mt: 0.5 }}>
              {message.body}
            </Typography>
          </Box>
        ) : (
          <Box
            component="details"
            key={message.id}
            sx={{ borderInlineStart: '3px solid', borderColor: 'divider', paddingInlineStart: '12px', '& summary': { cursor: 'pointer' } }}
          >
            <summary>
              <Typography component="span" variant="subtitle2" dir="auto">
                {message.subject}
              </Typography>
              <Typography variant="body2" color={message.status === 'FAILED' ? 'error' : 'textSecondary'}>
                {message.status && `${t(`applications.panel.messageStatus.${message.status}`)}, `}
                {dateTime(message.sentAt ?? message.queuedAt)}
              </Typography>
            </summary>
            <Typography variant="body2" dir="auto" sx={{ whiteSpace: 'pre-wrap', overflowWrap: 'anywhere', mt: 1 }}>
              {message.body}
            </Typography>
          </Box>
        ),
      )}
      {replied && canWrite && candidate.email && application.status !== 'MERGED' && (
        <Button variant="outlined" startIcon={<ReplyRounded />} onClick={onReply} sx={{ justifySelf: 'start' }}>
          {t('applications.panel.reply')}
        </Button>
      )}
    </>
  );
}
