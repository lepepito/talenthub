import AddRounded from '@mui/icons-material/AddRounded';
import Alert from '@mui/material/Alert';
import Box from '@mui/material/Box';
import Button from '@mui/material/Button';
import Chip from '@mui/material/Chip';
import LinearProgress from '@mui/material/LinearProgress';
import List from '@mui/material/List';
import ListItem from '@mui/material/ListItem';
import ListItemButton from '@mui/material/ListItemButton';
import MenuItem from '@mui/material/MenuItem';
import Paper from '@mui/material/Paper';
import TextField from '@mui/material/TextField';
import Typography from '@mui/material/Typography';
import { useState, type FormEvent } from 'react';
import { useTranslation } from 'react-i18next';
import {
  useDeleteLetterTemplateMutation,
  useLetterTemplatesQuery,
  useSaveLetterTemplateMutation,
} from '../../api/api';
import { errorMessage } from '../../api/errors';
import type { LetterTemplate, Locale } from '../../api/types';
import { useAppSelector } from '../../app/store';
import { LANGUAGES } from '../../i18n';
import { ConfirmDialog } from '../../ui/ConfirmDialog';
import { useToast } from '../../ui/Toast';

/** Les variables que le serveur sait remplir dans une lettre. */
const VARIABLES = [
  'candidate.firstName', 'candidate.lastName', 'offer.title', 'company.name', 'contract', 'startDate', 'salary',
  'trialPeriod', 'location', 'respondBy', 'signatory.name', 'signatory.role', 'today',
].map((name) => `{{${name}}}`);

type Selection = { key: string; seed?: { locale: Locale; body: string } };

const keyOf = (item: LetterTemplate) => item.id ?? `built-in-${item.locale}`;

export function LetterTemplates() {
  const { t } = useTranslation();
  const defaultLocale = useAppSelector((s) => s.auth.company?.defaultLocale ?? 'fr') as Locale;
  const { data: templates, error } = useLetterTemplatesQuery();
  const [selection, setSelection] = useState<Selection>({ key: `built-in-${defaultLocale}` });

  if (error) return <Alert severity="error">{errorMessage(error, t)}</Alert>;
  if (!templates) return <LinearProgress aria-label={t('common.loading')} />;

  const current = templates.find((item) => keyOf(item) === selection.key);
  const create = (seed: Selection['seed']) => setSelection({ key: 'new', seed });

  return (
    <Box sx={{ display: 'grid', gap: 3, gridTemplateColumns: { md: '260px minmax(0, 1fr)' }, alignItems: 'start' }}>
      <Box sx={{ display: 'grid', gap: 1.5 }}>
        <Button
          variant="contained"
          startIcon={<AddRounded />}
          onClick={() => create({ locale: defaultLocale, body: '' })}
          sx={{ justifySelf: 'start' }}
        >
          {t('letterTemplates.new')}
        </Button>
        <Paper variant="outlined">
          <List disablePadding aria-label={t('templates.kinds.letters')}>
            {templates.map((item) => (
              <ListItem key={keyOf(item)} disablePadding>
                <ListItemButton
                  selected={selection.key === keyOf(item)}
                  onClick={() => setSelection({ key: keyOf(item) })}
                  sx={{ display: 'flex', gap: 1, justifyContent: 'space-between' }}
                >
                  <Box>
                    <Typography variant="body2" sx={{ fontWeight: selection.key === keyOf(item) ? 700 : 500 }}>
                      <bdi>{item.name}</bdi>
                    </Typography>
                    <Typography variant="body2" color="textSecondary">
                      <bdi>{LANGUAGES.find((language) => language.code === item.locale)?.label}</bdi>
                    </Typography>
                  </Box>
                  {item.id === null && <Chip size="small" variant="outlined" label={t('letterTemplates.builtIn')} />}
                </ListItemButton>
              </ListItem>
            ))}
          </List>
        </Paper>
      </Box>
      <Editor
        // Le formulaire repart du texte enregistré quand on change de modèle.
        key={`${selection.key}/${current?.name}/${current?.body}/${selection.seed?.body.length}`}
        template={current}
        seed={selection.seed}
        onCopy={() => current && create({ locale: current.locale, body: current.body })}
        onSaved={(id) => setSelection({ key: id })}
        onDeleted={() => setSelection({ key: `built-in-${defaultLocale}` })}
      />
    </Box>
  );
}

function Editor({
  template,
  seed,
  onCopy,
  onSaved,
  onDeleted,
}: {
  template: LetterTemplate | undefined;
  seed: Selection['seed'];
  onCopy: () => void;
  onSaved: (id: string) => void;
  onDeleted: () => void;
}) {
  const { t } = useTranslation();
  const toast = useToast();
  const [save, { isLoading: saving, error }] = useSaveLetterTemplateMutation();
  const [remove] = useDeleteLetterTemplateMutation();
  const [name, setName] = useState(template?.name ?? '');
  const [locale, setLocale] = useState<Locale>(template?.locale ?? seed?.locale ?? 'fr');
  const [body, setBody] = useState(template?.body ?? seed?.body ?? '');
  const [confirming, setConfirming] = useState(false);
  const builtIn = template !== undefined && template.id === null;
  const written = { dir: locale === 'ar' ? 'rtl' : 'ltr', lang: locale };

  const submit = async (event: FormEvent) => {
    event.preventDefault();
    const result = await save({ id: template?.id ?? null, name, locale, body });
    if (result.error) return;
    toast(t('letterTemplates.saved'));
    onSaved(result.data.id!);
  };

  const drop = async () => {
    const result = await remove(template!.id!);
    if (result.error) {
      toast(errorMessage(result.error, t));
      return;
    }
    toast(t('letterTemplates.deleted'));
    onDeleted();
  };

  return (
    <Box component="form" onSubmit={(e: FormEvent) => void submit(e)} noValidate sx={{ display: 'grid', gap: 2 }}>
      {error !== undefined && <Alert severity="error">{errorMessage(error, t)}</Alert>}
      {builtIn && (
        <Alert
          severity="info"
          action={
            <Button color="inherit" size="small" onClick={onCopy}>
              {t('letterTemplates.copy')}
            </Button>
          }
        >
          {t('letterTemplates.builtInHint')}
        </Alert>
      )}
      <Box sx={{ display: 'grid', gap: 2, gridTemplateColumns: { sm: 'minmax(0, 1fr) 180px' } }}>
        <TextField
          label={t('letterTemplates.name')}
          value={name}
          onChange={(e) => setName(e.target.value)}
          disabled={builtIn}
          slotProps={{ htmlInput: { maxLength: 120, dir: 'auto' } }}
        />
        <TextField
          select
          label={t('letterTemplates.language')}
          value={locale}
          onChange={(e) => setLocale(e.target.value as Locale)}
          disabled={builtIn}
        >
          {LANGUAGES.map((language) => (
            <MenuItem key={language.code} value={language.code}>
              {language.label}
            </MenuItem>
          ))}
        </TextField>
      </Box>
      <TextField
        label={t('letterTemplates.body')}
        value={body}
        onChange={(e) => setBody(e.target.value)}
        disabled={builtIn}
        multiline
        minRows={16}
        helperText={t('hiring.letter.syntax')}
        slotProps={{ htmlInput: { maxLength: 20000, ...written } }}
      />
      {!builtIn && (
        <Box>
          <Typography variant="body2" color="textSecondary">
            {t('letterTemplates.variables')}
          </Typography>
          <Box sx={{ display: 'flex', flexWrap: 'wrap', gap: 0.75, mt: 0.5 }} dir="ltr">
            {VARIABLES.map((variable) => (
              <Chip key={variable} size="small" label={variable} />
            ))}
          </Box>
        </Box>
      )}
      {!builtIn && (
        <Box sx={{ display: 'flex', flexWrap: 'wrap', gap: 1 }}>
          <Button type="submit" variant="contained" loading={saving} disabled={!name.trim() || !body.trim()}>
            {t('common.save')}
          </Button>
          {template?.id && (
            <Button color="error" onClick={() => setConfirming(true)} sx={{ marginInlineStart: 'auto' }}>
              {t('common.delete')}
            </Button>
          )}
        </Box>
      )}
      {confirming && (
        <ConfirmDialog
          title={t('letterTemplates.deleteTitle')}
          text={t('letterTemplates.deleteText')}
          action={t('common.delete')}
          destructive
          onConfirm={() => void drop()}
          onClose={() => setConfirming(false)}
        />
      )}
    </Box>
  );
}
