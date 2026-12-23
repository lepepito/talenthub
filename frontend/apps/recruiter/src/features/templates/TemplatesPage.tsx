import AddRounded from '@mui/icons-material/AddRounded';
import Alert from '@mui/material/Alert';
import Box from '@mui/material/Box';
import Button from '@mui/material/Button';
import Chip from '@mui/material/Chip';
import LinearProgress from '@mui/material/LinearProgress';
import List from '@mui/material/List';
import ListItem from '@mui/material/ListItem';
import ListItemButton from '@mui/material/ListItemButton';
import Paper from '@mui/material/Paper';
import Tab from '@mui/material/Tab';
import Tabs from '@mui/material/Tabs';
import TextField from '@mui/material/TextField';
import Typography from '@mui/material/Typography';
import { useState, type FormEvent } from 'react';
import { useTranslation } from 'react-i18next';
import { useSearchParams } from 'react-router';
import {
  useDeleteMessageTemplateMutation,
  useMessageTemplatesQuery,
  usePreviewMessageMutation,
  useSaveMessageTemplateMutation,
} from '../../api/api';
import { errorMessage } from '../../api/errors';
import type { Locale, MessageTemplate } from '../../api/types';
import { useAppSelector } from '../../app/store';
import { LANGUAGES } from '../../i18n';
import { ConfirmDialog } from '../../ui/ConfirmDialog';
import { PageHeader } from '../../ui/PageHeader';
import { useToast } from '../../ui/Toast';
import { INTERVIEW_VARIABLES, VARIABLES } from '../applications/MessageDialog';
import { LetterTemplates } from './LetterTemplates';
import { AssessmentLibrary } from '../assessments/AssessmentLibrary';

/** Modèle choisi ; `key` nul tant qu'un nouveau modèle n'est pas enregistré. */
interface Choice {
  key: string | null;
  locale: Locale;
}

/** Les modèles d'e-mails et de lettres d'offre, et les tests en ligne, sur la même page. */
export function TemplatesPage() {
  const { t } = useTranslation();
  const [params, setParams] = useSearchParams();
  const type = params.get('type');
  const kind = type === 'lettres' ? 'letters' : type === 'tests' ? 'tests' : 'emails';

  return (
    <>
      <Tabs
        value={kind}
        onChange={(_, value: string) =>
          setParams(value === 'letters' ? { type: 'lettres' } : value === 'tests' ? { type: 'tests' } : {}, { replace: true })
        }
        aria-label={t('templates.kinds.label')}
        sx={{ mb: 3, borderBottom: 1, borderColor: 'divider' }}
      >
        <Tab value="emails" label={t('templates.kinds.emails')} />
        <Tab value="letters" label={t('templates.kinds.letters')} />
        <Tab value="tests" label={t('templates.kinds.tests')} />
      </Tabs>
      {kind === 'tests' ? (
        <>
          <PageHeader title={t('templates.kinds.tests')} description={t('assessments.intro')} />
          <AssessmentLibrary />
        </>
      ) : kind === 'letters' ? (
        <>
          <PageHeader title={t('templates.lettersTitle')} description={t('letterTemplates.intro')} />
          <LetterTemplates />
        </>
      ) : (
        <EmailTemplates />
      )}
    </>
  );
}

function EmailTemplates() {
  const { t, i18n } = useTranslation();
  const isAdmin = useAppSelector((s) => s.auth.user?.role === 'COMPANY_ADMIN');
  const defaultLocale = useAppSelector((s) => s.auth.company?.defaultLocale ?? 'fr');
  const { data: templates, error } = useMessageTemplatesQuery();
  const [choice, setChoice] = useState<Choice>({ key: 'application-received', locale: defaultLocale });

  if (error) return <Alert severity="error">{errorMessage(error, t)}</Alert>;
  if (!templates) return <LinearProgress aria-label={t('common.loading')} />;

  // Une ligne par modèle, nommée dans la langue de l'interface quand elle existe.
  const keys = [...new Set(templates.map((item) => item.key))];
  const versions = (key: string) => templates.filter((item) => item.key === key);
  const current = templates.find((item) => item.key === choice.key && item.locale === choice.locale);

  return (
    <>
      <PageHeader
        title={t('templates.title')}
        description={t('templates.intro')}
        actions={
          isAdmin && (
            <Button variant="contained" startIcon={<AddRounded />} onClick={() => setChoice({ key: null, locale: defaultLocale })}>
              {t('templates.new')}
            </Button>
          )
        }
      />
      {!isAdmin && (
        <Alert severity="info" sx={{ mb: 2 }}>
          {t('templates.adminOnly')}
        </Alert>
      )}
      <Box sx={{ display: 'grid', gap: 3, gridTemplateColumns: { md: '260px minmax(0, 1fr)' }, alignItems: 'start' }}>
        <Paper variant="outlined">
          <List disablePadding aria-label={t('templates.title')}>
            {keys.map((key) => {
              const list = versions(key);
              const shown = list.find((item) => item.locale === i18n.language) ?? list[0]!;
              const state = !shown.system ? 'custom' : list.some((item) => item.customized) ? 'customized' : 'provided';
              return (
                <ListItem key={key} disablePadding>
                  <ListItemButton
                    selected={choice.key === key}
                    onClick={() => setChoice({ key, locale: choice.locale })}
                    sx={{ display: 'flex', gap: 1, justifyContent: 'space-between' }}
                  >
                    <Typography variant="body2" sx={{ fontWeight: choice.key === key ? 700 : 500 }}>
                      <bdi>{shown.name}</bdi>
                    </Typography>
                    {state !== 'provided' && <Chip size="small" variant="outlined" label={t(`templates.${state}`)} />}
                  </ListItemButton>
                </ListItem>
              );
            })}
          </List>
        </Paper>

        <Box>
          <Tabs
            value={choice.locale}
            onChange={(_, locale: Locale) => setChoice({ ...choice, locale })}
            aria-label={t('templates.language')}
            sx={{ mb: 2 }}
          >
            {LANGUAGES.map((language) => (
              <Tab key={language.code} value={language.code} label={language.label} />
            ))}
          </Tabs>
          <TemplateForm
            // Le formulaire repart du texte enregistré quand on change de modèle ou de langue.
            key={`${choice.key}/${choice.locale}/${current?.subject}/${current?.body}/${current?.name}`}
            choice={choice}
            template={current}
            fallbackName={templates.find((item) => item.key === choice.key)?.name ?? ''}
            readOnly={!isAdmin}
            onSaved={(key) => setChoice({ key, locale: choice.locale })}
            onDeleted={() => {
              const remaining = templates.filter((item) => item.key === choice.key && item.locale !== choice.locale);
              if (!remaining.length && choice.key?.startsWith('custom-')) {
                setChoice({ key: 'application-received', locale: choice.locale });
              }
            }}
          />
        </Box>
      </Box>
    </>
  );
}

interface FormProps {
  choice: Choice;
  template: MessageTemplate | undefined;
  fallbackName: string;
  readOnly: boolean;
  onSaved: (key: string) => void;
  onDeleted: () => void;
}

function TemplateForm({ choice, template, fallbackName, readOnly, onSaved, onDeleted }: FormProps) {
  const { t } = useTranslation();
  const toast = useToast();
  const [save, { isLoading: saving, error }] = useSaveMessageTemplateMutation();
  const [remove, { isLoading: removing }] = useDeleteMessageTemplateMutation();
  const [preview, { data: rendered, isLoading: rendering, error: previewError }] = usePreviewMessageMutation();
  const [name, setName] = useState(template?.name ?? fallbackName);
  const [subject, setSubject] = useState(template?.subject ?? '');
  const [body, setBody] = useState(template?.body ?? '');
  const [confirming, setConfirming] = useState(false);
  const written = { dir: choice.locale === 'ar' ? 'rtl' : 'ltr', lang: choice.locale };
  const complete = name.trim() && subject.trim() && body.trim();

  const submit = async (event: FormEvent) => {
    event.preventDefault();
    const result = await save({ key: choice.key, locale: choice.locale, name, subject, body });
    if (result.error) return;
    toast(t('templates.saved'));
    onSaved(result.data.key);
  };

  const drop = async () => {
    if (!choice.key) return;
    const result = await remove({ key: choice.key, locale: choice.locale });
    if (result.error) {
      toast(errorMessage(result.error, t));
      return;
    }
    toast(t(template?.system ? 'templates.restored' : 'templates.deleted'));
    onDeleted();
  };

  return (
    <Box component="form" onSubmit={(e: FormEvent) => void submit(e)} noValidate sx={{ display: 'grid', gap: 2 }}>
      {(error ?? previewError) !== undefined && <Alert severity="error">{errorMessage(error ?? previewError, t)}</Alert>}
      <TextField
        label={t('templates.name')}
        value={name}
        onChange={(e) => setName(e.target.value)}
        disabled={readOnly}
        slotProps={{ htmlInput: { maxLength: 120, dir: 'auto' } }}
      />
      <TextField
        label={t('templates.subject')}
        value={subject}
        onChange={(e) => setSubject(e.target.value)}
        disabled={readOnly}
        slotProps={{ htmlInput: { maxLength: 200, ...written } }}
      />
      <TextField
        label={t('templates.body')}
        value={body}
        onChange={(e) => setBody(e.target.value)}
        disabled={readOnly}
        multiline
        minRows={10}
        slotProps={{ htmlInput: { maxLength: 10000, ...written } }}
      />
      <Box>
        <Typography variant="body2" color="textSecondary">
          {t('templates.variables')}
        </Typography>
        <Box sx={{ display: 'flex', flexWrap: 'wrap', gap: 0.75, mt: 0.5 }} dir="ltr">
          {(choice.key?.startsWith('interview-') ? [...VARIABLES, ...INTERVIEW_VARIABLES] : VARIABLES).map((variable) => (
            <Chip key={variable} size="small" label={variable} />
          ))}
        </Box>
      </Box>
      <Box sx={{ display: 'flex', flexWrap: 'wrap', gap: 1 }}>
        {!readOnly && (
          <Button type="submit" variant="contained" loading={saving} disabled={!complete}>
            {t('common.save')}
          </Button>
        )}
        <Button
          variant="outlined"
          loading={rendering}
          disabled={!subject.trim() || !body.trim()}
          onClick={() => void preview({ subject, body })}
        >
          {t('templates.preview')}
        </Button>
        {!readOnly && template?.customized && (
          <Button
            color={template.system ? 'secondary' : 'error'}
            loading={removing}
            onClick={() => (template.system ? void drop() : setConfirming(true))}
            sx={{ marginInlineStart: 'auto' }}
          >
            {t(template.system ? 'templates.reset' : 'templates.delete')}
          </Button>
        )}
      </Box>
      {rendered && (
        <Paper variant="outlined" sx={{ p: 2 }}>
          <Typography variant="body2" color="textSecondary">
            {t('templates.previewHint')}
          </Typography>
          {rendered.unknownVariables.length > 0 && (
            <Alert severity="warning" sx={{ my: 1 }}>
              {t('templates.unknown', { list: rendered.unknownVariables.join(', ') })}
            </Alert>
          )}
          <Box {...written}>
            <Typography sx={{ fontWeight: 700, mt: 1 }}>{rendered.subject}</Typography>
            <Typography sx={{ whiteSpace: 'pre-wrap', overflowWrap: 'anywhere', mt: 1 }}>{rendered.body}</Typography>
          </Box>
        </Paper>
      )}
      {confirming && (
        <ConfirmDialog
          title={t('templates.delete')}
          text={t('templates.confirmDelete')}
          action={t('common.delete')}
          destructive
          onConfirm={() => void drop()}
          onClose={() => setConfirming(false)}
        />
      )}
    </Box>
  );
}
