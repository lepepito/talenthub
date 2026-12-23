import AddRounded from '@mui/icons-material/AddRounded';
import Alert from '@mui/material/Alert';
import Box from '@mui/material/Box';
import Button from '@mui/material/Button';
import LinearProgress from '@mui/material/LinearProgress';
import List from '@mui/material/List';
import ListItem from '@mui/material/ListItem';
import ListItemButton from '@mui/material/ListItemButton';
import Paper from '@mui/material/Paper';
import Typography from '@mui/material/Typography';
import { useTranslation } from 'react-i18next';
import { Link } from 'react-router';
import { useAssessmentsQuery } from '../../api/api';
import { errorMessage } from '../../api/errors';
import { comma } from '../../i18n/format';
import { languageName } from '../offers/labels';

/** Les tests de l'entreprise, prêts à être envoyés ou rattachés à une étape. */
export function AssessmentLibrary() {
  const { t, i18n } = useTranslation();
  const { data: assessments, error } = useAssessmentsQuery();

  if (error) return <Alert severity="error">{errorMessage(error, t)}</Alert>;
  if (!assessments) return <LinearProgress aria-label={t('common.loading')} />;

  return (
    <Box sx={{ display: 'grid', gap: 2, maxWidth: 760 }}>
      <Button component={Link} to="/modeles/tests/nouveau" variant="contained" startIcon={<AddRounded />} sx={{ justifySelf: 'start' }}>
        {t('assessments.new')}
      </Button>
      {assessments.length === 0 ? (
        <Typography color="textSecondary">{t('assessments.empty')}</Typography>
      ) : (
        <Paper variant="outlined">
          <List disablePadding aria-label={t('templates.kinds.tests')}>
            {assessments.map((assessment, index) => (
              <ListItem key={assessment.id} disablePadding>
                <ListItemButton
                  component={Link}
                  to={`/modeles/tests/${assessment.id}`}
                  divider={index < assessments.length - 1}
                  sx={{ display: 'block', py: 1.5 }}
                >
                  <Typography sx={{ fontWeight: 700 }}>
                    <bdi>{assessment.title}</bdi>
                  </Typography>
                  <Typography variant="body2" color="textSecondary">
                    {[
                      languageName(assessment.language, i18n.language),
                      t('assessments.questions', { count: assessment.questionCount }),
                      t('assessments.minutes', { count: assessment.durationMinutes }),
                      assessment.passScore !== null && t('assessments.passFrom', { score: assessment.passScore }),
                      t(assessment.automatic ? 'assessments.automatic' : 'assessments.manual'),
                    ]
                      .filter(Boolean)
                      .join(comma(i18n.language))}
                  </Typography>
                </ListItemButton>
              </ListItem>
            ))}
          </List>
        </Paper>
      )}
    </Box>
  );
}
