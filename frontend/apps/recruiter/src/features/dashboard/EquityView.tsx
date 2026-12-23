import WarningAmberRounded from '@mui/icons-material/WarningAmberRounded';
import Alert from '@mui/material/Alert';
import Box from '@mui/material/Box';
import Button from '@mui/material/Button';
import LinearProgress from '@mui/material/LinearProgress';
import TableBody from '@mui/material/TableBody';
import TableCell from '@mui/material/TableCell';
import TableHead from '@mui/material/TableHead';
import TableRow from '@mui/material/TableRow';
import Typography from '@mui/material/Typography';
import { useTranslation } from 'react-i18next';
import { Link as RouterLink } from 'react-router';
import { useEquityQuery } from '../../api/api';
import { errorMessage } from '../../api/errors';
import type { EquityDimension, EquityGroup } from '../../api/types';
import { LANGUAGES } from '../../i18n';
import { formatNumber, formatPercent } from '../../i18n/format';
import { Section } from '../../ui/Section';
import { Empty, Sheet } from './Tables';

/** Seuil indicatif des « quatre cinquièmes » : en dessous, l'écart mérite d'être regardé. */
const FOUR_FIFTHS = 0.8;

/** Tranches de score croissantes : une seule teinte, de clair à foncé. */
const BANDS = [
  { key: 'low', color: '#9AA6EC' },
  { key: 'medium', color: '#5E6FDD' },
  { key: 'high', color: '#1F33A8' },
] as const;

/** Répartition des scores par groupe, pour l'administrateur (C6). */
export function EquityView({ offerId }: { offerId?: string }) {
  const { t } = useTranslation();
  const { data, isFetching, error } = useEquityQuery(offerId ? { offerId } : {}, { refetchOnMountOrArgChange: true });

  if (error) return <Alert severity="error">{errorMessage(error, t)}</Alert>;
  if (!data) return <LinearProgress aria-label={t('common.loading')} />;
  // Sans réponse au questionnaire, le genre et l'âge n'ont rien à comparer.
  const dimensions = data.dimensions.filter((d) => data.declared > 0 || (d.key !== 'GENDER' && d.key !== 'AGE'));

  return (
    <Box sx={{ opacity: isFetching ? 0.6 : 1, transition: 'opacity 150ms' }}>
      <Typography color="textSecondary" sx={{ maxWidth: 720, mb: 2 }}>
        {t('equity.intro')}
      </Typography>
      {!data.questionnaireEnabled && (
        <Alert
          severity="info"
          sx={{ mb: 2 }}
          action={
            <Button component={RouterLink} to="/entreprise" color="inherit" size="small">
              {t('equity.enable')}
            </Button>
          }
        >
          {t('equity.disabled')}
        </Alert>
      )}
      {data.candidates === 0 ? (
        <Empty text={t('equity.empty')} />
      ) : (
        <>
          <Typography sx={{ mb: 1 }}>{t('equity.summary', { count: data.candidates, declared: data.declared })}</Typography>
          <Legend />
          <Typography variant="body2" color="textSecondary" sx={{ mb: 2 }}>
            {t('equity.rule')}
          </Typography>
          {dimensions.map((dimension) => (
            <DimensionSection key={dimension.key} dimension={dimension} minimum={data.minimumGroup} />
          ))}
        </>
      )}
    </Box>
  );
}

function Legend() {
  const { t } = useTranslation();
  return (
    <Box component="ul" sx={{ display: 'flex', flexWrap: 'wrap', gap: 2, listStyle: 'none', m: 0, mb: 1, p: 0 }}>
      {BANDS.map((band) => (
        <Box component="li" key={band.key} sx={{ display: 'flex', alignItems: 'center', gap: 0.75 }}>
          <Box aria-hidden sx={{ width: 12, height: 12, borderRadius: '3px', bgcolor: band.color }} />
          <Typography variant="body2">{t(`equity.bands.${band.key}`)}</Typography>
        </Box>
      ))}
    </Box>
  );
}

function DimensionSection({ dimension, minimum }: { dimension: EquityDimension; minimum: number }) {
  const { t, i18n } = useTranslation();
  const label = t(`equity.dimensions.${dimension.key}`);
  const number = (value: number) => formatNumber(value, i18n.language);

  const name = (value: string | null) => {
    if (value === null) return t(dimension.key === 'GENDER' || dimension.key === 'AGE' ? 'equity.noAnswer' : 'equity.unknown');
    if (dimension.key === 'GENDER' || dimension.key === 'AGE') return t(`equity.values.${value}`);
    if (dimension.key === 'LANGUAGE') return LANGUAGES.find((l) => l.code === value)?.label ?? value;
    if (dimension.key === 'SOURCE') return t(`applications.sources.${value}`);
    return value;
  };

  return (
    <Section title={label}>
      {dimension.groups.length === 0 ? (
        <Empty text={t('equity.tooSmall', { min: minimum })} />
      ) : (
        <Sheet label={label}>
          <TableHead>
            <TableRow>
              <TableCell>{t('equity.group')}</TableCell>
              <TableCell align="right">{t('equity.count')}</TableCell>
              <TableCell align="right">{t('equity.mean')}</TableCell>
              <TableCell sx={{ width: '22%', minWidth: 120 }}>{t('equity.distribution')}</TableCell>
              <TableCell align="right">{t('equity.high')}</TableCell>
              <TableCell align="right">{t('equity.interviewed')}</TableCell>
            </TableRow>
          </TableHead>
          <TableBody>
            {dimension.groups.map((group) => (
              <TableRow key={group.value ?? ''}>
                <TableCell component="th" scope="row" sx={{ whiteSpace: 'nowrap' }}>
                  <bdi>{name(group.value)}</bdi>
                </TableCell>
                <TableCell align="right">{number(group.count)}</TableCell>
                <TableCell align="right">
                  {number(group.meanScore)}
                  <Typography variant="body2" color="textSecondary" sx={{ whiteSpace: 'nowrap' }}>
                    {t('equity.median', { value: number(group.medianScore) })}
                  </Typography>
                </TableCell>
                <TableCell>
                  <Bands group={group} />
                </TableCell>
                <TableCell align="right">
                  <Share part={group.high} total={group.count} ratio={group.highRatio} />
                </TableCell>
                <TableCell align="right">
                  <Share part={group.interviewed} total={group.count} ratio={group.interviewRatio} />
                </TableCell>
              </TableRow>
            ))}
          </TableBody>
        </Sheet>
      )}
      {dimension.hidden > 0 && dimension.groups.length > 0 && (
        <Typography variant="body2" color="textSecondary">
          {t('equity.hidden', { count: dimension.hidden, min: minimum })}
        </Typography>
      )}
    </Section>
  );
}

/** Une barre découpée selon les tranches ; les effectifs sont lus par les lecteurs d'écran et au survol. */
function Bands({ group }: { group: EquityGroup }) {
  const { t } = useTranslation();
  const parts = BANDS.map((band) => ({ ...band, count: group[band.key] })).filter((part) => part.count > 0);
  const describe = (part: (typeof parts)[number]) => `${t(`equity.bands.${part.key}`)} : ${part.count}`;
  return (
    <Box role="img" aria-label={parts.map(describe).join(', ')} sx={{ display: 'flex', gap: '2px', height: 12 }}>
      {parts.map((part) => (
        <Box
          key={part.key}
          title={describe(part)}
          sx={{ flex: part.count, bgcolor: part.color, '&:last-of-type': { borderStartEndRadius: 4, borderEndEndRadius: 4 } }}
        />
      ))}
    </Box>
  );
}

function Share({ part, total, ratio }: { part: number; total: number; ratio: number | null }) {
  const { t, i18n } = useTranslation();
  return (
    <>
      <Box component="span" sx={{ whiteSpace: 'nowrap' }}>{formatPercent(total ? part / total : 0, i18n.language)}</Box>
      {ratio !== null && ratio < FOUR_FIFTHS && (
        <Typography
          variant="body2"
          color="warning"
          sx={{ display: 'flex', justifyContent: 'flex-end', alignItems: 'center', gap: 0.5, whiteSpace: 'nowrap' }}
        >
          <WarningAmberRounded fontSize="inherit" />
          <span>{t('equity.ofBest', { percent: formatPercent(ratio, i18n.language) })}</span>
        </Typography>
      )}
    </>
  );
}
