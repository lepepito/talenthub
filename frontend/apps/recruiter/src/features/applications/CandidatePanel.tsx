import CloseRounded from '@mui/icons-material/CloseRounded';
import DescriptionOutlined from '@mui/icons-material/DescriptionOutlined';
import EventOutlined from '@mui/icons-material/EventOutlined';
import MailOutlineRounded from '@mui/icons-material/MailOutlineRounded';
import Alert from '@mui/material/Alert';
import Badge from '@mui/material/Badge';
import Box from '@mui/material/Box';
import Button from '@mui/material/Button';
import ButtonBase from '@mui/material/ButtonBase';
import IconButton from '@mui/material/IconButton';
import LinearProgress from '@mui/material/LinearProgress';
import MuiLink from '@mui/material/Link';
import MenuItem from '@mui/material/MenuItem';
import Tab from '@mui/material/Tab';
import Tabs from '@mui/material/Tabs';
import TextField from '@mui/material/TextField';
import Typography from '@mui/material/Typography';
import type { TFunction } from 'i18next';
import { useEffect, useRef, useState, type ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import { Link, useSearchParams } from 'react-router';
import {
  useApplicationInterviewsQuery,
  useApplicationQuery,
  useDocumentLinkMutation,
  useDuplicatesQuery,
  useMentionsQuery,
  useMessageTemplatesQuery,
  useOfferQuery,
  useReviewApplicationMutation,
} from '../../api/api';
import { errorMessage } from '../../api/errors';
import type {
  ApplicationDetail,
  ApplicationEvent,
  ApplicationSource,
  KnockoutReason,
  MessageTemplate,
  RejectionReason,
} from '../../api/types';
import { useAppSelector } from '../../app/store';
import { formatDate, formatDateTime } from '../../i18n/format';
import { ApplicationInterviews } from '../interviews/ApplicationInterviews';
import { ScheduleDialog } from '../interviews/ScheduleDialog';
import { useToast } from '../../ui/Toast';
import { visuallyHidden } from '../../ui/visuallyHidden';
import { NotesPanel } from '../collaboration/NotesPanel';
import { EvaluationsPanel } from '../evaluations/EvaluationsPanel';
import { AssessmentSection } from '../assessments/AssessmentSection';
import { DecisionPanel } from '../hiring/DecisionPanel';
import { CvPanel } from '../matching/CvPanel';
import { formatPay, levelName } from '../matching/format';
import { ScoreMark } from '../matching/ScoreMark';
import { ScorePanel } from '../matching/ScorePanel';
import { languageName } from '../offers/labels';
import { CandidateData } from '../privacy/CandidateData';
import { TalentSection } from '../talent/TalentSection';
import { ApplicationStatusChip, DuplicateChip, NewMessageChip } from './badges';
import { Conversation, unread } from './Conversation';
import { DuplicatesPanel } from './DuplicatesPanel';

export interface PanelActions {
  canWrite: boolean;
  onClose: () => void;
  onMove: (stageId: string) => void;
  onReject: (reason?: RejectionReason) => void;
  /** Écrire au candidat ; {@code reply} quand on répond à son message. */
  onMessage: (reply?: boolean) => void;
  onOpen: (applicationId: string) => void;
}

export function CandidatePanel({ applicationId, ...actions }: PanelActions & { applicationId: string }) {
  const { t } = useTranslation();
  const { currentData: application, error } = useApplicationQuery(applicationId);
  // L'onglet reste le même d'un candidat à l'autre : on les compare avec j et k. Un lien peut en
  // désigner un (« onglet=notes » dans l'e-mail d'une mention).
  const [params] = useSearchParams();
  const [tab, setTab] = useState<PanelTab>(() => TABS.find((value) => value === params.get('onglet')) ?? 'file');
  const root = useRef<HTMLDivElement>(null);
  // Une autre fiche s'ouvre en haut : son nom et ses alertes se voient d'emblée.
  useEffect(() => {
    root.current?.parentElement?.scrollTo?.(0, 0);
  }, [applicationId]);

  return (
    <Box ref={root} sx={{ display: 'flex', flexDirection: 'column', minHeight: '100%' }}>
      {application ? (
        <Profile application={application} tab={tab} onTab={setTab} {...actions} />
      ) : (
        <Box sx={{ p: 3 }}>
          <CloseButton onClose={actions.onClose} />
          {error ? (
            <Alert severity="error">{errorMessage(error, t)}</Alert>
          ) : (
            <LinearProgress aria-label={t('common.loading')} />
          )}
        </Box>
      )}
    </Box>
  );
}

type PanelTab = 'file' | 'match' | 'interviews' | 'evaluations' | 'decision' | 'notes' | 'followUp';
const TABS: PanelTab[] = ['file', 'match', 'interviews', 'evaluations', 'decision', 'notes', 'followUp'];

type ProfileProps = PanelActions & { application: ApplicationDetail; tab: PanelTab; onTab: (tab: PanelTab) => void };

function CloseButton({ onClose }: { onClose: () => void }) {
  const { t } = useTranslation();
  return (
    <IconButton onClick={onClose} aria-label={t('applications.panel.close')} sx={{ float: 'inline-end' }}>
      <CloseRounded />
    </IconButton>
  );
}

function Profile({ application, canWrite, onClose, onMove, onReject, onMessage, onOpen, tab, onTab }: ProfileProps) {
  const { t, i18n } = useTranslation();
  const { data: offer } = useOfferQuery(application.offerId);
  const toast = useToast();
  const timeZone = useAppSelector((s) => s.auth.company?.timezone);
  const { data: templates = [] } = useMessageTemplatesQuery();
  const [review, { isLoading: reviewing }] = useReviewApplicationMutation();
  // La fenêtre vaut pour la candidature où on l'a ouverte, pas pour la suivante.
  const [planning, setPlanning] = useState<string | null>(null);
  const { currentData: interviews = [] } = useApplicationInterviewsQuery(application.id);
  const pendingDecision = interviews.some((interview) => interview.attention && interview.status !== 'CANCELLED');
  const { candidate, status } = application;
  // Une fiche anonymisée ne garde que sa trace : plus d'action possible, seulement l'historique.
  const erased = candidate.anonymized;
  const shownTab: PanelTab = erased ? 'followUp' : tab;
  const open = status === 'ACTIVE' || status === 'HIRED';
  const newMessage = !erased && application.messages.some(unread);
  const support = useAppSelector((s) => Boolean(s.auth.support));
  const { data: mentions = [] } = useMentionsQuery(undefined, { skip: support });
  const newMention = mentions.some((m) => m.applicationId === application.id && m.unread);
  // Comparer des profils montre des candidatures d'autres offres : réservé à qui peut écrire.
  const { currentData: duplicates = [] } = useDuplicatesQuery(application.id, {
    skip: !canWrite || erased || status === 'MERGED',
  });
  const dateTime = (value: string) => formatDateTime(value, i18n.language, timeZone);

  const run = async (action: 'keep' | 'reopen') => {
    const result = await review({ offerId: application.offerId, id: application.id, action });
    toast(result.error ? errorMessage(result.error, t) : t(action === 'keep' ? 'applications.kept' : 'applications.reopened'));
  };

  return (
    <>
      <Box component="header" sx={{ px: 3, pt: 2.5, pb: 2 }}>
        <CloseButton onClose={onClose} />
        <Box sx={{ display: 'flex', alignItems: 'flex-start', gap: 2 }}>
          <Box sx={{ flex: 1, minWidth: 0 }}>
            <Typography id="candidate-name" variant="h2">
              <bdi>{erased ? t('privacy.anonymizedName') : `${candidate.firstName} ${candidate.lastName}`}</bdi>
            </Typography>
            <Box sx={{ display: 'flex', flexWrap: 'wrap', alignItems: 'center', gap: 1, mt: 0.75, color: 'text.secondary' }}>
              <ApplicationStatusChip status={status} />
              {newMessage && shownTab !== 'followUp' && <NewMessageChip onClick={() => onTab('followUp')} />}
              {duplicates.length > 0 && <DuplicateChip onClick={() => onTab('file')} />}
              <Typography variant="body2">
                <bdi>{application.offerTitle}</bdi>
              </Typography>
            </Box>
          </Box>
          {application.score !== null && !erased && (
            <ButtonBase onClick={() => onTab('match')} sx={{ borderRadius: 1, p: 0.25 }}>
              <ScoreMark score={application.score} large />
            </ButtonBase>
          )}
        </Box>
        <Box sx={{ display: erased ? 'none' : 'flex', flexWrap: 'wrap', gap: 1, mt: 2, alignItems: 'center' }}>
          {canWrite && open && (
            <TextField
              select
              label={t('applications.panel.stage')}
              value={application.stageId}
              onChange={(e) => onMove(e.target.value)}
              sx={{ width: { xs: '100%', sm: 220 } }}
            >
              {application.stages.map((stage) => (
                <MenuItem key={stage.id} value={stage.id}>
                  <bdi>{stage.name}</bdi>
                </MenuItem>
              ))}
            </TextField>
          )}
          {canWrite && status === 'ACTIVE' && (
            <Button variant="contained" startIcon={<EventOutlined />} onClick={() => setPlanning(application.id)}>
              {t('interviews.plan')}
            </Button>
          )}
          {canWrite && candidate.email && status !== 'MERGED' && (
            <Button variant="outlined" startIcon={<MailOutlineRounded />} onClick={() => onMessage()}>
              {t('applications.panel.write')}
            </Button>
          )}
          {canWrite && status === 'ACTIVE' && (
            <Button color="error" onClick={() => onReject()}>
              {t('applications.reject')}
            </Button>
          )}
          {canWrite && status === 'REJECTED' && (
            <Button variant="outlined" loading={reviewing} onClick={() => void run('reopen')}>
              {t('applications.reopen')}
            </Button>
          )}
        </Box>
      </Box>

      {erased ? (
        <Alert severity="info" sx={{ mx: 3 }}>
          {t('privacy.anonymizedNotice')}
        </Alert>
      ) : (
      <Tabs
        value={tab}
        onChange={(_, value: PanelTab) => onTab(value)}
        aria-label={t('applications.panel.tabs.label')}
        // Sur un téléphone, les onglets défilent du doigt, sans flèches.
        variant="scrollable"
        scrollButtons={false}
        sx={{ px: 1.5, borderBottom: 1, borderColor: 'divider' }}
      >
        {TABS.map((value) => (
          <Tab
            key={value}
            value={value}
            id={`panel-tab-${value}`}
            aria-controls="panel-content"
            label={
              (value === 'followUp' && newMessage) || (value === 'notes' && newMention) ? (
                <Badge color="primary" variant="dot">
                  {t(`applications.panel.tabs.${value}`)}
                  <Box component="span" sx={visuallyHidden}>
                    {' '}
                    ({t(value === 'notes' ? 'notes.newMention' : 'applications.newMessage')})
                  </Box>
                </Badge>
              ) : (
                t(`applications.panel.tabs.${value}`)
              )
            }
            sx={{ minWidth: 0, px: { xs: 1, sm: 1.5 } }}
          />
        ))}
      </Tabs>
      )}

      <Box
        sx={{ px: 3, pb: 4 }}
        {...(!erased && { role: 'tabpanel', id: 'panel-content', 'aria-labelledby': `panel-tab-${tab}` })}
      >
        {application.mergedInto && (
          <Alert severity="info" sx={{ mt: 2 }}>
            {t('duplicates.mergedInto')}
            <Box sx={{ mt: 1 }}>
              <Button size="small" variant="outlined" color="inherit" onClick={() => onOpen(application.mergedInto!)}>
                {t('duplicates.openKept')}
              </Button>
            </Box>
          </Alert>
        )}
        {pendingDecision && shownTab !== 'interviews' && !erased && (
          <Alert
            severity="warning"
            sx={{ mt: 2 }}
            action={
              <Button color="inherit" size="small" onClick={() => onTab('interviews')}>
                {t('interviews.see')}
              </Button>
            }
          >
            {t('interviews.needsDecision')}
          </Alert>
        )}
        {shownTab === 'file' && duplicates.length > 0 && (
          <DuplicatesPanel application={application} duplicates={duplicates} onOpen={onOpen} />
        )}
        {application.knockoutStatus === 'TO_REVIEW' && status === 'ACTIVE' && !erased && (
          <Alert severity="warning" sx={{ mt: 2 }}>
            <Typography variant="subtitle2">{t('applications.panel.knockoutTitle')}</Typography>
            {application.knockoutReasons.map((reason) => (
              <Box key={`${reason.kind}-${reason.questionId ?? reason.label}`} sx={{ mt: 0.5 }}>
                <Typography variant="body2">
                  <bdi>{reason.kind === 'LANGUAGE' ? languageName(reason.label, i18n.language) : reason.label}</bdi>
                </Typography>
                <Typography variant="body2">{knockoutText(reason, t)}</Typography>
              </Box>
            ))}
            <Typography variant="body2" sx={{ mt: 1 }}>
              {t('applications.panel.knockoutHint')}
            </Typography>
            {canWrite && (
              <Box sx={{ display: 'flex', flexWrap: 'wrap', gap: 1, mt: 1 }}>
                <Button size="small" variant="contained" loading={reviewing} onClick={() => void run('keep')}>
                  {t('applications.keep')}
                </Button>
                <Button size="small" color="error" onClick={() => onReject('KNOCKOUT')}>
                  {t('applications.reject')}
                </Button>
              </Box>
            )}
          </Alert>
        )}
        {status === 'REJECTED' && application.rejectionReason && (
          <Alert severity="info" icon={false} sx={{ mt: 2 }}>
            {t('applications.panel.rejectedFor', { reason: t(`applications.reasons.${application.rejectionReason}`) })}
            {application.rejectionComment && (
              <Typography variant="body2" dir="auto" sx={{ mt: 0.5, whiteSpace: 'pre-wrap' }}>
                {application.rejectionComment}
              </Typography>
            )}
          </Alert>
        )}

        {shownTab === 'file' && (
          <>
            <Box sx={{ mt: 2 }}>
              <Facts
                facts={[
                  [t('applications.panel.email'), candidate.email && <MuiLink href={`mailto:${candidate.email}`}><bdi>{candidate.email}</bdi></MuiLink>],
                  [t('applications.panel.phone'), candidate.phone && <MuiLink href={`tel:${candidate.phone}`}><bdi dir="ltr">{candidate.phone}</bdi></MuiLink>],
                  [t('applications.panel.city'), candidate.city],
                  [t('applications.panel.salary'), application.expectedSalary !== null && offer && formatPay(application.expectedSalary, offer, i18n.language, t)],
                  [t('applications.panel.availability'), application.availability && t(`availability.${application.availability}`)],
                  [t('applications.panel.source'), [t(`applications.sources.${application.source}`), application.sourceDetail].filter(Boolean).join(', ')],
                  [t('applications.panel.applied'), dateTime(application.appliedAt)],
                ]}
              />
            </Box>

            {application.documents.length > 0 && <Documents application={application} />}

            {application.answers.length > 0 && (
              <Part title={t('applications.panel.answers')}>
                <Facts
                  facts={application.answers.map((answer) => [
                    answer.label,
                    answer.type === 'YES_NO' ? t(answer.value === 'yes' ? 'common.yes' : 'common.no') : answer.value,
                  ])}
                />
              </Part>
            )}

            {application.coverLetter && (
              <Part title={t('applications.panel.coverLetter')}>
                <Typography dir="auto" sx={{ whiteSpace: 'pre-wrap', overflowWrap: 'anywhere' }}>
                  {application.coverLetter}
                </Typography>
              </Part>
            )}

            {application.consents.length > 0 && (
              <Part title={t('applications.panel.consents')}>
                {application.consents.map((consent) => (
                  <Box key={consent.id}>
                    <Typography variant="body2">{t(`applications.panel.purposes.${consent.purpose}`)}</Typography>
                    <Typography variant="body2" color="textSecondary">
                      {consent.withdrawnAt
                        ? t('applications.panel.withdrawnOn', { date: dateTime(consent.withdrawnAt) })
                        : t('applications.panel.grantedOn', { date: dateTime(consent.grantedAt) })}
                    </Typography>
                  </Box>
                ))}
              </Part>
            )}

            {application.mergedProfiles.length > 0 && (
              <Part title={t('duplicates.mergedProfiles')}>
                {application.mergedProfiles.map((profile) => (
                  <Typography key={profile.id} variant="body2" sx={{ overflowWrap: 'anywhere' }}>
                    <bdi>
                      {profile.firstName} {profile.lastName}
                    </bdi>
                    {[profile.email, profile.phone].filter(Boolean).map((value) => (
                      <Box component="span" key={value} sx={{ color: 'text.secondary' }}>
                        , <bdi dir="ltr">{value}</bdi>
                      </Box>
                    ))}
                  </Typography>
                ))}
              </Part>
            )}

            {application.otherApplications.length > 0 && (
              <Part title={t('applications.panel.others')}>
                {application.otherApplications.map((other) => (
                  <Box key={other.id} sx={{ display: 'flex', flexWrap: 'wrap', gap: 1, alignItems: 'center' }}>
                    <MuiLink component={Link} to={`/offres/${other.offerId}?candidature=${other.id}`} dir="auto">
                      {other.offerTitle}
                    </MuiLink>
                    <ApplicationStatusChip status={other.status} />
                  </Box>
                ))}
              </Part>
            )}

            {canWrite && (
              <Part title={t('talent.section')}>
                <TalentSection key={candidate.id} candidateId={candidate.id} applicationId={application.id} />
              </Part>
            )}

            {canWrite && <CandidateData candidate={candidate} />}
          </>
        )}

        {shownTab === 'match' && (
          <>
            <ScorePanel application={application} offer={offer} canWrite={canWrite} />
            <CvPanel application={application} offer={offer} canWrite={canWrite} />
          </>
        )}

        {shownTab === 'interviews' && <ApplicationInterviews applicationId={application.id} canWrite={canWrite} />}

        {shownTab === 'evaluations' && (
          <>
            <EvaluationsPanel applicationId={application.id} canWrite={canWrite} />
            <AssessmentSection application={application} canWrite={canWrite} />
          </>
        )}

        {shownTab === 'decision' && (
          <DecisionPanel
            key={application.id}
            application={application}
            offer={offer}
            canWrite={canWrite}
            onReject={() => onReject()}
          />
        )}

        {shownTab === 'notes' && <NotesPanel key={application.id} applicationId={application.id} />}

        {shownTab === 'followUp' && (
          <>
            {!erased && (
            <Part title={t('applications.panel.messages')}>
              <Conversation
                key={application.id}
                application={application}
                canWrite={canWrite}
                onReply={() => onMessage(true)}
                dateTime={dateTime}
              />
            </Part>
            )}

            <Part title={t('applications.panel.history')}>
              <Box component="ol" sx={{ listStyle: 'none', m: 0, p: 0, display: 'grid', gap: 1.25 }}>
                {application.events.map((event) => (
                  <li key={event.id}>
                    <Typography variant="body2" dir="auto">
                      {eventText(event, templates, i18n.language, t, timeZone)}
                    </Typography>
                    <Typography variant="body2" color="textSecondary">
                      {dateTime(event.at)}
                      {event.actorName && `, ${t('applications.events.by', { name: event.actorName })}`}
                    </Typography>
                  </li>
                ))}
              </Box>
            </Part>
          </>
        )}
      </Box>
      {planning === application.id && (
        <ScheduleDialog
          applicationId={application.id}
          offerId={application.offerId}
          candidateName={`${candidate.firstName} ${candidate.lastName}`}
          onSent={() => onTab('interviews')}
          onClose={() => setPlanning(null)}
        />
      )}
    </>
  );
}

function Part({ title, children }: { title: string; children: ReactNode }) {
  return (
    <Box component="section" sx={{ borderTop: 1, borderColor: 'divider', pt: 2, mt: 2.5, display: 'grid', gap: 1.5 }}>
      <Typography variant="h3">{title}</Typography>
      {children}
    </Box>
  );
}

/** Liste « intitulé : valeur » ; les valeurs absentes ne prennent pas de place. */
function Facts({ facts }: { facts: [string, ReactNode][] }) {
  return (
    <Box
      component="dl"
      sx={{ display: 'grid', gridTemplateColumns: { xs: '1fr', sm: 'minmax(90px, max-content) 1fr' }, columnGap: 2, rowGap: 0.5, m: 0 }}
    >
      {facts
        .filter(([, value]) => value)
        .map(([label, value], index) => (
          <Box key={index} sx={{ display: 'contents' }}>
            <Typography component="dt" variant="body2" color="textSecondary">
              <bdi>{label}</bdi>
            </Typography>
            <Typography component="dd" variant="body2" sx={{ m: 0, overflowWrap: 'anywhere' }}>
              <bdi>{value}</bdi>
            </Typography>
          </Box>
        ))}
    </Box>
  );
}

function Documents({ application }: { application: ApplicationDetail }) {
  const { t, i18n } = useTranslation();
  const toast = useToast();
  const [getLink, { isLoading }] = useDocumentLinkMutation();
  const size = new Intl.NumberFormat(i18n.language, { style: 'unit', unit: 'kilobyte', maximumFractionDigits: 0 });

  // Le lien est demandé au moment du clic : chaque ouverture est inscrite au journal.
  const open = async (documentId: string) => {
    // L'onglet est ouvert pendant le clic, sinon le navigateur le bloque.
    const tab = window.open('', '_blank');
    if (tab) tab.opener = null;
    const result = await getLink({ applicationId: application.id, documentId });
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
    <Part title={t('applications.panel.documents')}>
      {application.documents.map((document) => (
        <Box key={document.id} sx={{ display: 'flex', alignItems: 'center', gap: 1.5 }}>
          <DescriptionOutlined color="action" />
          <Box sx={{ flex: 1, minWidth: 0 }}>
            <Typography variant="body2" noWrap title={document.filename}>
              <bdi>{document.filename}</bdi>
            </Typography>
            <Typography variant="body2" color="textSecondary">
              {size.format(Math.max(1, document.size / 1024))}
            </Typography>
          </Box>
          <Button size="small" variant="outlined" disabled={isLoading} onClick={() => void open(document.id)}>
            {t('applications.panel.openDocument')}
          </Button>
        </Box>
      ))}
    </Part>
  );
}

function knockoutText(reason: KnockoutReason, t: TFunction): string {
  if (reason.kind === 'SKILL') return t('applications.panel.skillMissing');
  if (reason.kind === 'SKILL_BASIC') return t('applications.panel.skillBasic');
  if (reason.kind === 'LANGUAGE') {
    return t('applications.panel.languageMissing', { level: levelName(reason.accepted[0] ?? '', t) });
  }
  const yesNo = (value: string) => (reason.type === 'YES_NO' ? t(value === 'yes' ? 'common.yes' : 'common.no') : value);
  const answer = reason.answer ? yesNo(reason.answer) : t('applications.panel.noAnswer');
  const expected =
    reason.minimum !== null
      ? t('applications.panel.atLeast', { value: reason.minimum })
      : reason.accepted.map(yesNo).join(', ');
  return `${t('applications.panel.answered', { answer })}. ${t('applications.panel.expected', { expected })}.`;
}

function eventText(
  event: ApplicationEvent,
  templates: MessageTemplate[],
  language: string,
  t: TFunction,
  timeZone?: string,
): string {
  const { details } = event;
  switch (event.type) {
    case 'INTERVIEW_PROPOSED':
      return t('applications.events.INTERVIEW_PROPOSED', { count: Number(details.slots) });
    case 'INTERVIEW_CONFIRMED':
      return t('applications.events.INTERVIEW_CONFIRMED', { date: formatDateTime(String(details.startsAt), language, timeZone) });
    case 'INTERVIEW_CHANGED':
      if (details.startsAt) {
        return t('applications.events.INTERVIEW_MOVED', { date: formatDateTime(String(details.startsAt), language, timeZone) });
      }
      return details.reason === 'PROPOSED_AGAIN'
        ? t('applications.events.INTERVIEW_PROPOSED_AGAIN')
        : t('applications.events.INTERVIEW_CALENDAR', { what: t(`interviews.changes.${details.reason}`) });
    case 'EVALUATION_SUBMITTED':
      return t('applications.events.EVALUATION_SUBMITTED', { stage: details.stage });
    case 'ASSESSMENT_SENT':
    case 'ASSESSMENT_SUBMITTED':
      return t(`applications.events.${event.type}`, { title: details.title });
    case 'ASSESSMENT_GRADED':
      return t('applications.events.ASSESSMENT_GRADED', { title: details.title, score: details.score });
    case 'STAGE_CHANGED':
      return t(details.rule ? 'applications.events.autoMoved' : 'applications.events.STAGE_CHANGED', {
        from: details.from,
        to: details.to,
      });
    case 'WITHDRAWN':
      return t(details.cause === 'ERASURE' ? 'applications.events.WITHDRAWN_ERASED' : 'applications.events.WITHDRAWN');
    case 'REJECTED':
      return t('applications.events.REJECTED', { reason: t(`applications.reasons.${details.reason}`) });
    case 'DECISION_CONCLUDED':
      return t(details.outcome === 'HIRE' ? 'applications.events.DECISION_HIRE' : 'applications.events.DECISION_REJECT');
    case 'DUPLICATE_MERGED':
      return t('applications.events.DUPLICATE_MERGED', {
        date: formatDate(details.appliedAt ?? event.at, language),
        source: t(`applications.sources.${details.source as ApplicationSource}`),
      });
    case 'MESSAGE_SENT': {
      const template = templates.find((item) => item.key === details.template && item.locale === language);
      const subject = details.subject ?? template?.name ?? details.template;
      // Après un effacement, le sujet d'un message libre n'existe plus.
      return subject ? t('applications.events.MESSAGE_SENT', { subject }) : t('applications.events.MESSAGE_SENT_PLAIN');
    }
    default:
      return t(`applications.events.${event.type}`);
  }
}
