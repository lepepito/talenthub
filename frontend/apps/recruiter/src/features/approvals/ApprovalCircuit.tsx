import AddRounded from '@mui/icons-material/AddRounded';
import ArrowDownwardRounded from '@mui/icons-material/ArrowDownwardRounded';
import ArrowUpwardRounded from '@mui/icons-material/ArrowUpwardRounded';
import DeleteOutlineRounded from '@mui/icons-material/DeleteOutlineRounded';
import Alert from '@mui/material/Alert';
import Box from '@mui/material/Box';
import Button from '@mui/material/Button';
import IconButton from '@mui/material/IconButton';
import MenuItem from '@mui/material/MenuItem';
import TextField from '@mui/material/TextField';
import Typography from '@mui/material/Typography';
import { useState, type FormEvent } from 'react';
import { useTranslation } from 'react-i18next';
import { useApprovalRulesQuery, useSaveApprovalRulesMutation, useUsersQuery } from '../../api/api';
import { errorMessage } from '../../api/errors';
import type { ApprovalRule } from '../../api/types';
import { comma } from '../../i18n/format';
import { Section } from '../../ui/Section';
import { useToast } from '../../ui/Toast';

const MAX = 5;

interface Row {
  key: number;
  name: string;
  approverId: string;
}

const toRows = (rules: ApprovalRule[]): Row[] =>
  rules.map(({ name, approverId }, key) => ({ key, name, approverId }));

const toSteps = (rows: Row[]) => rows.map(({ name, approverId }) => ({ name: name.trim(), approverId }));

/** Les étapes qu'une offre franchit avant d'être publiée (A2), réglées par l'administrateur. */
export function ApprovalCircuit() {
  const { data: rules } = useApprovalRulesQuery();
  if (!rules) return null;
  // La clé suit le circuit enregistré : l'éditeur repart de lui après un enregistrement.
  return <CircuitEditor key={JSON.stringify(rules)} rules={rules} />;
}

function CircuitEditor({ rules }: { rules: ApprovalRule[] }) {
  const { t, i18n } = useTranslation();
  const toast = useToast();
  const { data: users = [] } = useUsersQuery();
  const [save, { isLoading, error }] = useSaveApprovalRulesMutation();
  const [rows, setRows] = useState(() => toRows(rules));
  const dirty = JSON.stringify(toSteps(rows)) !== JSON.stringify(toSteps(toRows(rules)));
  const complete = rows.every((row) => row.name.trim() && row.approverId);

  const patch = (key: number, changes: Partial<Row>) =>
    setRows((current) => current.map((row) => (row.key === key ? { ...row, ...changes } : row)));
  const move = (index: number, delta: number) =>
    setRows((current) => {
      const next = [...current];
      const [row] = next.splice(index, 1);
      next.splice(index + delta, 0, row!);
      return next;
    });
  const add = () =>
    setRows((current) => [
      ...current,
      {
        key: Math.max(-1, ...current.map((row) => row.key)) + 1,
        name: current.length === 0 ? t('approvals.firstStepName') : '',
        approverId: '',
      },
    ]);

  const submit = async (event: FormEvent) => {
    event.preventDefault();
    const result = await save(toSteps(rows));
    if (!result.error) toast(t('approvals.saved'));
  };

  return (
    <Section title={t('approvals.circuitTitle')} hint={t('approvals.circuitHint')}>
      <Box component="form" noValidate onSubmit={(e) => void submit(e)} sx={{ display: 'grid', gap: 1.5 }}>
        {Boolean(error) && <Alert severity="error">{errorMessage(error, t)}</Alert>}
        {rows.length === 0 && (
          <Typography variant="body2" color="textSecondary">
            {t('approvals.noStep')}
          </Typography>
        )}
        {rows.map((row, index) => {
          const current = rules.find((rule) => rule.approverId === row.approverId);
          const inactive = current && !current.approverActive;
          return (
            <Box key={row.key} sx={{ display: 'flex', flexWrap: 'wrap', alignItems: 'flex-start', gap: 1 }}>
              <Typography sx={{ width: 20, pt: 1, fontWeight: 700 }}>{index + 1}</Typography>
              <TextField
                label={t('approvals.stepName')}
                size="small"
                value={row.name}
                onChange={(e) => patch(row.key, { name: e.target.value })}
                sx={{ flex: '1 1 200px' }}
                slotProps={{ htmlInput: { maxLength: 80, dir: 'auto' } }}
              />
              <TextField
                select
                label={t('approvals.approver')}
                size="small"
                value={users.some((user) => user.id === row.approverId) ? row.approverId : ''}
                onChange={(e) => patch(row.key, { approverId: e.target.value })}
                error={inactive}
                helperText={inactive ? t('approvals.inactiveApprover') : undefined}
                sx={{ flex: '1 1 240px' }}
                // Fermé, le champ ne montre que le nom : le rôle sert à choisir.
                slotProps={{ select: { renderValue: (value) => users.find((user) => user.id === value)?.fullName } }}
              >
                {users
                  .filter((user) => user.active || user.id === row.approverId)
                  .map((user) => (
                    <MenuItem key={user.id} value={user.id}>
                      {user.fullName}
                      {comma(i18n.language)}
                      {t(`roles.${user.role}`)}
                    </MenuItem>
                  ))}
              </TextField>
              <Box sx={{ display: 'flex' }}>
                <IconButton disabled={index === 0} onClick={() => move(index, -1)} aria-label={t('approvals.moveUp')}>
                  <ArrowUpwardRounded fontSize="small" />
                </IconButton>
                <IconButton
                  disabled={index === rows.length - 1}
                  onClick={() => move(index, 1)}
                  aria-label={t('approvals.moveDown')}
                >
                  <ArrowDownwardRounded fontSize="small" />
                </IconButton>
                <IconButton
                  onClick={() => setRows((all) => all.filter((other) => other.key !== row.key))}
                  aria-label={t('approvals.removeStep')}
                >
                  <DeleteOutlineRounded fontSize="small" />
                </IconButton>
              </Box>
            </Box>
          );
        })}
        <Box sx={{ display: 'flex', flexWrap: 'wrap', gap: 1 }}>
          <Button startIcon={<AddRounded />} disabled={rows.length >= MAX} onClick={add}>
            {t('approvals.addStep')}
          </Button>
          <Button type="submit" variant="contained" loading={isLoading} disabled={!dirty || !complete}>
            {t('approvals.save')}
          </Button>
        </Box>
      </Box>
    </Section>
  );
}
