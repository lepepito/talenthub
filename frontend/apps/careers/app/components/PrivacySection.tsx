import { Form, useNavigation } from 'react-router';
import type { Messages } from '../lib/i18n';

export type PrivacyIntent = 'export' | 'erasure' | 'join-pool' | 'leave-pool';

export interface PrivacyResult {
  privacy: PrivacyIntent;
  error?: string;
}

interface Props {
  t: Messages['tracking']['data'];
  companyName: string;
  retentionMonths: number;
  talentPool: boolean;
  result: PrivacyResult | null;
}

/** Droits sur les données, depuis la page de suivi ou l'espace : la copie et la suppression se confirment par e-mail. */
export function PrivacySection({ t, companyName, retentionMonths, talentPool, result }: Props) {
  const busy = useNavigation().state !== 'idle';
  return (
    <section className="sheet privacy" aria-labelledby="privacy-title">
      <h2 id="privacy-title">{t.title}</h2>
      <p>{t.retention(companyName, retentionMonths)}</p>
      <Form method="post" preventScrollReset className="privacy__pool">
        <input type="hidden" name="intent" value={talentPool ? 'leave-pool' : 'join-pool'} />
        <span>{talentPool ? t.pool : t.joinText(companyName)}</span>
        <button type="submit" className="button button--quiet" disabled={busy}>
          {talentPool ? t.leavePool : t.join}
        </button>
      </Form>
      <Form method="post" preventScrollReset className="privacy__actions">
        <button type="submit" name="intent" value="export" className="button button--quiet" disabled={busy}>
          {t.copy}
        </button>
        <button type="submit" name="intent" value="erasure" className="button button--quiet" disabled={busy}>
          {t.erase}
        </button>
      </Form>
      <p className="muted privacy__hint">{t.byEmail}</p>
      {result && (
        <p className={result.error ? 'alert' : 'notice'} role={result.error ? 'alert' : 'status'}>
          {result.error
            ? (t.errors[result.error] ?? t.errors.generic)
            : result.privacy === 'export'
              ? t.sentCopy
              : result.privacy === 'erasure'
                ? t.sentErasure
                : result.privacy === 'join-pool'
                  ? t.joinedPool
                  : t.leftPool}
        </p>
      )}
    </section>
  );
}
