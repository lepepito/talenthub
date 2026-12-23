import Box from '@mui/material/Box';
import Button from '@mui/material/Button';
import TableBody from '@mui/material/TableBody';
import TableCell from '@mui/material/TableCell';
import TableHead from '@mui/material/TableHead';
import TableRow from '@mui/material/TableRow';
import Tooltip from '@mui/material/Tooltip';
import Typography from '@mui/material/Typography';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { colors } from '../../app/theme';
import type { ActivityPoint, Dashboard } from '../../api/types';
import { formatMonth, formatNumber, formatShortDay, formatShortMonth } from '../../i18n/format';
import { niceMax } from './period';
import { Empty, Sheet } from './Tables';

const GUTTER = 32;

/** Deux histogrammes l'un sous l'autre : des volumes trop différents pour partager une échelle. */
export function ActivityChart({ points, bucket }: { points: ActivityPoint[]; bucket: Dashboard['bucket'] }) {
  const { t, i18n } = useTranslation();
  const [asTable, setAsTable] = useState(false);
  const language = i18n.language;
  const weekly = bucket === 'WEEK';
  const name = (start: string) =>
    weekly
      ? t('dashboard.activity.weekOf', { date: formatShortDay(start, language) })
      : formatMonth(start.slice(0, 7), language);
  const tick = (start: string) => (weekly ? formatShortDay(start, language) : formatShortMonth(start, language));
  const title = weekly ? t('dashboard.activity.titleWeek') : t('dashboard.activity.titleMonth');

  if (!points.some((p) => p.received || p.hired)) return <Empty text={t('dashboard.funnel.empty')} />;

  // Une étiquette sur quelques colonnes, pour qu'elles ne se chevauchent pas.
  const every = Math.max(1, Math.ceil(points.length / 6));

  return (
    <Box sx={{ display: 'grid', gap: 1.5 }}>
      <Box>
        <Button size="small" onClick={() => setAsTable((v) => !v)} sx={{ marginInlineStart: -0.5 }}>
          {asTable ? t('dashboard.activity.hideTable') : t('dashboard.activity.showTable')}
        </Button>
      </Box>
      {asTable ? (
        <Sheet label={title}>
          <TableHead>
            <TableRow>
              <TableCell>{t('dashboard.activity.date')}</TableCell>
              <TableCell align="right">{t('dashboard.activity.received')}</TableCell>
              <TableCell align="right">{t('dashboard.activity.hired')}</TableCell>
            </TableRow>
          </TableHead>
          <TableBody>
            {points.map((point) => (
              <TableRow key={point.start}>
                <TableCell component="th" scope="row">
                  {name(point.start)}
                </TableCell>
                <TableCell align="right">{formatNumber(point.received, language)}</TableCell>
                <TableCell align="right">{formatNumber(point.hired, language)}</TableCell>
              </TableRow>
            ))}
          </TableBody>
        </Sheet>
      ) : (
        <Box sx={{ bgcolor: 'background.paper', border: 1, borderColor: 'divider', borderRadius: 1, p: 2 }}>
          <Columns
            title={title}
            points={points}
            value={(p) => p.received}
            height={160}
            describe={(p) => t('dashboard.activity.receivedCount', { label: name(p.start), count: p.received })}
          />
          <Box sx={{ mt: 3 }}>
            <Columns
              title={t('dashboard.activity.hired')}
              points={points}
              value={(p) => p.hired}
              height={64}
              describe={(p) => t('dashboard.activity.hiredCount', { label: name(p.start), count: p.hired })}
            />
          </Box>
          <Box aria-hidden sx={{ display: 'flex', gap: '2px', marginInlineStart: `${GUTTER}px`, mt: 0.5, height: 20 }}>
            {points.map((point, index) => (
              <Box key={point.start} sx={{ flex: '1 1 0', minWidth: 0 }}>
                {index % every === 0 && index + every / 2 < points.length && (
                  <Typography variant="caption" color="textSecondary" sx={{ whiteSpace: 'nowrap' }}>
                    {tick(point.start)}
                  </Typography>
                )}
              </Box>
            ))}
          </Box>
        </Box>
      )}
    </Box>
  );
}

function Columns({
  title,
  points,
  value,
  height,
  describe,
}: {
  title: string;
  points: ActivityPoint[];
  value: (point: ActivityPoint) => number;
  height: number;
  describe: (point: ActivityPoint) => string;
}) {
  const { i18n } = useTranslation();
  const max = niceMax(Math.max(...points.map(value)));
  return (
    <Box>
      <Typography variant="body2" sx={{ fontWeight: 650, mb: 1.5 }}>
        {title}
      </Typography>
      <Box sx={{ position: 'relative', height, marginInlineStart: `${GUTTER}px` }}>
        {[1, 0.5, 0].map((share) => (
          <Box
            key={share}
            aria-hidden
            sx={{
              position: 'absolute',
              insetInline: 0,
              bottom: `${share * 100}%`,
              borderBottom: 1,
              borderColor: share ? 'divider' : colors.muted,
            }}
          >
            <Typography
              variant="caption"
              color="textSecondary"
              sx={{
                position: 'absolute',
                insetInlineStart: -GUTTER,
                bottom: '-0.75em',
                width: GUTTER - 8,
                textAlign: 'end',
              }}
            >
              {formatNumber(max * share, i18n.language)}
            </Typography>
          </Box>
        ))}
        <Box
          component="ul"
          sx={{ position: 'relative', display: 'flex', gap: '2px', height: '100%', m: 0, p: 0, listStyle: 'none' }}
        >
          {points.map((point) => (
            <Tooltip key={point.start} title={describe(point)} placement="top" disableInteractive>
              <Box
                component="li"
                tabIndex={0}
                aria-label={describe(point)}
                sx={{
                  flex: '1 1 0',
                  minWidth: 0,
                  display: 'flex',
                  alignItems: 'flex-end',
                  justifyContent: 'center',
                  '&:hover': { bgcolor: 'rgb(43 69 212 / 0.06)' },
                  '&:hover > span, &:focus-visible > span': { bgcolor: 'primary.dark' },
                }}
              >
                <Box
                  component="span"
                  sx={{
                    width: 'min(24px, 100%)',
                    height: `${(value(point) / max) * 100}%`,
                    minHeight: value(point) ? 2 : 0,
                    bgcolor: 'primary.main',
                    borderRadius: '4px 4px 0 0',
                  }}
                />
              </Box>
            </Tooltip>
          ))}
        </Box>
      </Box>
    </Box>
  );
}
