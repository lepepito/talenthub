import Box from '@mui/material/Box';
import ButtonBase from '@mui/material/ButtonBase';
import Checkbox from '@mui/material/Checkbox';
import Paper from '@mui/material/Paper';
import Table from '@mui/material/Table';
import TableBody from '@mui/material/TableBody';
import TableCell from '@mui/material/TableCell';
import TableContainer from '@mui/material/TableContainer';
import TableHead from '@mui/material/TableHead';
import TableRow from '@mui/material/TableRow';
import Typography from '@mui/material/Typography';
import { useTranslation } from 'react-i18next';
import { formatDate } from '../../i18n/format';
import { Highlight } from '../../ui/Highlight';
import { ScoreMark } from '../matching/ScoreMark';
import { ApplicationStatusChip, DuplicateChip, NeedsReviewChip, NewMessageChip } from './badges';
import { daysSince } from './filter';
import type { ViewProps } from './KanbanView';

interface Props extends ViewProps {
  onToggleAll: () => void;
}

export function ListView({ stages, cards, selected, openId, onToggle, onToggleAll, onOpen }: Props) {
  const { t, i18n } = useTranslation();
  const count = cards.filter((c) => selected.has(c.id)).length;
  const stageName = (id: string) => stages.find((s) => s.id === id)?.name ?? '';

  return (
    <TableContainer component={Paper} variant="outlined">
      <Table size="small">
        <TableHead>
          <TableRow>
            <TableCell padding="checkbox">
              <Checkbox
                size="small"
                checked={cards.length > 0 && count === cards.length}
                indeterminate={count > 0 && count < cards.length}
                onChange={onToggleAll}
                slotProps={{ input: { 'aria-label': t('applications.selectAll') } }}
              />
            </TableCell>
            {(['candidate', 'score', 'stage', 'status', 'source', 'city', 'applied', 'since'] as const).map((column) => (
              <TableCell key={column}>{t(`applications.columns.${column}`)}</TableCell>
            ))}
          </TableRow>
        </TableHead>
        <TableBody>
          {cards.map((card) => {
            const name = `${card.firstName} ${card.lastName}`;
            const days = daysSince(card.stageChangedAt);
            return (
              <TableRow key={card.id} hover selected={selected.has(card.id)} data-card-id={card.id}>
                <TableCell padding="checkbox">
                  <Checkbox
                    size="small"
                    checked={selected.has(card.id)}
                    onChange={() => onToggle(card.id)}
                    slotProps={{ input: { 'aria-label': t('applications.select', { name }) } }}
                  />
                </TableCell>
                <TableCell sx={{ minWidth: 180 }}>
                  <ButtonBase
                    data-open
                    onClick={() => onOpen(card.id)}
                    sx={{ font: 'inherit', fontWeight: 650, textAlign: 'start', '&:focus-visible': { outline: '2px solid', outlineColor: 'primary.main' } }}
                  >
                    <bdi>{openId === card.id ? <Highlight>{name}</Highlight> : name}</bdi>
                  </ButtonBase>
                  {card.email && (
                    <Typography variant="body2" color="textSecondary" noWrap title={card.email} sx={{ maxWidth: 230 }}>
                      <bdi>{card.email}</bdi>
                    </Typography>
                  )}
                </TableCell>
                <TableCell>{card.score !== null && <ScoreMark score={card.score} />}</TableCell>
                <TableCell>
                  <bdi>{stageName(card.stageId)}</bdi>
                </TableCell>
                <TableCell sx={{ whiteSpace: 'nowrap' }}>
                  <Box sx={{ display: 'flex', alignItems: 'center', gap: 0.5 }}>
                    <ApplicationStatusChip status={card.status} />
                    {card.newMessage && <NewMessageChip />}
                    {card.knockoutStatus === 'TO_REVIEW' && <NeedsReviewChip />}
                    {card.possibleDuplicate && <DuplicateChip />}
                  </Box>
                </TableCell>
                <TableCell sx={{ whiteSpace: 'nowrap' }}>{t(`applications.sources.${card.source}`)}</TableCell>
                <TableCell>
                  <bdi>{card.city}</bdi>
                </TableCell>
                <TableCell sx={{ whiteSpace: 'nowrap' }}>{formatDate(card.appliedAt, i18n.language)}</TableCell>
                <TableCell sx={{ whiteSpace: 'nowrap' }}>
                  {days === 0 ? t('applications.today') : t('applications.days', { count: days })}
                </TableCell>
              </TableRow>
            );
          })}
        </TableBody>
      </Table>
    </TableContainer>
  );
}
