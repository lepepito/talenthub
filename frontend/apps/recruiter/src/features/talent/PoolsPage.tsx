import AddRounded from '@mui/icons-material/AddRounded';
import Alert from '@mui/material/Alert';
import Box from '@mui/material/Box';
import Button from '@mui/material/Button';
import LinearProgress from '@mui/material/LinearProgress';
import MuiLink from '@mui/material/Link';
import Paper from '@mui/material/Paper';
import Tab from '@mui/material/Tab';
import Tabs from '@mui/material/Tabs';
import TextField from '@mui/material/TextField';
import ToggleButton from '@mui/material/ToggleButton';
import ToggleButtonGroup from '@mui/material/ToggleButtonGroup';
import Typography from '@mui/material/Typography';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { Link, useNavigate } from 'react-router';
import { useCreatePoolMutation, usePoolsQuery, useRemindersQuery, useUpdatePoolMutation } from '../../api/api';
import { errorMessage } from '../../api/errors';
import type { Pool } from '../../api/types';
import { useAppSelector } from '../../app/store';
import { formatNumber } from '../../i18n/format';
import { FormDialog } from '../../ui/FormDialog';
import { PageHeader } from '../../ui/PageHeader';
import { NotFoundPage } from '../shell/NotFoundPage';
import { ReminderList } from './ReminderList';

/** Viviers de talents et relances à faire : deux onglets, chacun avec son adresse. */
export function PoolsPage() {
  return <Talent view="pools" />;
}

export function RemindersPage() {
  return <Talent view="reminders" />;
}

function Talent({ view }: { view: 'pools' | 'reminders' }) {
  const { t } = useTranslation();
  const role = useAppSelector((s) => s.auth.user?.role);
  const support = useAppSelector((s) => Boolean(s.auth.support));
  const [creating, setCreating] = useState(false);
  if (role === 'HIRING_MANAGER') return <NotFoundPage />;

  return (
    <>
      <PageHeader
        title={t('talent.title')}
        description={t('talent.intro')}
        actions={
          view === 'pools' &&
          !support && (
            <Button variant="contained" startIcon={<AddRounded />} onClick={() => setCreating(true)}>
              {t('talent.newPool')}
            </Button>
          )
        }
      />
      <Tabs value={view} aria-label={t('talent.title')} sx={{ borderBottom: 1, borderColor: 'divider', mb: 2.5 }}>
        <Tab value="pools" label={t('talent.pools')} component={Link} to="/viviers" />
        <Tab value="reminders" label={t('talent.reminders')} component={Link} to="/viviers/relances" />
      </Tabs>
      {view === 'pools' ? <PoolList /> : <Reminders />}
      {creating && <PoolDialog onClose={() => setCreating(false)} />}
    </>
  );
}

function PoolList() {
  const { t, i18n } = useTranslation();
  const { data: pools, error } = usePoolsQuery();
  if (error) return <Alert severity="error">{errorMessage(error, t)}</Alert>;
  if (!pools) return <LinearProgress aria-label={t('common.loading')} />;
  if (pools.length === 0) {
    return (
      <Paper variant="outlined" sx={{ p: 4, textAlign: 'center', maxWidth: 760 }}>
        <Typography color="textSecondary">{t('talent.noPool')}</Typography>
      </Paper>
    );
  }
  return (
    <Paper component="ul" variant="outlined" sx={{ listStyle: 'none', m: 0, p: 0, maxWidth: 760, overflow: 'hidden' }}>
      {pools.map((pool) => (
        <Box
          component="li"
          key={pool.id}
          sx={{ position: 'relative', display: 'flex', gap: 2, alignItems: 'center', px: 2.5, py: 2, borderTop: 1, borderColor: 'divider', '&:first-of-type': { borderTop: 0 }, '&:hover': { bgcolor: 'rgb(43 69 212 / 0.03)' } }}
        >
          <Box sx={{ flex: 1, minWidth: 0 }}>
            <Typography variant="h3" component="h2">
              <MuiLink component={Link} to={`/viviers/${pool.id}`} color="inherit" underline="none" sx={{ '&::after': { content: '""', position: 'absolute', inset: 0 } }}>
                <bdi>{pool.name}</bdi>
              </MuiLink>
            </Typography>
            {pool.description && (
              <Typography variant="body2" color="textSecondary" dir="auto">
                {pool.description}
              </Typography>
            )}
          </Box>
          <Typography variant="body2" color="textSecondary" sx={{ whiteSpace: 'nowrap' }}>
            {t('talent.members', { count: pool.members, n: formatNumber(pool.members, i18n.language) })}
          </Typography>
        </Box>
      ))}
    </Paper>
  );
}

/** Création ou modification d'un vivier ; après une création, on l'ouvre. */
export function PoolDialog({ pool, onClose }: { pool?: Pool; onClose: () => void }) {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const [create, creation] = useCreatePoolMutation();
  const [update, change] = useUpdatePoolMutation();
  const [name, setName] = useState(pool?.name ?? '');
  const [description, setDescription] = useState(pool?.description ?? '');

  const submit = async () => {
    if (pool) {
      const result = await update({ poolId: pool.id, name, description });
      if (!result.error) onClose();
      return;
    }
    const result = await create({ name, description });
    if (!result.data) return;
    onClose();
    void navigate(`/viviers/${result.data.id}`);
  };

  return (
    <FormDialog
      title={t(pool ? 'talent.editPool' : 'talent.newPool')}
      action={t(pool ? 'common.save' : 'talent.createPool')}
      loading={creation.isLoading || change.isLoading}
      error={creation.error ?? change.error}
      disabled={!name.trim()}
      onSubmit={() => void submit()}
      onClose={onClose}
    >
      <TextField
        label={t('talent.poolName')}
        value={name}
        onChange={(e) => setName(e.target.value)}
        autoFocus
        slotProps={{ htmlInput: { maxLength: 80 } }}
      />
      <TextField
        label={t('talent.poolDescription')}
        value={description}
        onChange={(e) => setDescription(e.target.value)}
        multiline
        minRows={2}
        slotProps={{ htmlInput: { maxLength: 500 } }}
      />
    </FormDialog>
  );
}

function Reminders() {
  const { t } = useTranslation();
  const support = useAppSelector((s) => Boolean(s.auth.support));
  const [mine, setMine] = useState(!support);
  const { currentData: reminders, error } = useRemindersQuery({ mine });

  return (
    <Box sx={{ maxWidth: 760 }}>
      {!support && (
        <ToggleButtonGroup exclusive size="small" value={mine ? 'mine' : 'all'} onChange={(_, value: string | null) => value && setMine(value === 'mine')} aria-label={t('talent.whose')} sx={{ mb: 2 }}>
          <ToggleButton value="mine">{t('talent.mine')}</ToggleButton>
          <ToggleButton value="all">{t('talent.everyone')}</ToggleButton>
        </ToggleButtonGroup>
      )}
      {error && <Alert severity="error">{errorMessage(error, t)}</Alert>}
      {!reminders ? (
        !error && <LinearProgress aria-label={t('common.loading')} />
      ) : reminders.length === 0 ? (
        <Typography color="textSecondary">{t('talent.noReminder')}</Typography>
      ) : (
        <ReminderList reminders={reminders} showCandidate readOnly={support} />
      )}
    </Box>
  );
}
