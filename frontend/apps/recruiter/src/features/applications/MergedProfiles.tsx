import { Box, Button, Checkbox, FormControlLabel, Typography } from '@mui/material';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { useMergesQuery, useUndoMergeMutation } from '../../api/api';
import type { ApplicationDetail, ProfileMerge } from '../../api/types';
import { formatDate } from '../../i18n/format';
import { FormDialog } from '../../ui/FormDialog';
import { useToast } from '../../ui/Toast';

/** Les profils réunis sur cette fiche, et l'annulation de la fusion qui les a apportés. */
export function MergedProfiles({ application, canWrite }: { application: ApplicationDetail; canWrite: boolean }) {
  const { t, i18n } = useTranslation();
  const { data: merges = [] } = useMergesQuery(application.id, { skip: !canWrite });
  const [undoing, setUndoing] = useState<ProfileMerge | null>(null);

  return (
    <>
      {application.mergedProfiles.map((profile) => {
        const merge = merges.find((item) => item.profileId === profile.id);
        return (
          <Box key={profile.id}>
            <Typography variant="body2" sx={{ overflowWrap: 'anywhere' }}>
              <bdi>
                {profile.firstName} {profile.lastName}
              </bdi>
              {[profile.email, profile.phone].filter(Boolean).map((value) => (
                <Box component="span" key={value} sx={{ color: 'text.secondary' }}>
                  , <bdi dir="ltr">{value}</bdi>
                </Box>
              ))}
            </Typography>
            {merge && (
              <Box sx={{ display: 'flex', flexWrap: 'wrap', columnGap: 1.5, alignItems: 'center' }}>
                <Typography variant="body2" color="textSecondary">
                  {t(merge.mergedBy ? 'duplicates.mergedBy' : 'duplicates.mergedOn', {
                    date: formatDate(merge.mergedAt, i18n.language),
                    name: merge.mergedBy,
                  })}
                </Typography>
                {merge.blocker === null && (
                  <Button size="small" onClick={() => setUndoing(merge)}>
                    {t('duplicates.undo')}
                  </Button>
                )}
                {merge.blocker === 'LATER_MERGE' && (
                  <Typography variant="body2" color="textSecondary">
                    {t('duplicates.undoLater')}
                  </Typography>
                )}
              </Box>
            )}
          </Box>
        );
      })}
      {undoing && (
        <UndoDialog applicationId={application.id} merge={undoing} onClose={() => setUndoing(null)} />
      )}
    </>
  );
}

function UndoDialog({ applicationId, merge, onClose }: { applicationId: string; merge: ProfileMerge; onClose: () => void }) {
  const { t } = useTranslation();
  const toast = useToast();
  const [differentPeople, setDifferentPeople] = useState(true);
  const [undoMerge, { isLoading, error }] = useUndoMergeMutation();

  async function submit() {
    const result = await undoMerge({ applicationId, mergeId: merge.id, differentPeople });
    if (result.data) {
      toast(
        result.data.keptAsChanged > 0
          ? t('duplicates.undoneKept', { count: result.data.keptAsChanged })
          : t('duplicates.undone'),
      );
      onClose();
    }
  }

  return (
    <FormDialog
      title={t('duplicates.undoTitle')}
      action={t('duplicates.undo')}
      loading={isLoading}
      error={error}
      onSubmit={() => void submit()}
      onClose={onClose}
    >
      <Typography variant="body2">{t('duplicates.undoText')}</Typography>
      <FormControlLabel
        control={<Checkbox checked={differentPeople} onChange={(e) => setDifferentPeople(e.target.checked)} />}
        label={t('duplicates.differentPeople')}
        sx={{ alignItems: 'flex-start', '& .MuiCheckbox-root': { pt: 0 } }}
      />
    </FormDialog>
  );
}
