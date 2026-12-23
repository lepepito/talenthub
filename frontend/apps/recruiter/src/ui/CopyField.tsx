import ContentCopyRounded from '@mui/icons-material/ContentCopyRounded';
import Button from '@mui/material/Button';
import IconButton from '@mui/material/IconButton';
import InputAdornment from '@mui/material/InputAdornment';
import TextField from '@mui/material/TextField';
import { useTranslation } from 'react-i18next';
import { useToast } from './Toast';

function useCopy() {
  const { t } = useTranslation();
  const toast = useToast();
  return (value: string) => {
    void navigator.clipboard.writeText(value).then(() => toast(t('common.copied')));
  };
}

/** Une adresse ou une clé à recopier ailleurs, avec son bouton. */
export function CopyField({ label, value }: { label: string; value: string }) {
  const { t } = useTranslation();
  const copy = useCopy();

  return (
    <TextField
      label={label}
      value={value}
      fullWidth
      size="small"
      onFocus={(e) => e.target.select()}
      slotProps={{
        htmlInput: { readOnly: true, dir: 'ltr' },
        input: {
          endAdornment: (
            <InputAdornment position="end">
              <IconButton edge="end" onClick={() => copy(value)} aria-label={t('common.copyOf', { label })}>
                <ContentCopyRounded fontSize="small" />
              </IconButton>
            </InputAdornment>
          ),
        },
      }}
    />
  );
}

/** Un bouton seul, quand la valeur est trop longue pour être utile à l'écran. */
export function CopyButton({ value, text, label }: { value: string; text: string; label: string }) {
  const copy = useCopy();
  return (
    <Button startIcon={<ContentCopyRounded />} onClick={() => copy(value)} aria-label={label}>
      {text}
    </Button>
  );
}
