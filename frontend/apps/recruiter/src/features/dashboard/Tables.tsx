import Box from '@mui/material/Box';
import Chip from '@mui/material/Chip';
import Paper from '@mui/material/Paper';
import Table from '@mui/material/Table';
import TableBody from '@mui/material/TableBody';
import TableCell from '@mui/material/TableCell';
import TableContainer from '@mui/material/TableContainer';
import TableHead from '@mui/material/TableHead';
import TableRow from '@mui/material/TableRow';
import Typography from '@mui/material/Typography';
import type { ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import type { FunnelStep, RecruiterLoad, SourceRow, StageDelay } from '../../api/types';
import { formatMoney, formatNumber, formatPercent } from '../../i18n/format';
import { InlineBar } from './InlineBar';
import { percent } from './period';

export function Sheet({ children, label }: { children: ReactNode; label: string }) {
  return (
    <TableContainer component={Paper} variant="outlined">
      <Table size="small" aria-label={label} sx={{ '& th, & td': { px: { xs: 1, sm: 2 } } }}>
        {children}
      </Table>
    </TableContainer>
  );
}

export function Empty({ text }: { text: string }) {
  return <Typography color="textSecondary">{text}</Typography>;
}

/** Une valeur et sa barre, alignées d'une ligne à l'autre. */
function Measured({ value, share, width = 40 }: { value: string; share: number; width?: number }) {
  return (
    <Box sx={{ display: 'flex', alignItems: 'center', gap: { xs: 1, sm: 1.5 }, minWidth: { xs: 96, sm: 140 } }}>
      <Box component="span" sx={{ width, flexShrink: 0, textAlign: 'end', fontWeight: 650 }}>
        {value}
      </Box>
      <InlineBar share={share} />
    </Box>
  );
}

export function Funnel({ steps }: { steps: FunnelStep[] }) {
  const { t, i18n } = useTranslation();
  const max = steps[0]?.count ?? 0;
  if (!max) return <Empty text={t('dashboard.funnel.empty')} />;
  return (
    <Sheet label={t('dashboard.funnel.title')}>
      <TableHead>
        <TableRow>
          <TableCell>{t('dashboard.stages.stage')}</TableCell>
          <TableCell sx={{ width: '60%' }}>{t('dashboard.funnel.count')}</TableCell>
          <TableCell align="right">{t('dashboard.funnel.rate')}</TableCell>
        </TableRow>
      </TableHead>
      <TableBody>
        {steps.map((step, index) => {
          const rate = index ? percent(step.count, steps[index - 1]!.count) : null;
          return (
            <TableRow key={step.key}>
              <TableCell component="th" scope="row">
                <bdi>{step.name ?? t(`dashboard.phases.${step.key}`)}</bdi>
              </TableCell>
              <TableCell>
                <Measured value={formatNumber(step.count, i18n.language)} share={step.count / max} />
              </TableCell>
              <TableCell align="right" sx={{ color: 'text.secondary', whiteSpace: 'nowrap' }}>
                {rate == null ? '' : formatPercent(rate / 100, i18n.language)}
              </TableCell>
            </TableRow>
          );
        })}
      </TableBody>
    </Sheet>
  );
}

export function StageTable({ stages }: { stages: StageDelay[] }) {
  const { t, i18n } = useTranslation();
  const days = (value: number | null) =>
    value == null ? '—' : t('dashboard.daysShort', { value: formatNumber(value, i18n.language) });
  if (!stages.some((s) => s.completed || s.waiting)) return <Empty text={t('dashboard.stages.empty')} />;
  const measured = stages.filter((s) => s.averageDays != null);
  const [first, second] = [...measured].sort((a, b) => b.averageDays! - a.averageDays!);
  const max = first?.averageDays ?? 0;
  // Signalée seulement quand elle se détache nettement des autres.
  const slowest = first && second && first.averageDays! - second.averageDays! >= 0.5 ? first : undefined;
  return (
    <Sheet label={t('dashboard.stages.title')}>
      <TableHead>
        <TableRow>
          <TableCell>{t('dashboard.stages.stage')}</TableCell>
          <TableCell sx={{ width: '35%' }}>{t('dashboard.stages.average')}</TableCell>
          <TableCell align="right">{t('dashboard.stages.median')}</TableCell>
          <TableCell align="right">{t('dashboard.stages.completed')}</TableCell>
          <TableCell align="right">{t('dashboard.stages.waiting')}</TableCell>
          <TableCell align="right">{t('dashboard.stages.since')}</TableCell>
        </TableRow>
      </TableHead>
      <TableBody>
        {stages.map((stage) => (
          <TableRow key={stage.key}>
            <TableCell component="th" scope="row">
              {/* Toutes offres confondues, les mêmes mots que le parcours ci-dessus. */}
              <bdi>
                {stage.name ??
                  t(stage.kind === 'PHONE' ? 'dashboard.phases.SCREENED' : `pipeline.kinds.${stage.kind}`)}
              </bdi>
              {stage === slowest && (
                <Chip
                  size="small"
                  variant="outlined"
                  color="warning"
                  label={t('dashboard.stages.slowest')}
                  sx={{ marginInlineStart: 1 }}
                />
              )}
            </TableCell>
            <TableCell>
              <Measured value={days(stage.averageDays)} share={max ? (stage.averageDays ?? 0) / max : 0} width={56} />
            </TableCell>
            <TableCell align="right" sx={{ whiteSpace: 'nowrap' }}>
              {days(stage.medianDays)}
            </TableCell>
            <TableCell align="right">{formatNumber(stage.completed, i18n.language)}</TableCell>
            <TableCell align="right">{formatNumber(stage.waiting, i18n.language)}</TableCell>
            <TableCell align="right" sx={{ whiteSpace: 'nowrap' }}>
              {days(stage.waitingDays)}
            </TableCell>
          </TableRow>
        ))}
      </TableBody>
    </Sheet>
  );
}

export function SourceTable({ sources, costs }: { sources: SourceRow[]; costs: boolean }) {
  const { t, i18n } = useTranslation();
  const number = (value: number) => formatNumber(value, i18n.language);
  const money = (value: number | null) => (value == null ? '—' : formatMoney(value, 'MAD', i18n.language));
  if (!sources.length) return <Empty text={t('dashboard.sources.empty')} />;
  const max = Math.max(1, ...sources.map((s) => s.applications));
  return (
    <Sheet label={t('dashboard.sources.title')}>
      <TableHead>
        <TableRow>
          <TableCell>{t('dashboard.sources.source')}</TableCell>
          <TableCell sx={{ width: '35%' }}>{t('dashboard.sources.applications')}</TableCell>
          <TableCell align="right">{t('dashboard.sources.interviews')}</TableCell>
          <TableCell align="right">{t('dashboard.sources.hires')}</TableCell>
          {costs && (
            <>
              <TableCell align="right">{t('dashboard.sources.cost')}</TableCell>
              <TableCell align="right">{t('dashboard.sources.costPerHire')}</TableCell>
            </>
          )}
        </TableRow>
      </TableHead>
      <TableBody>
        {sources.map((row) => (
          <TableRow key={row.source}>
            <TableCell component="th" scope="row">
              {t(`applications.sources.${row.source}`)}
            </TableCell>
            <TableCell>
              <Measured value={number(row.applications)} share={row.applications / max} />
            </TableCell>
            <TableCell align="right">{number(row.interviews)}</TableCell>
            <TableCell align="right" sx={{ fontWeight: 700 }}>
              {number(row.hires)}
            </TableCell>
            {costs && (
              <>
                <TableCell align="right" sx={{ whiteSpace: 'nowrap' }}>
                  {money(row.cost)}
                </TableCell>
                <TableCell align="right" sx={{ whiteSpace: 'nowrap' }}>
                  {money(row.costPerHire)}
                </TableCell>
              </>
            )}
          </TableRow>
        ))}
      </TableBody>
    </Sheet>
  );
}

export function TeamTable({ members }: { members: RecruiterLoad[] }) {
  const { t, i18n } = useTranslation();
  const number = (value: number) => formatNumber(value, i18n.language);
  const columns = ['offers', 'active', 'unanswered', 'interviews', 'evaluations', 'hires'] as const;
  return (
    <Sheet label={t('dashboard.team.title')}>
      <TableHead>
        <TableRow>
          <TableCell>{t('dashboard.team.member')}</TableCell>
          {columns.map((column) => (
            <TableCell key={column} align="right" sx={{ whiteSpace: 'normal' }}>
              {t(`dashboard.team.${column}`)}
            </TableCell>
          ))}
        </TableRow>
      </TableHead>
      <TableBody>
        {members.map((member) => (
          <TableRow key={member.userId ?? 'none'}>
            <TableCell component="th" scope="row">
              <bdi>{member.name ?? t('dashboard.team.unassigned')}</bdi>
              {member.role && member.role !== 'RECRUITER' && (
                <Typography variant="body2" color="textSecondary">
                  {t(`roles.${member.role}`)}
                </Typography>
              )}
            </TableCell>
            <TableCell align="right">{number(member.openOffers)}</TableCell>
            <TableCell align="right">{number(member.activeApplications)}</TableCell>
            <TableCell align="right" sx={member.unanswered ? { color: 'warning.main', fontWeight: 700 } : undefined}>
              {number(member.unanswered)}
            </TableCell>
            <TableCell align="right">{number(member.upcomingInterviews)}</TableCell>
            <TableCell align="right">{number(member.pendingEvaluations)}</TableCell>
            <TableCell align="right">{number(member.hires)}</TableCell>
          </TableRow>
        ))}
      </TableBody>
    </Sheet>
  );
}
