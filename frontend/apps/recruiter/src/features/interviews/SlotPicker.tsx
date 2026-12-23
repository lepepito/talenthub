import Box from '@mui/material/Box';
import Button from '@mui/material/Button';
import ToggleButton from '@mui/material/ToggleButton';
import Typography from '@mui/material/Typography';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import type { SuggestedSlot } from '../../api/types';
import { dayKey, formatDay, formatTime } from './format';

const DAYS_PER_PAGE = 4;
const TIMES_PER_DAY = 8;

interface Props {
  slots: SuggestedSlot[];
  timeZone: string;
  selected: Set<string>;
  onToggle: (start: string) => void;
}

/** Les créneaux libres, jour par jour : on coche ceux à proposer au candidat. */
export function SlotPicker({ slots, timeZone, selected, onToggle }: Props) {
  const { t, i18n } = useTranslation();
  const [shown, setShown] = useState(DAYS_PER_PAGE);
  const [expanded, setExpanded] = useState<Set<string>>(new Set());

  const days = new Map<string, SuggestedSlot[]>();
  for (const slot of slots) {
    const key = dayKey(slot.start, timeZone);
    const list = days.get(key);
    if (list) list.push(slot);
    else days.set(key, [slot]);
  }
  const entries = [...days.entries()];
  // Un jour choisi plus loin dans le calendrier reste visible.
  const lastSelected = entries.reduce((last, [, list], index) => (list.some((s) => selected.has(s.start)) ? index : last), -1);
  const visible = entries.slice(0, Math.max(shown, lastSelected + 1));

  return (
    <Box sx={{ display: 'grid', gap: 1.5 }}>
      {visible.map(([key, list]) => {
        const first = list[0]!;
        // Les heures proposées d'office passent devant, puis les premières de la journée.
        const short = [...list.filter((s) => s.recommended || selected.has(s.start)), ...list]
          .filter((s, index, all) => all.indexOf(s) === index)
          .slice(0, TIMES_PER_DAY)
          .sort((a, b) => a.start.localeCompare(b.start));
        const times = expanded.has(key) ? list : short;
        const day = formatDay(first.start, i18n.language, timeZone);
        return (
          <Box key={key} role="group" aria-label={day}>
            <Typography variant="subtitle2" sx={{ mb: 0.75 }}>
              {day}
            </Typography>
            <Box sx={{ display: 'flex', flexWrap: 'wrap', gap: 0.75 }}>
              {times.map((slot) => (
                <ToggleButton
                  key={slot.start}
                  value={slot.start}
                  size="small"
                  color="primary"
                  selected={selected.has(slot.start)}
                  onChange={() => onToggle(slot.start)}
                  sx={{ py: 0.25, px: 1.25, minWidth: 68, fontVariantNumeric: 'tabular-nums' }}
                >
                  <bdi dir="ltr">{formatTime(slot.start, i18n.language, timeZone)}</bdi>
                </ToggleButton>
              ))}
              {list.length > short.length && (
                <Button
                  size="small"
                  color="secondary"
                  onClick={() =>
                    setExpanded((current) => {
                      const next = new Set(current);
                      if (next.has(key)) next.delete(key);
                      else next.add(key);
                      return next;
                    })
                  }
                >
                  {expanded.has(key) ? t('interviews.form.lessTimes') : t('interviews.form.moreTimes', { count: list.length - short.length })}
                </Button>
              )}
            </Box>
          </Box>
        );
      })}
      {entries.length > visible.length && (
        <Box>
          <Button size="small" color="secondary" onClick={() => setShown((n) => Math.max(n, visible.length) + DAYS_PER_PAGE)}>
            {t('interviews.form.moreDays')}
          </Button>
        </Box>
      )}
    </Box>
  );
}
