import EditOutlined from '@mui/icons-material/EditOutlined';
import Alert from '@mui/material/Alert';
import Box from '@mui/material/Box';
import Button from '@mui/material/Button';
import Chip from '@mui/material/Chip';
import LinearProgress from '@mui/material/LinearProgress';
import Typography from '@mui/material/Typography';
import { useState, type ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import { api, useCvAnalysisQuery, useRetryCvAnalysisMutation } from '../../api/api';
import { errorMessage } from '../../api/errors';
import type { ApplicationDetail, CvAnalysis, CvSkill, Offer } from '../../api/types';
import { formatMonth } from '../../i18n/format';
import { Highlight } from '../../ui/Highlight';
import { useToast } from '../../ui/Toast';
import { languageName } from '../offers/labels';
import { CvCorrectionDialog } from './CvCorrectionDialog';
import { fold } from '../applications/filter';
import { formatDuration, levelName } from './format';

interface Props {
  application: ApplicationDetail;
  offer: Offer | undefined;
  canWrite: boolean;
}

/** Ce que la lecture du CV a compris, à vérifier et corriger. */
export function CvPanel({ application, offer, canWrite }: Props) {
  const { t } = useTranslation();
  const toast = useToast();
  const known = api.endpoints.cvAnalysis.useQueryState(application.id);
  const { currentData: analysis, error } = useCvAnalysisQuery(application.id, {
    skip: !application.cvDocumentId,
    pollingInterval: known.data?.status === 'PENDING' ? 2000 : 0,
  });
  const [retry, { isLoading: retrying }] = useRetryCvAnalysisMutation();
  const [editing, setEditing] = useState(false);

  if (!application.cvDocumentId) return null;

  const read = async () => {
    const result = await retry(application.id);
    if (result.error) toast(errorMessage(result.error, t));
  };

  // Un CV déposé avant l'analyse n'a pas encore été lu.
  const never = error && 'status' in error && error.status === 404;

  return (
    <Box component="section" aria-labelledby="cv-title" sx={{ borderTop: 1, borderColor: 'divider', mt: 2.5, pt: 2, display: 'grid', gap: 1.5 }}>
      <Box sx={{ display: 'flex', flexWrap: 'wrap', alignItems: 'center', gap: 1 }}>
        <Typography id="cv-title" variant="h3" sx={{ flex: 1 }}>
          {t('cv.title')}
        </Typography>
        {canWrite && analysis && analysis.status !== 'PENDING' && (
          <Button size="small" startIcon={<EditOutlined />} onClick={() => setEditing(true)}>
            {analysis.status === 'DONE' ? t('cv.correct') : t('cv.enterByHand')}
          </Button>
        )}
      </Box>

      {never && canWrite && (
        <Button variant="outlined" loading={retrying} onClick={() => void read()} sx={{ justifySelf: 'start' }}>
          {t('cv.retry')}
        </Button>
      )}
      {error && !never && <Alert severity="error">{errorMessage(error, t)}</Alert>}
      {analysis?.status === 'PENDING' && (
        <Box>
          <Typography variant="body2" color="text.secondary" role="status">
            {t('cv.reading')}
          </Typography>
          <LinearProgress sx={{ mt: 1 }} aria-label={t('cv.reading')} />
        </Box>
      )}
      {analysis?.status === 'FAILED' && (
        <Alert
          severity="warning"
          action={
            canWrite && (
              <Button color="inherit" size="small" loading={retrying} onClick={() => void read()}>
                {t('cv.retry')}
              </Button>
            )
          }
        >
          {t('cv.failed')}
        </Alert>
      )}
      {analysis?.status === 'DONE' && <Profile analysis={analysis} offer={offer} />}

      {editing && analysis && (
        <CvCorrectionDialog application={application} analysis={analysis} onClose={() => setEditing(false)} />
      )}
    </Box>
  );
}

function Profile({ analysis, offer }: { analysis: CvAnalysis; offer: Offer | undefined }) {
  const { t, i18n } = useTranslation();
  const { profile } = analysis;
  const wanted = new Set((offer?.skills ?? []).map((skill) => fold(skill.name)));
  const month = (value: string) => formatMonth(value, i18n.language);

  const facts: [string, ReactNode][] = [
    [t('cv.headline'), profile.headline],
    [t('cv.experience'), profile.experienceMonths === null ? null : formatDuration(profile.experienceMonths, t)],
    [t('cv.internships'), profile.internshipMonths > 0 ? formatDuration(profile.internshipMonths, t) : null],
    [t('cv.education'), profile.educationLevel && t(`offers.education.${profile.educationLevel}`)],
    [t('cv.city'), profile.city],
    [
      t('cv.languages'),
      profile.languages
        .map((l) => (l.level ? `${languageName(l.code, i18n.language)} (${levelName(l.level, t)})` : languageName(l.code, i18n.language)))
        .join(', '),
    ],
  ];

  return (
    <>
      {(analysis.edited || analysis.method === 'OCR') && (
        <Typography variant="body2" color="text.secondary">
          {t(analysis.edited ? 'cv.edited' : 'cv.ocr')}
        </Typography>
      )}
      <Box component="dl" sx={{ display: 'grid', gridTemplateColumns: { xs: '1fr', sm: 'minmax(90px, max-content) 1fr' }, columnGap: 2, rowGap: 0.5, m: 0 }}>
        {facts
          .filter(([, value]) => value)
          .map(([label, value]) => (
            <Box key={label} sx={{ display: 'contents' }}>
              <Typography component="dt" variant="body2" color="text.secondary">
                {label}
              </Typography>
              <Typography component="dd" variant="body2" sx={{ m: 0 }}>
                <bdi>{value}</bdi>
              </Typography>
            </Box>
          ))}
      </Box>

      <Box>
        <Typography variant="subtitle2" sx={{ mb: 0.75 }}>
          {t('cv.skills')}
        </Typography>
        {profile.skills.length === 0 ? (
          <Typography variant="body2" color="text.secondary">
            {t('cv.noSkills')}
          </Typography>
        ) : (
          <Box component="ul" sx={{ listStyle: 'none', m: 0, p: 0, display: 'flex', flexWrap: 'wrap', gap: 0.75 }}>
            {profile.skills.map((skill) => {
              const label = skill.basic ? t('cv.basicSkill', { name: skill.name }) : skill.name;
              return (
                <li key={skill.id}>
                  {/* Une compétence demandée par l'offre est surlignée. */}
                  <Chip size="small" variant="outlined" label={wanted.has(fold(skill.name)) ? <Highlight>{label}</Highlight> : label} />
                </li>
              );
            })}
          </Box>
        )}
      </Box>

      {profile.experiences.length > 0 && (
        <Box>
          <Typography variant="subtitle2" sx={{ mb: 0.5 }}>
            {t('cv.positions')}
          </Typography>
          {profile.experiences.map((experience, index) => (
            <Box key={index} sx={{ mt: index ? 1 : 0 }}>
              <Typography variant="body2">
                <bdi>{[experience.title, experience.organization].filter(Boolean).join(', ')}</bdi>
              </Typography>
              <Typography variant="body2" color="text.secondary">
                {t('cv.period', { start: month(experience.start), end: experience.end ? month(experience.end) : t('cv.present') })}
                {experience.internship && ` (${t('cv.internship')})`}
              </Typography>
            </Box>
          ))}
        </Box>
      )}

      {profile.education.length > 0 && (
        <Box>
          <Typography variant="subtitle2" sx={{ mb: 0.5 }}>
            {t('cv.studies')}
          </Typography>
          {profile.education.map((study, index) => (
            <Typography key={index} variant="body2" dir="auto">
              {study.label}
              {study.ongoing && ` (${t('cv.ongoing')})`}
            </Typography>
          ))}
        </Box>
      )}

      {analysis.text && (
        <Box component="details" sx={{ '& summary': { cursor: 'pointer' } }}>
          <summary>
            <Typography component="span" variant="subtitle2">
              {t('cv.text')}
            </Typography>
          </summary>
          <Typography variant="body2" color="text.secondary" sx={{ my: 1 }}>
            {t('cv.textHint')}
          </Typography>
          <Typography
            variant="body2"
            dir="auto"
            sx={{ whiteSpace: 'pre-wrap', overflowWrap: 'anywhere', bgcolor: 'background.default', borderRadius: 1, p: 1.5, maxHeight: 360, overflowY: 'auto' }}
          >
            <Highlighted text={analysis.text} mentions={profile.skills} />
          </Typography>
        </Box>
      )}
    </>
  );
}

/** Le texte du CV, les compétences reconnues surlignées à leur place. */
function Highlighted({ text, mentions }: { text: string; mentions: CvSkill[] }) {
  const parts: ReactNode[] = [];
  let done = 0;
  // À la même position, l'expression la plus longue l'emporte : « Spring Boot » avant « Spring ».
  for (const mention of mentions.filter((m) => m.start >= 0).sort((a, b) => a.start - b.start || b.end - a.end)) {
    if (mention.start < done || mention.end > text.length) continue;
    parts.push(text.slice(done, mention.start));
    parts.push(<Highlight key={mention.start}>{text.slice(mention.start, mention.end)}</Highlight>);
    done = mention.end;
  }
  parts.push(text.slice(done));
  return <>{parts}</>;
}
