import type { Interview } from '../../api/types';

/** Relit tant qu'un entretien confirmé est en train d'être inscrit dans les agendas. */
export const refreshWhileWriting = (interviews: Interview[] | undefined) =>
  interviews?.some((i) => i.status === 'CONFIRMED' && i.participants.some((p) => p.calendarState === 'PENDING'))
    ? 3000
    : 0;
