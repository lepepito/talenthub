import Box from '@mui/material/Box';
import Table from '@mui/material/Table';
import TableBody from '@mui/material/TableBody';
import TableCell from '@mui/material/TableCell';
import TableContainer from '@mui/material/TableContainer';
import TableHead from '@mui/material/TableHead';
import TableRow from '@mui/material/TableRow';
import Typography from '@mui/material/Typography';
import { useTranslation } from 'react-i18next';
import type { EvaluationSheet, EvaluationSummary, Recommendation, StageEvaluations } from '../../api/types';
import { formatNumber } from '../../i18n/format';
import { Highlight } from '../../ui/Highlight';
import { RECOMMENDATIONS, rows } from './rating';
import { ScoreDots } from './ScoreDots';

const tone = (value: Recommendation) => (value === 'YES' || value === 'STRONG_YES' ? 'success.main' : 'error.main');

/** Les avis côte à côte : critère par critère, puis l'avis global et les commentaires. */
export function Comparison({
  stage,
  sheets,
  summary,
  me,
}: {
  stage: StageEvaluations;
  sheets: EvaluationSheet[];
  summary: EvaluationSummary | null;
  me: string | undefined;
}) {
  const { t, i18n } = useTranslation();
  const author = (sheet: EvaluationSheet) => (sheet.evaluatorId === me ? t('evaluations.you') : (sheet.evaluatorName ?? ''));
  const commented = sheets.filter((s) => s.comment || s.ratings.some((r) => r.note));
  const first = { position: 'sticky', insetInlineStart: 0, bgcolor: 'background.paper', zIndex: 1, pl: 0 } as const;

  return (
    <Box sx={{ display: 'grid', gap: 1.5 }}>
      {summary && summary.average !== null && (
        <Box sx={{ display: 'flex', flexWrap: 'wrap', alignItems: 'baseline', columnGap: 2, rowGap: 0.5 }}>
          <Typography sx={{ fontWeight: 800, fontSize: '1.5rem' }}>
            <Highlight>{t('evaluations.outOf', { score: formatNumber(summary.average, i18n.language) })}</Highlight>
          </Typography>
          <Typography variant="body2" color="text.secondary">
            {t('evaluations.count', { count: summary.count })}
          </Typography>
          {RECOMMENDATIONS.filter((value) => summary.recommendations[value]).map((value) => (
            <Typography key={value} variant="body2" sx={{ color: tone(value), fontWeight: 600 }}>
              {t(`evaluations.recommendations.${value}`)} : {summary.recommendations[value]}
            </Typography>
          ))}
        </Box>
      )}

      <TableContainer>
        <Table size="small" sx={{ '& th, & td': { px: 1 } }}>
          <TableHead>
            <TableRow>
              <TableCell sx={first}>{t('evaluations.criterion')}</TableCell>
              {sheets.map((sheet) => (
                <TableCell key={sheet.evaluatorId} align="center">
                  <bdi>{author(sheet)}</bdi>
                </TableCell>
              ))}
            </TableRow>
          </TableHead>
          <TableBody>
            {rows(stage, sheets).map((row) => (
              <TableRow key={row.id}>
                <TableCell component="th" scope="row" sx={first}>
                  <bdi>{row.label}</bdi>
                </TableCell>
                {sheets.map((sheet) => (
                  <TableCell key={sheet.evaluatorId} align="center">
                    <ScoreDots score={sheet.ratings.find((r) => r.criterionId === row.id)?.score ?? null} />
                  </TableCell>
                ))}
              </TableRow>
            ))}
            <TableRow sx={{ '& th, & td': { fontWeight: 700 } }}>
              <TableCell component="th" scope="row" sx={first}>
                {t('evaluations.average')}
              </TableCell>
              {sheets.map((sheet) => (
                <TableCell key={sheet.evaluatorId} align="center">
                  {sheet.score === null ? '—' : formatNumber(sheet.score, i18n.language)}
                </TableCell>
              ))}
            </TableRow>
            <TableRow>
              <TableCell component="th" scope="row" sx={{ ...first, borderBottom: 0 }}>
                {t('evaluations.overall')}
              </TableCell>
              {sheets.map((sheet) => (
                <TableCell key={sheet.evaluatorId} align="center" sx={{ borderBottom: 0 }}>
                  {sheet.recommendation && (
                    <Typography variant="body2" sx={{ color: tone(sheet.recommendation), fontWeight: 700 }}>
                      {t(`evaluations.recommendations.${sheet.recommendation}`)}
                    </Typography>
                  )}
                </TableCell>
              ))}
            </TableRow>
          </TableBody>
        </Table>
      </TableContainer>

      {commented.length > 0 && (
        <Box sx={{ display: 'grid', gap: 1.5 }}>
          <Typography variant="h3">{t('evaluations.comments')}</Typography>
          {commented.map((sheet) => (
            <Box key={sheet.evaluatorId} sx={{ borderInlineStart: 3, borderColor: 'divider', ps: 1.5 }}>
              <Typography variant="subtitle2">
                <bdi>{author(sheet)}</bdi>
              </Typography>
              {sheet.comment && (
                <Typography variant="body2" dir="auto" sx={{ whiteSpace: 'pre-wrap', overflowWrap: 'anywhere' }}>
                  {sheet.comment}
                </Typography>
              )}
              {sheet.ratings
                .filter((r) => r.note)
                .map((r) => (
                  <Typography key={r.criterionId} variant="body2" color="text.secondary" dir="auto" sx={{ overflowWrap: 'anywhere' }}>
                    <bdi>{r.label}</bdi> : {r.note}
                  </Typography>
                ))}
            </Box>
          ))}
        </Box>
      )}
    </Box>
  );
}
