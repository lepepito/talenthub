import AddRounded from '@mui/icons-material/AddRounded';
import Autocomplete from '@mui/material/Autocomplete';
import Box from '@mui/material/Box';
import Button from '@mui/material/Button';
import Chip from '@mui/material/Chip';
import Menu from '@mui/material/Menu';
import MenuItem from '@mui/material/MenuItem';
import MuiLink from '@mui/material/Link';
import TextField from '@mui/material/TextField';
import Typography from '@mui/material/Typography';
import { useState, type UIEvent } from 'react';
import { useTranslation } from 'react-i18next';
import { Link } from 'react-router';
import {
  useAddPoolMembersMutation,
  useCandidateRemindersQuery,
  useCandidateTalentQuery,
  usePoolsQuery,
  useRemovePoolMemberMutation,
  useRequestTalentConsentMutation,
  useSetTagsMutation,
  useTagsQuery,
} from '../../api/api';
import { errorMessage } from '../../api/errors';
import { useAppSelector } from '../../app/store';
import { formatDate } from '../../i18n/format';
import { useToast } from '../../ui/Toast';
import { ReminderDialog } from './ReminderDialog';
import { ReminderList } from './ReminderList';

/** Étiquettes, viviers et relances d'un candidat, depuis sa fiche. */
export function TalentSection({ candidateId, applicationId }: { candidateId: string; applicationId: string }) {
  const { t } = useTranslation();
  const support = useAppSelector((s) => Boolean(s.auth.support));
  const { currentData: talent } = useCandidateTalentQuery(candidateId);
  const { currentData: reminders = [] } = useCandidateRemindersQuery(candidateId);
  const [planning, setPlanning] = useState(false);
  if (!talent) return null;
  const open = reminders.filter((r) => !r.done);

  return (
    <>
      <Tags candidateId={candidateId} tags={talent.tags} readOnly={support} />
      <Pools
        candidateId={candidateId}
        pools={talent.pools}
        consented={talent.consented}
        consentRequestedAt={talent.consentRequestedAt}
        readOnly={support}
      />
      <Box sx={{ display: 'grid', gap: 0.5 }}>
        <Typography variant="subtitle2">{t('talent.reminders')}</Typography>
        {open.length > 0 && <ReminderList reminders={open} readOnly={support} />}
        {!support && (
          <Box>
            <Button size="small" startIcon={<AddRounded />} onClick={() => setPlanning(true)}>
              {t('talent.addReminder')}
            </Button>
          </Box>
        )}
      </Box>
      {planning && <ReminderDialog candidateId={candidateId} applicationId={applicationId} onClose={() => setPlanning(false)} />}
    </>
  );
}

function Tags({ candidateId, tags, readOnly }: { candidateId: string; tags: string[]; readOnly: boolean }) {
  const { t } = useTranslation();
  const toast = useToast();
  const { data: known = [] } = useTagsQuery();
  const [save] = useSetTagsMutation();

  return (
    <Autocomplete
      multiple
      freeSolo
      disableClearable
      readOnly={readOnly}
      options={known.map((k) => k.label).filter((label) => !tags.includes(label))}
      value={tags}
      onChange={(_, next) => {
        const cleaned = (next as string[]).map((value) => value.trim()).filter(Boolean);
        void save({ candidateId, tags: cleaned }).then((result) => {
          if (result.error) toast(errorMessage(result.error, t));
        });
      }}
      renderInput={(params) => (
        <TextField {...params} label={t('talent.tags')} helperText={readOnly ? undefined : t('talent.tagsHint')} />
      )}
    />
  );
}

function Pools({ candidateId, pools, consented, consentRequestedAt, readOnly }: {
  candidateId: string;
  pools: { id: string; name: string }[];
  consented: boolean;
  consentRequestedAt: string | null;
  readOnly: boolean;
}) {
  const { t, i18n } = useTranslation();
  const toast = useToast();
  const { data: all = [] } = usePoolsQuery();
  const [add] = useAddPoolMembersMutation();
  const [remove] = useRemovePoolMemberMutation();
  const [request, { isLoading: requesting }] = useRequestTalentConsentMutation();
  const [anchor, setAnchor] = useState<HTMLElement | null>(null);
  const available = all.filter((pool) => !pools.some((mine) => mine.id === pool.id));
  // Une relance de la demande est possible après deux semaines.
  const [now] = useState(() => Date.now());
  const recentlyAsked = consentRequestedAt !== null && now - Date.parse(consentRequestedAt) < 14 * 24 * 3600 * 1000;
  const report = (result: { error?: unknown }, done?: string) => {
    if (result.error) toast(errorMessage(result.error, t));
    else if (done) toast(done);
  };

  return (
    <Box sx={{ display: 'grid', gap: 0.75 }}>
      <Typography variant="subtitle2">{t('talent.pools')}</Typography>
      {pools.length > 0 && (
        <Box sx={{ display: 'flex', flexWrap: 'wrap', gap: 1 }}>
          {pools.map((pool) => (
            <Chip
              key={pool.id}
              component={Link}
              to={`/viviers/${pool.id}`}
              clickable
              label={<bdi>{pool.name}</bdi>}
              onDelete={
                readOnly
                  ? undefined
                  : (e: UIEvent) => {
                      // Le retrait ne doit pas suivre le lien du vivier.
                      e.preventDefault();
                      void remove({ poolId: pool.id, candidateId }).then(report);
                    }
              }
            />
          ))}
        </Box>
      )}
      {!consented ? (
        <>
          <Typography variant="body2" color="textSecondary">
            {t('talent.noConsent')}
          </Typography>
          {consentRequestedAt && (
            <Typography variant="body2" color="textSecondary">
              {t('talent.consentRequested', { date: formatDate(consentRequestedAt, i18n.language) })}
            </Typography>
          )}
          {!recentlyAsked && !readOnly && (
            <Box>
              <Button size="small" variant="outlined" loading={requesting} onClick={() => void request(candidateId).then((r) => report(r, t('talent.consentSent')))}>
                {t('talent.askConsent')}
              </Button>
            </Box>
          )}
        </>
      ) : (
        !readOnly &&
        (all.length === 0 ? (
          <Typography variant="body2" color="textSecondary">
            <MuiLink component={Link} to="/viviers">
              {t('talent.createFirstPool')}
            </MuiLink>
          </Typography>
        ) : (
          available.length > 0 && (
            <Box>
              <Button size="small" startIcon={<AddRounded />} onClick={(e) => setAnchor(e.currentTarget)} aria-haspopup="menu">
                {t('talent.addToPool')}
              </Button>
              <Menu anchorEl={anchor} open={Boolean(anchor)} onClose={() => setAnchor(null)}>
                {available.map((pool) => (
                  <MenuItem
                    key={pool.id}
                    onClick={() => {
                      setAnchor(null);
                      void add({ poolId: pool.id, candidateIds: [candidateId] }).then((r) => report(r));
                    }}
                  >
                    <bdi>{pool.name}</bdi>
                  </MenuItem>
                ))}
              </Menu>
            </Box>
          )
        ))
      )}
    </Box>
  );
}
