import LocalOfferOutlined from '@mui/icons-material/LocalOfferOutlined';
import Box from '@mui/material/Box';
import Checkbox from '@mui/material/Checkbox';
import Chip from '@mui/material/Chip';
import Link from '@mui/material/Link';
import Typography from '@mui/material/Typography';
import { useTranslation } from 'react-i18next';
import { Link as RouterLink } from 'react-router';
import type { FoundCandidate } from '../../api/types';
import { formatDate } from '../../i18n/format';
import { Highlight } from '../../ui/Highlight';
import { formatDuration } from '../matching/format';
import { segments } from './criteria';

const SKILLS_SHOWN = 8;

/**
 * Un candidat trouvé : la ligne entière ouvre la fiche de sa dernière candidature. Avec
 * {@code onSelect}, une case le choisit pour une action groupée.
 */
export function ResultRow({ candidate, selected, onSelect }: {
  candidate: FoundCandidate;
  selected?: boolean;
  onSelect?: (selected: boolean) => void;
}) {
  const { t, i18n } = useTranslation();
  const name = `${candidate.firstName} ${candidate.lastName}`;
  // Les compétences trouvées passent devant et sont surlignées.
  const matched = new Set(candidate.matchedSkills);
  const skills = [...candidate.skills].sort((a, b) => Number(matched.has(b)) - Number(matched.has(a)));
  const facts = [
    candidate.city,
    candidate.experienceMonths !== null &&
      (candidate.experienceMonths > 0
        ? t('search.experienceOf', { duration: formatDuration(candidate.experienceMonths, t) })
        : t('search.noExperience')),
    candidate.education && candidate.education !== 'NONE' && t(`offers.education.${candidate.education}`),
    candidate.availability && t(`search.available.${candidate.availability}`),
  ].filter((fact): fact is string => Boolean(fact));

  return (
    <Box
      component="li"
      sx={{
        position: 'relative',
        display: 'grid',
        gap: 0.75,
        px: { xs: 2, sm: 2.5 },
        ...(onSelect && { paddingInlineStart: { xs: 6, sm: 6.5 } }),
        py: 2,
        borderTop: 1,
        borderColor: 'divider',
        '&:first-of-type': { borderTop: 0 },
        '&:hover': { bgcolor: 'rgb(43 69 212 / 0.03)' },
      }}
    >
      {onSelect && (
        <Checkbox
          size="small"
          checked={selected ?? false}
          onChange={(e) => onSelect(e.target.checked)}
          slotProps={{ input: { 'aria-label': t('search.select', { name }) } }}
          // Au-dessus de la zone cliquable de la ligne.
          sx={{ position: 'absolute', zIndex: 1, top: 12, insetInlineStart: { xs: 6, sm: 10 } }}
        />
      )}
      <Box sx={{ display: 'flex', flexWrap: 'wrap', alignItems: 'baseline', columnGap: 2, rowGap: 0.25 }}>
        <Typography variant="h2" component="h2" sx={{ fontSize: '1.0625rem' }}>
          {candidate.applicationId && candidate.offerId ? (
            <Link
              component={RouterLink}
              to={`/offres/${candidate.offerId}?candidature=${candidate.applicationId}`}
              color="inherit"
              underline="none"
              // La zone cliquable couvre toute la ligne.
              sx={{ '&::after': { content: '""', position: 'absolute', inset: 0 } }}
            >
              <bdi>{name}</bdi>
            </Link>
          ) : (
            <bdi>{name}</bdi>
          )}
        </Typography>
        {candidate.offerTitle && candidate.lastAppliedAt && (
          <Typography variant="body2" color="textSecondary" sx={{ marginInlineStart: 'auto' }}>
            {t('search.appliedFor', {
              offer: candidate.offerTitle,
              date: formatDate(candidate.lastAppliedAt, i18n.language),
            })}
            {candidate.applications > 1 && ` (${t('search.otherApplications', { count: candidate.applications - 1 })})`}
          </Typography>
        )}
      </Box>

      {candidate.headline && (
        <Typography sx={{ fontWeight: 600 }}>
          <bdi>{candidate.headline}</bdi>
        </Typography>
      )}
      {facts.length > 0 && (
        <Box sx={{ display: 'flex', flexWrap: 'wrap', columnGap: 2.5, rowGap: 0.25 }}>
          {facts.map((fact) => (
            <Typography key={fact} variant="body2" color="textSecondary">
              <bdi>{fact}</bdi>
            </Typography>
          ))}
        </Box>
      )}
      {skills.length > 0 && (
        <Box sx={{ display: 'flex', flexWrap: 'wrap', gap: 0.75 }}>
          {skills.slice(0, SKILLS_SHOWN).map((skill) =>
            matched.has(skill) ? (
              <Typography key={skill} variant="body2" sx={{ fontWeight: 650, py: 0.25 }}>
                <Highlight>
                  <bdi>{skill}</bdi>
                </Highlight>
              </Typography>
            ) : (
              <Chip key={skill} size="small" variant="outlined" label={<bdi>{skill}</bdi>} />
            ),
          )}
          {skills.length > SKILLS_SHOWN && (
            <Typography variant="body2" color="textSecondary" sx={{ alignSelf: 'center' }}>
              {t('search.moreSkills', { count: skills.length - SKILLS_SHOWN })}
            </Typography>
          )}
        </Box>
      )}
      {candidate.tags.length > 0 && (
        <Box sx={{ display: 'flex', flexWrap: 'wrap', alignItems: 'center', gap: 0.75 }}>
          <LocalOfferOutlined fontSize="small" titleAccess={t('talent.tags')} sx={{ color: 'text.secondary' }} />
          {candidate.tags.map((tag) => (
            <Chip key={tag} size="small" label={<bdi>{tag}</bdi>} />
          ))}
        </Box>
      )}
      {candidate.excerpts.map((excerpt) => (
        <Typography
          key={excerpt}
          variant="body2"
          color="textSecondary"
          dir="auto"
          sx={{ borderInlineStart: 2, borderColor: 'divider', paddingInlineStart: 1.5 }}
        >
          {segments(excerpt).map((segment, i) =>
            segment.marked ? <Highlight key={i}>{segment.text}</Highlight> : <span key={i}>{segment.text}</span>,
          )}
        </Typography>
      ))}
    </Box>
  );
}
