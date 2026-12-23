import Box from '@mui/material/Box';
import Button from '@mui/material/Button';
import MuiLink from '@mui/material/Link';
import Typography from '@mui/material/Typography';
import { useState, type ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import { Link } from 'react-router';
import { useDismissDuplicateMutation, useMergeDuplicateMutation } from '../../api/api';
import { errorMessage } from '../../api/errors';
import type { ApplicationDetail, Candidate, DuplicateProfile, DuplicateReason } from '../../api/types';
import { formatDate } from '../../i18n/format';
import { ConfirmDialog } from '../../ui/ConfirmDialog';
import { Highlight } from '../../ui/Highlight';
import { useToast } from '../../ui/Toast';
import { ApplicationStatusChip } from './badges';

interface Props {
  application: ApplicationDetail;
  duplicates: DuplicateProfile[];
  onOpen: (applicationId: string) => void;
}

/**
 * Les profils qui ressemblent à celui affiché, comparés champ par champ. Ce qui les rapproche est
 * surligné ; la fusion reste la décision du recruteur.
 */
export function DuplicatesPanel({ application, duplicates, onOpen }: Props) {
  const { t, i18n } = useTranslation();
  const toast = useToast();
  const [merge, { isLoading: merging }] = useMergeDuplicateMutation();
  const [dismiss, { isLoading: dismissing }] = useDismissDuplicateMutation();
  const [confirming, setConfirming] = useState<DuplicateProfile | null>(null);

  const confirmMerge = async (other: DuplicateProfile) => {
    const result = await merge({ applicationId: application.id, candidateId: other.candidate.id });
    if (result.error) {
      toast(errorMessage(result.error, t));
      return;
    }
    toast(t('duplicates.merged'));
    // La candidature affichée a pu être fermée au profit de l'autre : on montre celle qui reste.
    if (result.data.applicationId !== application.id) onOpen(result.data.applicationId);
  };

  const notTheSame = async (other: DuplicateProfile) => {
    const result = await dismiss({ applicationId: application.id, candidateId: other.candidate.id });
    toast(result.error ? errorMessage(result.error, t) : t('duplicates.dismissed'));
  };

  return (
    <Box component="section" aria-labelledby="duplicates-title" sx={{ mt: 2, display: 'grid', gap: 1.5 }}>
      <Typography id="duplicates-title" variant="h3">
        {t('duplicates.title', { count: duplicates.length })}
      </Typography>
      {duplicates.map((other) => (
        <Box key={other.candidate.id} sx={{ border: 1, borderColor: 'warning.main', borderRadius: 1, p: 1.5 }}>
          <Comparison current={application.candidate} other={other.candidate} reasons={other.reasons} />
          <Typography variant="body2" sx={{ mt: 1.5 }}>
            {t('duplicates.common', {
              // Pas de liste « et » : un motif en contient déjà un (nom et ville).
              reasons: other.reasons.map((reason) => t(`duplicates.reasons.${reason}`)).join(t('duplicates.separator')),
            })}
          </Typography>
          {other.applications.map((submission) => (
            <Box key={submission.id} sx={{ display: 'flex', flexWrap: 'wrap', alignItems: 'center', gap: 1, mt: 0.75 }}>
              <MuiLink component={Link} to={`/offres/${submission.offerId}?candidature=${submission.id}`} variant="body2" dir="auto">
                {submission.offerTitle}
              </MuiLink>
              <ApplicationStatusChip status={submission.status} />
              <Typography variant="body2" color="text.secondary">
                {t(`applications.sources.${submission.source}`)}, {formatDate(submission.appliedAt, i18n.language)}
              </Typography>
            </Box>
          ))}
          <Box sx={{ display: 'flex', flexWrap: 'wrap', gap: 1, mt: 1.5 }}>
            <Button size="small" variant="contained" loading={merging} disabled={dismissing} onClick={() => setConfirming(other)}>
              {t('duplicates.merge')}
            </Button>
            <Button size="small" color="secondary" loading={dismissing} disabled={merging} onClick={() => void notTheSame(other)}>
              {t('duplicates.dismiss')}
            </Button>
          </Box>
        </Box>
      ))}
      {confirming && (
        <ConfirmDialog
          title={t('duplicates.confirmTitle')}
          text={t('duplicates.confirmText')}
          action={t('duplicates.merge')}
          onConfirm={() => void confirmMerge(confirming)}
          onClose={() => setConfirming(null)}
        />
      )}
    </Box>
  );
}

function Comparison({ current, other, reasons }: { current: Candidate; other: Candidate; reasons: DuplicateReason[] }) {
  const { t, i18n } = useTranslation();
  const sameName = reasons.includes('SAME_NAME_AND_CITY');
  const name = (c: Candidate) => <bdi>{`${c.firstName} ${c.lastName}`}</bdi>;
  // Une adresse trop longue passe à la ligne avant l'arobase plutôt qu'au milieu d'un mot.
  const email = (c: Candidate) => {
    const [local, domain] = c.email?.split('@') ?? [];
    return (
      c.email && (
        <bdi dir="ltr">
          {local}
          <wbr />@{domain}
        </bdi>
      )
    );
  };
  const rows: [string, (c: Candidate) => ReactNode, boolean][] = [
    [t('duplicates.fields.name'), name, sameName],
    [t('applications.panel.email'), email, false],
    [t('applications.panel.phone'), (c) => c.phone && <bdi dir="ltr">{c.phone}</bdi>, reasons.includes('SAME_PHONE')],
    [t('applications.panel.city'), (c) => c.city && <bdi>{c.city}</bdi>, sameName],
    [t('duplicates.fields.since'), (c) => formatDate(c.createdAt, i18n.language), false],
  ];
  if (reasons.includes('SAME_CV')) {
    rows.push([t('duplicates.fields.cv'), () => t('duplicates.sameFile'), true]);
  }

  const value = (content: ReactNode, matched: boolean) => (
    <Typography role="cell" variant="body2" component="div" sx={{ overflowWrap: 'anywhere', minWidth: 0 }}>
      {!content ? (
        <span aria-label={t('duplicates.empty')}>—</span>
      ) : matched ? (
        <Highlight>{content}</Highlight>
      ) : (
        content
      )}
    </Typography>
  );

  // Un tableau à trois colonnes ; sur un petit écran, l'intitulé passe au-dessus des deux valeurs.
  return (
    <Box
      role="table"
      aria-label={t('duplicates.comparison')}
      sx={{
        display: 'grid',
        gridTemplateColumns: { xs: 'repeat(2, minmax(0, 1fr))', sm: 'minmax(80px, max-content) repeat(2, minmax(0, 1fr))' },
        columnGap: 1.5,
        rowGap: 0.5,
      }}
    >
      <Box role="row" sx={{ display: 'contents' }}>
        <Box role="columnheader" sx={{ display: { xs: 'none', sm: 'block' } }} />
        <Typography role="columnheader" variant="subtitle2">
          {t('duplicates.thisProfile')}
        </Typography>
        <Typography role="columnheader" variant="subtitle2">
          {t('duplicates.otherProfile')}
        </Typography>
      </Box>
      {rows.map(([label, read, matched]) => (
        <Box role="row" key={label} sx={{ display: 'contents' }}>
          <Typography
            role="rowheader"
            variant="body2"
            color="text.secondary"
            sx={{ gridColumn: { xs: '1 / -1', sm: 'auto' }, mt: { xs: 0.5, sm: 0 } }}
          >
            {label}
          </Typography>
          {value(read(current), matched)}
          {value(read(other), matched)}
        </Box>
      ))}
    </Box>
  );
}
