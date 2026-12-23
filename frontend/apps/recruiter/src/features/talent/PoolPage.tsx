import DeleteOutlineRounded from '@mui/icons-material/DeleteOutlineRounded';
import EditOutlined from '@mui/icons-material/EditOutlined';
import Alert from '@mui/material/Alert';
import Box from '@mui/material/Box';
import Button from '@mui/material/Button';
import Chip from '@mui/material/Chip';
import IconButton from '@mui/material/IconButton';
import LinearProgress from '@mui/material/LinearProgress';
import MuiLink from '@mui/material/Link';
import Pagination from '@mui/material/Pagination';
import Paper from '@mui/material/Paper';
import Typography from '@mui/material/Typography';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { Link, useNavigate, useParams } from 'react-router';
import { useDeletePoolMutation, usePoolMembersQuery, usePoolQuery, useRemovePoolMemberMutation } from '../../api/api';
import { errorMessage } from '../../api/errors';
import type { PoolMember } from '../../api/types';
import { useAppSelector } from '../../app/store';
import { formatDate } from '../../i18n/format';
import { BackLink } from '../../ui/BackLink';
import { ConfirmDialog } from '../../ui/ConfirmDialog';
import { PageHeader } from '../../ui/PageHeader';
import { useToast } from '../../ui/Toast';
import { NotFoundPage } from '../shell/NotFoundPage';
import { PoolDialog } from './PoolsPage';

export function PoolPage() {
  const role = useAppSelector((s) => s.auth.user?.role);
  const { id = '' } = useParams();
  return role === 'HIRING_MANAGER' ? <NotFoundPage /> : <Pool key={id} id={id} />;
}

function Pool({ id }: { id: string }) {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const toast = useToast();
  const support = useAppSelector((s) => Boolean(s.auth.support));
  const { data: pool, error } = usePoolQuery(id);
  const [page, setPage] = useState(0);
  const { currentData: members } = usePoolMembersQuery({ poolId: id, page });
  const [remove] = useDeletePoolMutation();
  const [dialog, setDialog] = useState<'edit' | 'delete' | null>(null);

  if (error) return <Alert severity="error">{errorMessage(error, t)}</Alert>;
  if (!pool) return <LinearProgress aria-label={t('common.loading')} />;

  return (
    <>
      <BackLink to="/viviers" label={t('talent.back')} />
      <PageHeader
        title={pool.name}
        description={pool.description ?? undefined}
        actions={
          !support && (
            <Box sx={{ display: 'flex', gap: 1 }}>
              <Button variant="outlined" startIcon={<EditOutlined />} onClick={() => setDialog('edit')}>
                {t('talent.edit')}
              </Button>
              <Button color="error" startIcon={<DeleteOutlineRounded />} onClick={() => setDialog('delete')}>
                {t('talent.deletePool')}
              </Button>
            </Box>
          )
        }
      />
      {!members ? (
        <LinearProgress aria-label={t('common.loading')} />
      ) : members.totalElements === 0 ? (
        <Paper variant="outlined" sx={{ p: 4, textAlign: 'center', maxWidth: 760 }}>
          <Typography color="textSecondary">{t('talent.emptyPool')}</Typography>
          <Button component={Link} to="/candidats" sx={{ mt: 1 }}>
            {t('talent.searchCandidates')}
          </Button>
        </Paper>
      ) : (
        <Paper component="ul" variant="outlined" sx={{ listStyle: 'none', m: 0, p: 0, maxWidth: 900, overflow: 'hidden' }}>
          {members.items.map((member) => (
            <Member key={member.candidateId} poolId={id} member={member} readOnly={support} />
          ))}
        </Paper>
      )}
      {members && members.totalPages > 1 && (
        <Pagination sx={{ mt: 2 }} count={members.totalPages} page={page + 1} onChange={(_, next) => setPage(next - 1)} />
      )}
      {dialog === 'edit' && <PoolDialog pool={pool} onClose={() => setDialog(null)} />}
      {dialog === 'delete' && (
        <ConfirmDialog
          title={t('talent.deletePoolTitle', { name: pool.name })}
          text={t('talent.deletePoolText')}
          action={t('talent.deletePool')}
          destructive
          onClose={() => setDialog(null)}
          onConfirm={() =>
            void remove(id).then((result) => {
              if (result.error) toast(errorMessage(result.error, t));
              else void navigate('/viviers');
            })
          }
        />
      )}
    </>
  );
}

function Member({ poolId, member, readOnly }: { poolId: string; member: PoolMember; readOnly: boolean }) {
  const { t, i18n } = useTranslation();
  const toast = useToast();
  const [remove] = useRemovePoolMemberMutation();
  const facts = [
    member.city,
    member.offerTitle && member.lastAppliedAt
      ? t('search.appliedFor', { offer: member.offerTitle, date: formatDate(member.lastAppliedAt, i18n.language) })
      : null,
  ].filter(Boolean);

  return (
    <Box component="li" sx={{ display: 'flex', alignItems: 'flex-start', gap: 2, px: 2.5, py: 1.75, borderTop: 1, borderColor: 'divider', '&:first-of-type': { borderTop: 0 } }}>
      <Box sx={{ flex: 1, minWidth: 0, display: 'grid', gap: 0.5 }}>
        <Typography variant="subtitle2">
          {member.applicationId && member.offerId ? (
            <MuiLink component={Link} to={`/offres/${member.offerId}?candidature=${member.applicationId}`} color="inherit">
              <bdi>{member.name}</bdi>
            </MuiLink>
          ) : (
            <bdi>{member.name}</bdi>
          )}
        </Typography>
        {facts.map((fact) => (
          <Typography key={fact} variant="body2" color="textSecondary">
            <bdi>{fact}</bdi>
          </Typography>
        ))}
        {member.tags.length > 0 && (
          <Box sx={{ display: 'flex', flexWrap: 'wrap', gap: 0.75 }}>
            {member.tags.map((tag) => (
              <Chip key={tag} size="small" variant="outlined" label={<bdi>{tag}</bdi>} />
            ))}
          </Box>
        )}
        <Typography variant="body2" color="textSecondary">
          {member.addedByName
            ? t('talent.addedBy', { name: member.addedByName, date: formatDate(member.addedAt, i18n.language) })
            : t('talent.addedOn', { date: formatDate(member.addedAt, i18n.language) })}
        </Typography>
      </Box>
      {!readOnly && (
        <IconButton
          aria-label={t('talent.removeMember', { name: member.name })}
          onClick={() =>
            void remove({ poolId, candidateId: member.candidateId }).then((result) => {
              toast(result.error ? errorMessage(result.error, t) : t('talent.memberRemoved'));
            })
          }
        >
          <DeleteOutlineRounded />
        </IconButton>
      )}
    </Box>
  );
}
