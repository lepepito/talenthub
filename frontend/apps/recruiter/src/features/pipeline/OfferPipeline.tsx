import Alert from '@mui/material/Alert';
import LinearProgress from '@mui/material/LinearProgress';
import Typography from '@mui/material/Typography';
import { useTranslation } from 'react-i18next';
import {
  usePipelineQuery,
  usePipelineTemplateQuery,
  useSavePipelineMutation,
  useSavePipelineTemplateMutation,
} from '../../api/api';
import { errorMessage } from '../../api/errors';
import type { Stage } from '../../api/types';
import { useToast } from '../../ui/Toast';
import { PipelineEditor } from './PipelineEditor';

// La clé repart des étapes enregistrées dès qu'elles changent.
const version = (stages: Stage[]) => stages.map((s) => `${s.id}:${s.name}:${s.emailTemplate}:${s.autoAdvance}:${s.kind}`).join('|');

export function OfferPipeline({ offerId, readOnly }: { offerId: string; readOnly: boolean }) {
  const { t } = useTranslation();
  const toast = useToast();
  const { data: stages, error: loadError } = usePipelineQuery(offerId);
  const [save, { isLoading, error }] = useSavePipelineMutation();

  if (loadError) return <Alert severity="error">{errorMessage(loadError, t)}</Alert>;
  if (!stages) return <LinearProgress aria-label={t('common.loading')} />;
  return (
    <>
      <Typography color="text.secondary" sx={{ mb: 2 }}>
        {t('pipeline.hint')}
      </Typography>
      <PipelineEditor
        key={version(stages)}
        stages={stages}
        readOnly={readOnly}
        saving={isLoading}
        error={error}
        onSave={(next) => void save({ offerId, stages: next }).then((r) => !r.error && toast(t('pipeline.saved')))}
      />
    </>
  );
}

/** Les étapes reprises par chaque nouvelle offre de l'entreprise. */
export function DefaultPipeline({ readOnly }: { readOnly: boolean }) {
  const { t } = useTranslation();
  const toast = useToast();
  const { data: stages } = usePipelineTemplateQuery();
  const [save, { isLoading, error }] = useSavePipelineTemplateMutation();

  if (!stages) return <LinearProgress aria-label={t('common.loading')} />;
  return (
    <PipelineEditor
      key={version(stages)}
      stages={stages}
      readOnly={readOnly}
      saving={isLoading}
      error={error}
      onSave={(next) => void save(next).then((r) => !r.error && toast(t('pipeline.saved')))}
    />
  );
}
