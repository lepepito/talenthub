import Alert from '@mui/material/Alert';
import Autocomplete from '@mui/material/Autocomplete';
import Box from '@mui/material/Box';
import Button from '@mui/material/Button';
import Dialog from '@mui/material/Dialog';
import DialogActions from '@mui/material/DialogActions';
import DialogContent from '@mui/material/DialogContent';
import DialogTitle from '@mui/material/DialogTitle';
import MenuItem from '@mui/material/MenuItem';
import TextField from '@mui/material/TextField';
import Typography from '@mui/material/Typography';
import { useId, useState } from 'react';
import { useTranslation } from 'react-i18next';
import {
  useAddPoolMembersMutation,
  useAddTagsMutation,
  useCreatePoolMutation,
  usePoolsQuery,
  useTagsQuery,
} from '../../api/api';
import type { AddToPoolResult } from '../../api/types';
import { FormDialog } from '../../ui/FormDialog';
import { useToast } from '../../ui/Toast';

interface Props {
  candidateIds: string[];
  onClose: () => void;
  onDone: () => void;
}

/** Ajoute les mêmes étiquettes à plusieurs candidats. */
export function TagDialog({ candidateIds, onClose, onDone }: Props) {
  const { t } = useTranslation();
  const toast = useToast();
  const { data: known = [] } = useTagsQuery();
  const [add, { isLoading, error }] = useAddTagsMutation();
  const [tags, setTags] = useState<string[]>([]);
  // Une étiquette tapée sans Entrée compte aussi.
  const [typing, setTyping] = useState('');
  const chosen = [...tags, typing].map((value) => value.trim()).filter(Boolean);

  const submit = async () => {
    const result = await add({ candidateIds, tags: chosen });
    if (result.error) return;
    toast(t('talent.tagged', { count: candidateIds.length }));
    onDone();
  };

  return (
    <FormDialog
      title={t('talent.tagTitle', { count: candidateIds.length })}
      action={t('talent.addTags')}
      loading={isLoading}
      error={error}
      disabled={chosen.length === 0}
      onSubmit={() => void submit()}
      onClose={onClose}
    >
      <Autocomplete
        multiple
        freeSolo
        options={known.map((k) => k.label).filter((label) => !tags.includes(label))}
        value={tags}
        inputValue={typing}
        onInputChange={(_, value) => setTyping(value)}
        onChange={(_, next) => {
          setTags(next as string[]);
          setTyping('');
        }}
        renderInput={(params) => <TextField {...params} autoFocus label={t('talent.tags')} />}
      />
    </FormDialog>
  );
}

const NEW = 'new';

/** Ajoute des candidats à un vivier ; ceux qui n'ont pas donné leur accord sont nommés. */
export function AddToPoolDialog({ candidateIds, onClose, onDone }: Props) {
  const { t } = useTranslation();
  const toast = useToast();
  const { data: pools } = usePoolsQuery();
  const [add, addition] = useAddPoolMembersMutation();
  const [create, creation] = useCreatePoolMutation();
  const [choice, setChoice] = useState('');
  const [name, setName] = useState('');
  const [result, setResult] = useState<AddToPoolResult | null>(null);
  const titleId = useId();
  const selected = choice || (pools && pools.length === 0 ? NEW : '');

  const submit = async () => {
    let poolId = selected;
    if (selected === NEW) {
      const created = await create({ name, description: '' });
      if (!created.data) return;
      poolId = created.data.id;
      setChoice(poolId);
    }
    const added = await add({ poolId, candidateIds });
    if (!added.data) return;
    if (added.data.withoutConsent.length > 0) {
      setResult(added.data);
      return;
    }
    toast(t('talent.addedToPool', { count: added.data.added + added.data.alreadyThere }));
    onDone();
  };

  if (result) {
    return (
      <Dialog open onClose={onDone} fullWidth maxWidth="xs" aria-labelledby={titleId}>
        <DialogTitle id={titleId}>{t('talent.partlyAdded', { count: result.added + result.alreadyThere })}</DialogTitle>
        <DialogContent>
          <Alert severity="info">{t('talent.leftOut', { count: result.withoutConsent.length })}</Alert>
          <Box component="ul" sx={{ mt: 1.5, mb: 1 }}>
            {result.withoutConsent.map((person) => (
              <li key={person}>
                <bdi>{person}</bdi>
              </li>
            ))}
          </Box>
          <Typography variant="body2" color="textSecondary">
            {t('talent.leftOutHint')}
          </Typography>
        </DialogContent>
        <DialogActions sx={{ px: 3, pb: 2.5 }}>
          <Button variant="contained" onClick={onDone}>
            {t('common.close')}
          </Button>
        </DialogActions>
      </Dialog>
    );
  }

  return (
    <FormDialog
      title={t('talent.poolTitle', { count: candidateIds.length })}
      action={t('talent.addToPool')}
      loading={addition.isLoading || creation.isLoading}
      error={creation.error ?? addition.error}
      disabled={!selected || (selected === NEW && !name.trim())}
      onSubmit={() => void submit()}
      onClose={onClose}
    >
      <TextField select label={t('talent.pool')} value={selected} onChange={(e) => setChoice(e.target.value)}>
        {(pools ?? []).map((pool) => (
          <MenuItem key={pool.id} value={pool.id}>
            <bdi>{pool.name}</bdi>
          </MenuItem>
        ))}
        <MenuItem value={NEW}>{t('talent.newPool')}</MenuItem>
      </TextField>
      {selected === NEW && (
        <TextField label={t('talent.poolName')} value={name} onChange={(e) => setName(e.target.value)} slotProps={{ htmlInput: { maxLength: 80 } }} />
      )}
    </FormDialog>
  );
}
