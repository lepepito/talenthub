import Box from '@mui/material/Box';
import Button from '@mui/material/Button';
import MuiLink from '@mui/material/Link';
import Typography from '@mui/material/Typography';
import type { ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import { Link } from 'react-router';
import { useCopiesToGradeQuery, useMentionsQuery, usePendingApprovalsQuery, usePendingVotesQuery } from '../../api/api';
import type { MentionItem } from '../../api/types';
import { useAppSelector } from '../../app/store';
import { comma, formatDate, formatDateTime } from '../../i18n/format';
import { ReminderList } from '../talent/ReminderList';
import { useDueReminders } from '../talent/useDueReminders';

const SHOWN = 5;

/** Les offres qui attendent ma validation. */
export function ApprovalsBlock() {
  const { t, i18n } = useTranslation();
  const support = useAppSelector((s) => Boolean(s.auth.support));
  const { data: waiting = [] } = usePendingApprovalsQuery(undefined, { skip: support });
  if (waiting.length === 0) return null;

  return (
    <Block title={t('home.approvals')}>
      <Box component="ul" sx={{ listStyle: 'none', m: 0, p: 0 }}>
        {waiting.map((item) => (
          <Box
            component="li"
            key={item.id}
            sx={{ position: 'relative', py: 1.25, borderTop: 1, borderColor: 'divider' }}
          >
            <Typography variant="body2" sx={{ fontWeight: 700 }}>
              <MuiLink
                component={Link}
                to={`/validations/${item.id}`}
                color="inherit"
                underline="hover"
                sx={{ '&::after': { content: '""', position: 'absolute', inset: 0 } }}
              >
                <bdi>{item.offerTitle}</bdi>
              </MuiLink>
            </Typography>
            <Typography variant="body2" color="textSecondary">
              {t('home.approvalLine', {
                label: item.stepName,
                name: item.requestedByName,
                date: formatDate(item.requestedAt, i18n.language),
              })}
            </Typography>
          </Box>
        ))}
      </Box>
    </Block>
  );
}

/** Les décisions d'embauche qui attendent mon avis. */
export function VotesBlock() {
  const { t, i18n } = useTranslation();
  const support = useAppSelector((s) => Boolean(s.auth.support));
  const { data: waiting = [] } = usePendingVotesQuery(undefined, { skip: support });
  if (waiting.length === 0) return null;

  return (
    <Block title={t('home.votes')}>
      <Box component="ul" sx={{ listStyle: 'none', m: 0, p: 0 }}>
        {waiting.map((item) => (
          <Box
            component="li"
            key={item.decisionId}
            sx={{ position: 'relative', py: 1.25, borderTop: 1, borderColor: 'divider' }}
          >
            <Typography variant="body2" sx={{ fontWeight: 700 }}>
              <MuiLink
                component={Link}
                to={`/offres/${item.offerId}?candidature=${item.applicationId}&onglet=decision`}
                color="inherit"
                underline="hover"
                sx={{ '&::after': { content: '""', position: 'absolute', inset: 0 } }}
              >
                <bdi>{item.candidateName}</bdi>
              </MuiLink>
            </Typography>
            <Typography variant="body2" color="textSecondary">
              <bdi>{item.offerTitle}</bdi>
            </Typography>
            <Typography variant="body2" color="textSecondary">
              {t('home.voteLine', { name: item.openedByName, date: formatDate(item.openedAt, i18n.language) })}
            </Typography>
          </Box>
        ))}
      </Box>
    </Block>
  );
}

/** Les tests remis qui attendent une note. */
export function GradingBlock() {
  const { t, i18n } = useTranslation();
  const support = useAppSelector((s) => Boolean(s.auth.support));
  const { data: copies = [] } = useCopiesToGradeQuery(undefined, { skip: support });
  if (copies.length === 0) return null;

  return (
    <Block title={t('home.toGrade')}>
      <Box component="ul" sx={{ listStyle: 'none', m: 0, p: 0 }}>
        {copies.slice(0, SHOWN).map((copy) => (
          <Box
            component="li"
            key={copy.sessionId}
            sx={{ position: 'relative', py: 1.25, borderTop: 1, borderColor: 'divider' }}
          >
            <Typography variant="body2" sx={{ fontWeight: 700 }}>
              <MuiLink
                component={Link}
                to={`/offres/${copy.offerId}?candidature=${copy.applicationId}&onglet=evaluations`}
                color="inherit"
                underline="hover"
                sx={{ '&::after': { content: '""', position: 'absolute', inset: 0 } }}
              >
                <bdi>{copy.candidateName}</bdi>
              </MuiLink>
            </Typography>
            <Typography variant="body2" color="textSecondary">
              <bdi>{copy.title}</bdi>
              {comma(i18n.language)}
              <bdi>{copy.offerTitle}</bdi>
            </Typography>
            <Typography variant="body2" color="textSecondary">
              {t('home.submittedOn', { date: formatDate(copy.submittedAt, i18n.language) })}
            </Typography>
          </Box>
        ))}
      </Box>
    </Block>
  );
}

/** Les notes où l'on est mentionné, les nouvelles d'abord. */
export function MentionsBlock() {
  const { t } = useTranslation();
  const support = useAppSelector((s) => Boolean(s.auth.support));
  const { data: mentions = [] } = useMentionsQuery(undefined, { skip: support });
  if (mentions.length === 0) return null;
  const sorted = [...mentions].sort((a, b) => Number(b.unread) - Number(a.unread));

  return (
    <Block title={t('home.mentions')}>
      <Box component="ul" sx={{ listStyle: 'none', m: 0, p: 0 }}>
        {sorted.slice(0, SHOWN).map((mention) => (
          <Mention key={mention.noteId} mention={mention} />
        ))}
      </Box>
    </Block>
  );
}

function Mention({ mention }: { mention: MentionItem }) {
  const { t, i18n } = useTranslation();
  const timeZone = useAppSelector((s) => s.auth.company?.timezone);
  return (
    <Box component="li" sx={{ position: 'relative', display: 'flex', gap: 1.5, py: 1.25, borderTop: 1, borderColor: 'divider' }}>
      <Box
        aria-hidden
        sx={{ width: 8, height: 8, borderRadius: '50%', mt: 0.75, flexShrink: 0, bgcolor: mention.unread ? 'primary.main' : 'transparent' }}
      />
      <Box sx={{ minWidth: 0 }}>
        <Typography variant="body2" sx={{ fontWeight: mention.unread ? 700 : 500 }}>
          <MuiLink
            component={Link}
            to={`/offres/${mention.offerId}?candidature=${mention.applicationId}&onglet=notes`}
            color="inherit"
            underline="hover"
            sx={{ '&::after': { content: '""', position: 'absolute', inset: 0 } }}
          >
            {t('home.mentionedBy', { author: mention.authorName, candidate: mention.candidateName })}
          </MuiLink>
        </Typography>
        <Typography variant="body2" dir="auto" noWrap>
          {mention.excerpt}
        </Typography>
        <Typography variant="body2" color="textSecondary">
          {mention.offerTitle}, {formatDateTime(mention.createdAt, i18n.language, timeZone)}
        </Typography>
      </Box>
    </Box>
  );
}

/** Mes relances du jour ou en retard. */
export function RemindersBlock() {
  const { t } = useTranslation();
  const due = useDueReminders();
  if (due.length === 0) return null;

  return (
    <Block
      title={t('home.reminders')}
      action={
        <Button component={Link} to="/viviers/relances" size="small">
          {t('home.allReminders')}
        </Button>
      }
    >
      <ReminderList reminders={due.slice(0, SHOWN)} showCandidate />
    </Block>
  );
}

function Block({ title, action, children }: { title: string; action?: ReactNode; children: ReactNode }) {
  return (
    <Box component="section" sx={{ maxWidth: 760, mb: 4 }}>
      <Box sx={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', gap: 2, mb: 0.5 }}>
        <Typography variant="h2" sx={{ fontSize: '1.125rem' }}>
          {title}
        </Typography>
        {action}
      </Box>
      {children}
    </Box>
  );
}
