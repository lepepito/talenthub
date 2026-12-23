import AttachFileRounded from '@mui/icons-material/AttachFileRounded';
import Alert from '@mui/material/Alert';
import Box from '@mui/material/Box';
import Button from '@mui/material/Button';
import Checkbox from '@mui/material/Checkbox';
import Dialog from '@mui/material/Dialog';
import DialogActions from '@mui/material/DialogActions';
import DialogContent from '@mui/material/DialogContent';
import DialogTitle from '@mui/material/DialogTitle';
import FormControlLabel from '@mui/material/FormControlLabel';
import MenuItem from '@mui/material/MenuItem';
import TextField from '@mui/material/TextField';
import Typography from '@mui/material/Typography';
import { useState, type FormEvent } from 'react';
import { useTranslation } from 'react-i18next';
import { useAddApplicationMutation } from '../../api/api';
import { errorMessage, fieldErrors } from '../../api/errors';
import type { ApplicationSource, Availability, Locale, NewApplication } from '../../api/types';
import { useAppSelector } from '../../app/store';
import { LANGUAGES } from '../../i18n';
import { useToast } from '../../ui/Toast';

const SOURCES: ApplicationSource[] = ['MANUAL', 'REFERRAL', 'JOB_BOARD', 'SOCIAL_NETWORK', 'AGENCY'];
const MAX_SIZE = 10 * 1024 * 1024;
const AVAILABILITIES: Availability[] = ['IMMEDIATE', 'ONE_MONTH', 'THREE_MONTHS', 'LATER'];

interface Props {
  offerId: string;
  onClose: () => void;
  onAdded: (id: string) => void;
}

export function AddCandidateDialog({ offerId, onClose, onAdded }: Props) {
  const { t } = useTranslation();
  const toast = useToast();
  const defaultLocale = useAppSelector((s) => s.auth.company?.defaultLocale ?? 'fr');
  const [add, { isLoading, error }] = useAddApplicationMutation();
  const [form, setForm] = useState<NewApplication>({
    firstName: '',
    lastName: '',
    email: '',
    phone: '',
    city: '',
    source: 'MANUAL',
    sourceDetail: '',
    locale: defaultLocale,
    sendEmail: false,
    expectedSalary: null,
    availability: null,
  });
  const [cv, setCv] = useState<File | null>(null);
  const [tooLarge, setTooLarge] = useState(false);
  const errors = fieldErrors(error, t);

  const field = (name: keyof NewApplication) => ({
    value: form[name] as string,
    onChange: (e: { target: { value: string } }) => setForm((f) => ({ ...f, [name]: e.target.value })),
    error: Boolean(errors[name]),
    helperText: errors[name],
  });

  const submit = async (event: FormEvent) => {
    event.preventDefault();
    const data = { ...form, sendEmail: form.sendEmail && form.email.trim() !== '' };
    const result = await add({ offerId, data, cv });
    if (result.error) return;
    toast(t('applications.addDialog.added'));
    onAdded(result.data.id);
  };

  return (
    <Dialog open onClose={onClose} fullWidth maxWidth="sm" aria-labelledby="add-candidate-title">
      <Box component="form" onSubmit={(e: FormEvent) => void submit(e)} noValidate>
        <DialogTitle id="add-candidate-title">{t('applications.addDialog.title')}</DialogTitle>
        <DialogContent sx={{ display: 'grid', gap: 2, pt: '8px !important' }}>
          {error && <Alert severity="error">{errorMessage(error, t)}</Alert>}
          <Box sx={{ display: 'grid', gap: 2, gridTemplateColumns: { sm: '1fr 1fr' } }}>
            <TextField label={t('applications.addDialog.firstName')} required autoFocus {...field('firstName')} />
            <TextField label={t('applications.addDialog.lastName')} required {...field('lastName')} />
            <TextField
              label={t('applications.addDialog.email')}
              type="email"
              {...field('email')}
              slotProps={{ htmlInput: { dir: 'ltr' } }}
            />
            <TextField
              label={t('applications.addDialog.phone')}
              type="tel"
              {...field('phone')}
              slotProps={{ htmlInput: { dir: 'ltr' } }}
            />
            <TextField label={t('applications.addDialog.city')} {...field('city')} />
            <TextField select label={t('applications.addDialog.source')} {...field('source')}>
              {SOURCES.map((source) => (
                <MenuItem key={source} value={source}>
                  {t(`applications.sources.${source}`)}
                </MenuItem>
              ))}
            </TextField>
          </Box>
          <TextField label={t('applications.addDialog.sourceDetail')} {...field('sourceDetail')} />
          <Box sx={{ display: 'grid', gap: 2, gridTemplateColumns: { sm: '1fr 1fr' } }}>
            <TextField
              label={t('applications.addDialog.expectedSalary')}
              type="number"
              value={form.expectedSalary ?? ''}
              onChange={(e) =>
                setForm((f) => ({ ...f, expectedSalary: e.target.value === '' ? null : Number(e.target.value) }))
              }
              error={Boolean(errors.expectedSalary)}
              helperText={errors.expectedSalary}
              slotProps={{ htmlInput: { min: 0, dir: 'ltr' } }}
            />
            <TextField
              select
              label={t('applications.addDialog.availability')}
              value={form.availability ?? ''}
              onChange={(e) => setForm((f) => ({ ...f, availability: (e.target.value || null) as Availability | null }))}
              slotProps={{ select: { displayEmpty: true }, inputLabel: { shrink: true } }}
            >
              <MenuItem value="">{t('applications.addDialog.unspecified')}</MenuItem>
              {AVAILABILITIES.map((value) => (
                <MenuItem key={value} value={value}>
                  {t(`availability.${value}`)}
                </MenuItem>
              ))}
            </TextField>
          </Box>
          <Box sx={{ display: 'flex', flexWrap: 'wrap', alignItems: 'center', gap: 1.5 }}>
            <Button component="label" variant="outlined" startIcon={<AttachFileRounded />}>
              {t('applications.addDialog.cv')}
              <input
                type="file"
                hidden
                accept=".pdf,.docx,.png,.jpg,.jpeg"
                onChange={(e) => {
                  const file = e.target.files?.[0] ?? null;
                  setTooLarge(file !== null && file.size > MAX_SIZE);
                  setCv(file && file.size <= MAX_SIZE ? file : null);
                  e.target.value = '';
                }}
              />
            </Button>
            {cv && (
              <Typography variant="body2" noWrap sx={{ maxWidth: 260 }}>
                <bdi>{cv.name}</bdi>
              </Typography>
            )}
            {tooLarge && (
              <Typography variant="body2" color="error" role="alert">
                {t('errors.upload.too_large')}
              </Typography>
            )}
          </Box>
          <TextField
            select
            label={t('applications.addDialog.locale')}
            {...field('locale')}
            onChange={(e) => setForm((f) => ({ ...f, locale: e.target.value as Locale }))}
            sx={{ maxWidth: 240 }}
          >
            {LANGUAGES.map((language) => (
              <MenuItem key={language.code} value={language.code}>
                {language.label}
              </MenuItem>
            ))}
          </TextField>
          <FormControlLabel
            control={
              <Checkbox
                checked={form.sendEmail && form.email.trim() !== ''}
                disabled={form.email.trim() === ''}
                onChange={(e) => setForm((f) => ({ ...f, sendEmail: e.target.checked }))}
              />
            }
            label={t('applications.addDialog.sendEmail')}
          />
        </DialogContent>
        <DialogActions sx={{ px: 3, pb: 2.5 }}>
          <Button color="secondary" onClick={onClose}>
            {t('common.cancel')}
          </Button>
          <Button
            type="submit"
            variant="contained"
            loading={isLoading}
            disabled={!form.firstName.trim() || !form.lastName.trim()}
          >
            {t('common.add')}
          </Button>
        </DialogActions>
      </Box>
    </Dialog>
  );
}
