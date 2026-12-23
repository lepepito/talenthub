import Alert from '@mui/material/Alert';
import Autocomplete from '@mui/material/Autocomplete';
import Box from '@mui/material/Box';
import Button from '@mui/material/Button';
import Checkbox from '@mui/material/Checkbox';
import Chip from '@mui/material/Chip';
import FormControlLabel from '@mui/material/FormControlLabel';
import FormGroup from '@mui/material/FormGroup';
import LinearProgress from '@mui/material/LinearProgress';
import Radio from '@mui/material/Radio';
import RadioGroup from '@mui/material/RadioGroup';
import TextField from '@mui/material/TextField';
import Typography from '@mui/material/Typography';
import { useState, type FormEvent } from 'react';
import { useTranslation } from 'react-i18next';
import {
  useAgendaQuery,
  useConnectCalendarMutation,
  useDisconnectCalendarMutation,
  useDiscoverCalendarsMutation,
  useSaveWorkingHoursMutation,
} from '../../api/api';
import { errorMessage } from '../../api/errors';
import type { Agenda, Weekday, WorkingHours } from '../../api/types';
import { formatDateTime } from '../../i18n/format';
import { ConfirmDialog } from '../../ui/ConfirmDialog';
import { PageHeader } from '../../ui/PageHeader';
import { Section } from '../../ui/Section';
import { useToast } from '../../ui/Toast';

const WEEK: Weekday[] = ['MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY', 'SATURDAY', 'SUNDAY'];

/** Ce qui décide des créneaux proposés : les horaires de travail et l'agenda relié. */
export function AgendaPage() {
  const { t } = useTranslation();
  const { data: agenda, error } = useAgendaQuery(undefined, { refetchOnMountOrArgChange: true });
  return (
    <Box sx={{ maxWidth: 720 }}>
      <PageHeader title={t('agenda.title')} description={t('agenda.intro')} />
      {error && <Alert severity="error">{errorMessage(error, t)}</Alert>}
      {!agenda && !error && <LinearProgress aria-label={t('common.loading')} />}
      {agenda && (
        <>
          <Section title={t('agenda.calendar.title')} hint={t('agenda.calendar.hint')}>
            <CalendarPart agenda={agenda} />
          </Section>
          <Section title={t('agenda.hours.title')} hint={t('agenda.hours.hint')}>
            <HoursForm key={JSON.stringify(agenda.hours)} hours={agenda.hours} />
          </Section>
        </>
      )}
    </Box>
  );
}

function HoursForm({ hours }: { hours: WorkingHours }) {
  const { t, i18n } = useTranslation();
  const toast = useToast();
  const [days, setDays] = useState(new Set(hours.days));
  const [start, setStart] = useState(hours.start.slice(0, 5));
  const [end, setEnd] = useState(hours.end.slice(0, 5));
  const [breakStart, setBreakStart] = useState(hours.breakStart?.slice(0, 5) ?? '');
  const [breakEnd, setBreakEnd] = useState(hours.breakEnd?.slice(0, 5) ?? '');
  const [timeZone, setTimeZone] = useState(hours.timeZone);
  const [save, { isLoading, error }] = useSaveWorkingHoursMutation();
  const zones = [...new Set([...Intl.supportedValuesOf('timeZone'), hours.timeZone])];
  // Le 5 janvier 2026 est un lundi : il donne le nom des jours dans la langue affichée.
  const dayName = (index: number) =>
    new Intl.DateTimeFormat(i18n.language, { weekday: 'long' }).format(new Date(Date.UTC(2026, 0, 5 + index, 12)));

  const submit = async (event: FormEvent) => {
    event.preventDefault();
    const result = await save({
      timeZone,
      days: WEEK.filter((day) => days.has(day)),
      start,
      end,
      breakStart: breakStart || null,
      breakEnd: breakEnd || null,
    });
    if (!result.error) toast(t('agenda.hours.saved'));
  };

  const time = (label: string, value: string, onChange: (value: string) => void, required = false) => (
    <TextField
      type="time"
      label={label}
      value={value}
      required={required}
      onChange={(e) => onChange(e.target.value)}
      slotProps={{ inputLabel: { shrink: true } }}
      sx={{ width: 150 }}
    />
  );

  return (
    <Box component="form" onSubmit={(e) => void submit(e)} sx={{ display: 'grid', gap: 2 }}>
      <FormGroup row aria-label={t('agenda.hours.days')}>
        {WEEK.map((day, index) => (
          <FormControlLabel
            key={day}
            control={
              <Checkbox
                size="small"
                checked={days.has(day)}
                onChange={() => {
                  const next = new Set(days);
                  if (next.has(day)) next.delete(day);
                  else next.add(day);
                  setDays(next);
                }}
              />
            }
            label={dayName(index)}
          />
        ))}
      </FormGroup>
      <Box sx={{ display: 'flex', flexWrap: 'wrap', gap: 2 }}>
        {time(t('agenda.hours.start'), start, setStart, true)}
        {time(t('agenda.hours.end'), end, setEnd, true)}
      </Box>
      <Box sx={{ display: 'flex', flexWrap: 'wrap', gap: 2 }}>
        {time(t('agenda.hours.breakStart'), breakStart, setBreakStart)}
        {time(t('agenda.hours.breakEnd'), breakEnd, setBreakEnd)}
      </Box>
      <Autocomplete
        options={zones}
        value={timeZone}
        disableClearable
        onChange={(_, value) => setTimeZone(value)}
        renderInput={(params) => <TextField {...params} label={t('agenda.hours.timeZone')} />}
        sx={{ maxWidth: 320 }}
        dir="ltr"
      />
      {error && <Alert severity="error">{errorMessage(error, t)}</Alert>}
      <Box>
        <Button type="submit" variant="contained" loading={isLoading}>
          {t('agenda.hours.save')}
        </Button>
      </Box>
    </Box>
  );
}

function CalendarPart({ agenda }: { agenda: Agenda }) {
  const { t, i18n } = useTranslation();
  const toast = useToast();
  const { calendar } = agenda;
  const [changing, setChanging] = useState(false);
  const [confirming, setConfirming] = useState(false);
  const [disconnect, { isLoading }] = useDisconnectCalendarMutation();

  if (!calendar || calendar.status === 'NOT_CONNECTED' || changing) {
    return (
      <ConnectForm
        previous={calendar}
        onCancel={changing ? () => setChanging(false) : undefined}
        onConnected={() => setChanging(false)}
      />
    );
  }

  return (
    <Box sx={{ display: 'grid', gap: 1.5 }}>
      <Box sx={{ border: 1, borderColor: 'divider', borderRadius: 1, bgcolor: 'background.paper', p: 2 }}>
        <Box sx={{ display: 'flex', flexWrap: 'wrap', alignItems: 'center', gap: 1 }}>
          <Typography variant="h3" sx={{ flex: 1 }}>
            <bdi>{calendar.name}</bdi>
          </Typography>
          <Chip
            size="small"
            variant="outlined"
            color={calendar.status === 'CONNECTED' ? 'success' : 'error'}
            label={t(`agenda.calendar.status.${calendar.status}`)}
          />
        </Box>
        <Typography variant="body2" color="text.secondary" sx={{ overflowWrap: 'anywhere' }}>
          <bdi dir="ltr">{calendar.url}</bdi>
        </Typography>
        <Typography variant="body2" color="text.secondary">
          {t('agenda.calendar.account', { name: calendar.username })}
          {calendar.lastSyncAt && `, ${t('agenda.calendar.lastSync', { date: formatDateTime(calendar.lastSyncAt, i18n.language) })}`}
        </Typography>
        {calendar.status === 'ERROR' && (
          <Alert severity="error" sx={{ mt: 1.5 }}>
            {calendar.lastError}
          </Alert>
        )}
      </Box>
      <Box sx={{ display: 'flex', flexWrap: 'wrap', gap: 1 }}>
        <Button variant="outlined" color="secondary" onClick={() => setChanging(true)}>
          {t(calendar.status === 'ERROR' ? 'agenda.calendar.reconnect' : 'agenda.calendar.change')}
        </Button>
        <Button color="error" loading={isLoading} onClick={() => setConfirming(true)}>
          {t('agenda.calendar.disconnect')}
        </Button>
      </Box>
      {confirming && (
        <ConfirmDialog
          title={t('agenda.calendar.disconnectTitle')}
          text={t('agenda.calendar.disconnectText')}
          action={t('agenda.calendar.disconnect')}
          destructive
          onClose={() => setConfirming(false)}
          onConfirm={() =>
            void disconnect().then((result) =>
              toast(result.error ? errorMessage(result.error, t) : t('agenda.calendar.disconnected')),
            )
          }
        />
      )}
    </Box>
  );
}

interface ConnectProps {
  previous: Agenda['calendar'];
  onCancel?: () => void;
  onConnected: () => void;
}

/** Adresse du serveur et compte, puis choix de l'agenda parmi ceux qu'il propose. */
function ConnectForm({ previous, onCancel, onConnected }: ConnectProps) {
  const { t } = useTranslation();
  const toast = useToast();
  const [address, setAddress] = useState(previous?.url ?? '');
  const [username, setUsername] = useState(previous?.username ?? '');
  const [password, setPassword] = useState('');
  const [choice, setChoice] = useState<string | null>(null);
  const [discover, search] = useDiscoverCalendarsMutation();
  const [connect, linking] = useConnectCalendarMutation();
  const calendars = search.data;
  const selected = choice ?? calendars?.[0]?.url ?? null;
  const error = linking.error ?? search.error;

  const submit = async (event: FormEvent) => {
    event.preventDefault();
    if (!calendars) {
      linking.reset();
      await discover({ address: address.trim(), username: username.trim(), password });
      return;
    }
    if (!selected) return;
    const result = await connect({ url: selected, username: username.trim(), password });
    if (!result.error) {
      toast(t('agenda.calendar.connected'));
      onConnected();
    }
  };

  // Changer une saisie annule la liste trouvée : elle ne correspond plus.
  const edit = (set: (value: string) => void) => (value: string) => {
    set(value);
    setChoice(null);
    search.reset();
    linking.reset();
  };

  return (
    <Box component="form" onSubmit={(e) => void submit(e)} sx={{ display: 'grid', gap: 2, maxWidth: 480 }}>
      <TextField
        label={t('agenda.calendar.address')}
        helperText={t('agenda.calendar.addressHint')}
        value={address}
        required
        onChange={(e) => edit(setAddress)(e.target.value)}
        slotProps={{ htmlInput: { maxLength: 500, dir: 'ltr', inputMode: 'url', autoCapitalize: 'none' } }}
      />
      <TextField
        label={t('agenda.calendar.username')}
        value={username}
        required
        autoComplete="off"
        onChange={(e) => edit(setUsername)(e.target.value)}
        slotProps={{ htmlInput: { maxLength: 200, dir: 'ltr', autoCapitalize: 'none' } }}
      />
      <TextField
        label={t('agenda.calendar.password')}
        helperText={t('agenda.calendar.passwordHint')}
        type="password"
        value={password}
        required
        autoComplete="off"
        onChange={(e) => edit(setPassword)(e.target.value)}
        slotProps={{ htmlInput: { maxLength: 200, dir: 'ltr' } }}
      />
      {calendars && calendars.length > 0 && (
        <RadioGroup aria-label={t('agenda.calendar.choose')} value={selected} onChange={(_, value) => setChoice(value)}>
          <Typography variant="subtitle2">{t('agenda.calendar.choose')}</Typography>
          {calendars.map((item) => (
            <FormControlLabel key={item.url} value={item.url} control={<Radio size="small" />} label={<bdi>{item.name}</bdi>} />
          ))}
        </RadioGroup>
      )}
      {calendars && !calendars.length && <Alert severity="warning">{t('agenda.calendar.none')}</Alert>}
      {error && <Alert severity="error">{errorMessage(error, t)}</Alert>}
      <Box sx={{ display: 'flex', flexWrap: 'wrap', gap: 1 }}>
        <Button type="submit" variant="contained" loading={search.isLoading || linking.isLoading} disabled={calendars && !selected}>
          {t(calendars?.length ? 'agenda.calendar.link' : 'agenda.calendar.find')}
        </Button>
        {onCancel && (
          <Button color="secondary" onClick={onCancel}>
            {t('common.cancel')}
          </Button>
        )}
      </Box>
    </Box>
  );
}
