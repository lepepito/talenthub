import type { TFunction } from 'i18next';
import type { Criterion, LanguageLevel, Offer } from '../../api/types';
import { formatMoney } from '../../i18n/format';
import { languageName } from '../offers/labels';

/** « 2 ans 3 mois ». */
export function formatDuration(months: number, t: TFunction): string {
  if (months <= 0) return t('duration.none');
  const years = Math.floor(months / 12);
  const rest = months % 12;
  return [years && t('duration.years', { count: years }), rest && t('duration.months', { count: rest })]
    .filter(Boolean)
    .join(' ');
}

export const levelName = (level: string, t: TFunction) => (level === 'NATIVE' ? t('cv.form.native') : level);

export const formatPay = (amount: number, offer: Pick<Offer, 'salaryCurrency' | 'salaryPeriod'>, language: string, t: TFunction) =>
  t(offer.salaryPeriod === 'YEAR' ? 'applications.panel.perYear' : 'applications.panel.perMonth', {
    amount: formatMoney(amount, offer.salaryCurrency, language),
  });

export function criterionLabel(criterion: Criterion, language: string, t: TFunction): string {
  if (criterion.kind === 'SKILL') return criterion.label ?? '';
  if (criterion.kind === 'LANGUAGE') return languageName(criterion.label ?? '', language);
  return t(`score.criteria.${criterion.key}`);
}

/** Une phrase qui dit ce qui a été demandé et ce qui a été trouvé. */
export function criterionDetail(criterion: Criterion, offer: Offer | undefined, language: string, t: TFunction): string {
  const { found, expected, note, computedRatio } = criterion;
  switch (criterion.kind) {
    case 'SKILL':
      if (note === 'IMPLIED') return t('score.details.skillImplied', { found });
      if (note === 'BASIC') return t('score.details.skillBasic', { found });
      return t(found ? 'score.details.skillFound' : 'score.details.skillMissing');
    case 'EXPERIENCE': {
      const asked = formatDuration(Number(expected), t);
      return found === null
        ? t('score.details.experienceNotFound', { expected: asked })
        : t('score.details.experience', { found: formatDuration(Number(found), t), expected: asked });
    }
    case 'EDUCATION': {
      const asked = t(`offers.education.${expected}`);
      return found === null
        ? t('score.details.educationNotFound', { expected: asked })
        : t('score.details.education', { found: t(`offers.education.${found}`), expected: asked });
    }
    case 'LANGUAGE': {
      const asked = levelName(expected as LanguageLevel, t);
      if (note === 'CV_LANGUAGE') return t('score.details.languageWritten');
      if (note === 'LEVEL_UNKNOWN') return t('score.details.languageNoLevel', { expected: asked });
      return found === null
        ? t('score.details.languageMissing', { expected: asked })
        : t('score.details.languageLevel', { found: levelName(found, t), expected: asked });
    }
    case 'LOCATION':
      if (found === null) return t('score.details.locationUnknown');
      if (note === 'SAME_AREA') return t('score.details.sameArea', { found, expected });
      return computedRatio === 1
        ? t('score.details.sameCity', { found })
        : t('score.details.location', { found, expected });
    case 'SALARY': {
      if (found === null) return t('score.details.salaryUnknown');
      const pay = (value: string | null) =>
        offer ? formatPay(Number(value), offer, language, t) : String(value);
      return t('score.details.salary', { found: pay(found), expected: pay(expected) });
    }
    case 'TITLE':
      if (found === null) return t('score.details.titleUnknown');
      if (note === 'RELATED_ROLE') return t('score.details.titleRelated', { found });
      return computedRatio === 1 ? t('score.details.titleFound') : t('score.details.titleOther', { found });
  }
}
