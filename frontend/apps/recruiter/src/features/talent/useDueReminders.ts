import { useState } from 'react';
import { useRemindersQuery } from '../../api/api';
import { useAppSelector } from '../../app/store';
import { isoDay } from './dates';

/** Mes relances en retard ou du jour, relues de temps en temps ; aucune pour un manager ou le support. */
export function useDueReminders() {
  const role = useAppSelector((s) => s.auth.user?.role);
  const support = useAppSelector((s) => Boolean(s.auth.support));
  const [today] = useState(() => isoDay(new Date()));
  const { data = [] } = useRemindersQuery(
    { mine: true },
    { pollingInterval: 300_000, skip: support || (role !== 'COMPANY_ADMIN' && role !== 'RECRUITER') },
  );
  return data.filter((reminder) => reminder.dueOn <= today);
}
