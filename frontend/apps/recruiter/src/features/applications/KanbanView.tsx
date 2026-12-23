import Box from '@mui/material/Box';
import ButtonBase from '@mui/material/ButtonBase';
import Checkbox from '@mui/material/Checkbox';
import Paper from '@mui/material/Paper';
import Typography from '@mui/material/Typography';
import { useId, useState, type DragEvent } from 'react';
import { useTranslation } from 'react-i18next';
import type { ApplicationCard, Stage } from '../../api/types';
import { Highlight } from '../../ui/Highlight';
import { ScoreMark } from '../matching/ScoreMark';
import { ApplicationStatusChip, DuplicateChip, NeedsReviewChip, NewMessageChip } from './badges';
import { daysSince, isMovable } from './filter';

/** Type privé : seules des cartes de ce tableau peuvent être déposées dans une colonne. */
const DRAG_TYPE = 'application/x-talenthub-cards';

export interface ViewProps {
  stages: Stage[];
  cards: ApplicationCard[];
  selected: ReadonlySet<string>;
  openId: string | null;
  onToggle: (id: string) => void;
  onOpen: (id: string) => void;
}

interface Props extends ViewProps {
  movable: boolean;
  onMove: (ids: string[], stageId: string) => void;
}

export function KanbanView({ stages, cards, selected, openId, movable, onToggle, onOpen, onMove }: Props) {
  const [over, setOver] = useState<string | null>(null);

  // Glisser une carte sélectionnée emporte toute la sélection.
  const dragStart = (card: ApplicationCard) => (event: DragEvent) => {
    const ids = selected.has(card.id) ? [...selected] : [card.id];
    event.dataTransfer.setData(DRAG_TYPE, JSON.stringify(ids));
    event.dataTransfer.effectAllowed = 'move';
  };

  const dropZone = (stageId: string) => ({
    onDragOver: (event: DragEvent) => {
      if (!movable || !event.dataTransfer.types.includes(DRAG_TYPE)) return;
      event.preventDefault();
      setOver(stageId);
    },
    onDragLeave: (event: DragEvent) => {
      if (!event.currentTarget.contains(event.relatedTarget as Node | null)) setOver(null);
    },
    onDrop: (event: DragEvent) => {
      event.preventDefault();
      setOver(null);
      const data = event.dataTransfer.getData(DRAG_TYPE);
      if (data) onMove(JSON.parse(data) as string[], stageId);
    },
  });

  return (
    <Box sx={{ display: 'flex', gap: 1.5, alignItems: 'stretch', overflowX: 'auto', pb: 1 }}>
      {stages.map((stage) => (
        <Column key={stage.id} stage={stage} over={over === stage.id} count={cards.filter((c) => c.stageId === stage.id).length} dropZone={dropZone(stage.id)}>
          {cards
            .filter((card) => card.stageId === stage.id)
            .map((card) => (
              <Card
                key={card.id}
                card={card}
                selected={selected.has(card.id)}
                open={openId === card.id}
                draggable={movable && isMovable(card)}
                onDragStart={dragStart(card)}
                onToggle={onToggle}
                onOpen={onOpen}
              />
            ))}
        </Column>
      ))}
    </Box>
  );
}

interface ColumnProps {
  stage: Stage;
  count: number;
  over: boolean;
  dropZone: Record<string, (event: DragEvent) => void>;
  children: React.ReactNode[];
}

function Column({ stage, count, over, dropZone, children }: ColumnProps) {
  const { t } = useTranslation();
  const titleId = useId();
  return (
    <Box
      component="section"
      aria-labelledby={titleId}
      {...dropZone}
      sx={{
        flex: '1 0 250px',
        maxWidth: 340,
        border: 1,
        borderRadius: 1,
        borderColor: over ? 'primary.main' : 'divider',
        bgcolor: over ? 'rgb(43 69 212 / 0.06)' : 'transparent',
        p: 1,
      }}
    >
      <Box sx={{ display: 'flex', justifyContent: 'space-between', gap: 1, px: 0.5, pb: 1 }}>
        <Typography id={titleId} variant="h3" component="h2" dir="auto">
          {stage.name}
        </Typography>
        <Typography color="textSecondary">{count}</Typography>
      </Box>
      {children.length === 0 ? (
        <Typography variant="body2" color="textSecondary" sx={{ px: 0.5, py: 2, textAlign: 'center' }}>
          {t('applications.emptyColumn')}
        </Typography>
      ) : (
        <Box component="ul" sx={{ listStyle: 'none', m: 0, p: 0, display: 'grid', gap: 1 }}>
          {children}
        </Box>
      )}
    </Box>
  );
}

interface CardProps {
  card: ApplicationCard;
  selected: boolean;
  open: boolean;
  draggable: boolean;
  onDragStart: (event: DragEvent) => void;
  onToggle: (id: string) => void;
  onOpen: (id: string) => void;
}

function Card({ card, selected, open, draggable, onDragStart, onToggle, onOpen }: CardProps) {
  const { t } = useTranslation();
  const name = `${card.firstName} ${card.lastName}`;
  const days = daysSince(card.stageChangedAt);
  const duration = days === 0 ? t('applications.today') : t('applications.days', { count: days });

  return (
    <Paper
      component="li"
      variant="outlined"
      data-card-id={card.id}
      draggable={draggable}
      onDragStart={onDragStart}
      sx={{
        display: 'grid',
        gridTemplateColumns: 'auto minmax(0, 1fr)',
        alignItems: 'start',
        py: 1,
        pr: 1,
        pl: 0.25,
        cursor: draggable ? 'grab' : 'default',
        borderColor: selected ? 'primary.main' : 'divider',
        bgcolor: selected ? '#F1F3FD' : 'background.paper',
        '&:has([data-open]:focus-visible)': { outline: '2px solid', outlineColor: 'primary.main' },
      }}
    >
      <Checkbox
        size="small"
        checked={selected}
        onChange={() => onToggle(card.id)}
        slotProps={{ input: { 'aria-label': t('applications.select', { name }) } }}
        sx={{ p: 0.5 }}
      />
      <Box sx={{ pt: 0.25, display: 'grid', gap: 0.25 }}>
        <Box sx={{ display: 'flex', alignItems: 'flex-start', gap: 1 }}>
          <Box sx={{ flex: 1, minWidth: 0, display: 'grid', gap: 0.25 }}>
            <ButtonBase
              data-open
              onClick={() => onOpen(card.id)}
              sx={{ justifyContent: 'flex-start', textAlign: 'start', font: 'inherit', fontWeight: 650 }}
            >
              <bdi>{open ? <Highlight>{name}</Highlight> : name}</bdi>
            </ButtonBase>
            <Typography variant="body2" color="textSecondary" noWrap>
              <bdi>{card.city ?? t(`applications.sources.${card.source}`)}</bdi>
            </Typography>
          </Box>
          {card.score !== null && <ScoreMark score={card.score} />}
        </Box>
        <Box sx={{ display: 'flex', flexWrap: 'wrap', alignItems: 'center', gap: 0.75 }}>
          {card.status !== 'ACTIVE' && <ApplicationStatusChip status={card.status} />}
          {card.newMessage && <NewMessageChip />}
          {card.knockoutStatus === 'TO_REVIEW' && <NeedsReviewChip />}
          {card.possibleDuplicate && <DuplicateChip />}
          <Typography variant="body2" color="textSecondary" title={t('applications.sinceStage', { duration })} sx={{ marginInlineStart: 'auto' }}>
            {duration}
          </Typography>
        </Box>
      </Box>
    </Paper>
  );
}
