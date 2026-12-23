import Box from '@mui/material/Box';
import FormHelperText from '@mui/material/FormHelperText';
import MenuItem from '@mui/material/MenuItem';
import MenuList from '@mui/material/MenuList';
import Paper from '@mui/material/Paper';
import TextField from '@mui/material/TextField';
import Typography from '@mui/material/Typography';
import { useId, useRef, useState, type KeyboardEvent } from 'react';
import { useTranslation } from 'react-i18next';
import type { Colleague } from '../../api/types';
import { currentQuery, suggestions, type Picked } from './mentionText';

interface Props {
  value: string;
  onChange: (value: string) => void;
  colleagues: Colleague[];
  onPick: (colleague: Picked) => void;
  label: string;
}

/** Zone de note : « @ » propose les collègues qui voient cette candidature (flèches, Entrée, Échap). */
export function MentionField({ value, onChange, colleagues, onPick, label }: Props) {
  const { t } = useTranslation();
  const listId = useId();
  const hintId = useId();
  const input = useRef<HTMLTextAreaElement>(null);
  const [caret, setCaret] = useState(0);
  const [active, setActive] = useState(0);
  // La liste fermée par Échap le reste jusqu'au prochain « @ ».
  const [dismissed, setDismissed] = useState<number | null>(null);

  const current = currentQuery(value, caret);
  const found = current && current.start !== dismissed ? suggestions(colleagues, current.query).slice(0, 6) : [];
  const open = found.length > 0;
  const index = Math.min(active, found.length - 1);

  const pick = (colleague: Colleague) => {
    if (!current) return;
    const before = `${value.slice(0, current.start)}@${colleague.name} `;
    onChange(before + value.slice(caret));
    onPick({ id: colleague.id, name: colleague.name });
    setCaret(before.length);
    setActive(0);
    // Le curseur se place après le nom, une fois la valeur affichée.
    window.requestAnimationFrame(() => {
      input.current?.focus();
      input.current?.setSelectionRange(before.length, before.length);
    });
  };

  const onKeyDown = (event: KeyboardEvent) => {
    if (!open || !current) return;
    if (event.key === 'ArrowDown' || event.key === 'ArrowUp') {
      setActive((index + (event.key === 'ArrowDown' ? 1 : found.length - 1)) % found.length);
    } else if (event.key === 'Enter' || event.key === 'Tab') {
      pick(found[index]!);
    } else if (event.key === 'Escape') {
      // Échap ferme la liste, pas la fiche ouverte derrière.
      event.stopPropagation();
      setDismissed(current.start);
    } else {
      return;
    }
    event.preventDefault();
  };

  return (
    <Box sx={{ position: 'relative' }}>
      <TextField
        label={label}
        value={value}
        multiline
        minRows={2}
        maxRows={10}
        fullWidth
        inputRef={input}
        onKeyDown={onKeyDown}
        onChange={(e) => {
          onChange(e.target.value);
          setCaret(e.target.selectionStart ?? e.target.value.length);
          setActive(0);
        }}
        onSelect={() => setCaret(input.current?.selectionStart ?? 0)}
        onBlur={() => setDismissed(current?.start ?? null)}
        onFocus={() => setDismissed(null)}
        slotProps={{
          htmlInput: {
            maxLength: 4000,
            dir: 'auto',
            'aria-autocomplete': 'list',
            'aria-describedby': hintId,
            'aria-controls': open ? listId : undefined,
            'aria-activedescendant': open ? `${listId}-${found[index]!.id}` : undefined,
          },
        }}
      />
      {open && (
        <Paper
          variant="outlined"
          sx={{ position: 'absolute', insetInlineStart: 0, mt: 0.5, zIndex: 2, minWidth: 260, maxWidth: '100%', boxShadow: '0 8px 24px rgb(23 28 51 / 0.14)' }}
        >
          <MenuList id={listId} role="listbox" aria-label={t('notes.colleagues')} dense>
            {found.map((colleague, i) => (
              <MenuItem
                key={colleague.id}
                id={`${listId}-${colleague.id}`}
                role="option"
                selected={i === index}
                aria-selected={i === index}
                // Le champ garde le focus pendant le clic.
                onMouseDown={(e) => e.preventDefault()}
                onClick={() => pick(colleague)}
                sx={{ gap: 1.5, justifyContent: 'space-between' }}
              >
                <bdi>{colleague.name}</bdi>
                <Typography variant="body2" color="textSecondary">
                  {t(`roles.${colleague.role}`)}
                </Typography>
              </MenuItem>
            ))}
          </MenuList>
        </Paper>
      )}
      <FormHelperText id={hintId}>{t('notes.hint')}</FormHelperText>
    </Box>
  );
}
