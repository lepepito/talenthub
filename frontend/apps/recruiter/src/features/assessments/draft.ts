import type { Assessment, AssessmentInput, Locale, TestQuestionType } from '../../api/types';

export interface OptionDraft {
  key: string;
  id: string | null;
  label: string;
  correct: boolean;
}

/** Une question en cours d'édition ; les nombres restent du texte tant qu'on les tape. */
export interface QuestionDraft {
  key: string;
  id: string | null;
  type: TestQuestionType;
  prompt: string;
  points: string;
  options: OptionDraft[];
  codeLanguage: string;
  starterCode: string;
}

export interface Draft {
  title: string;
  instructions: string;
  language: Locale;
  duration: string;
  passScore: string;
  questions: QuestionDraft[];
}

export const TYPES: TestQuestionType[] = ['SINGLE_CHOICE', 'MULTIPLE_CHOICE', 'CODE', 'OPEN'];
export const MAX_QUESTIONS = 50;
export const MAX_OPTIONS = 10;

export const isChoice = (type: TestQuestionType) => type === 'SINGLE_CHOICE' || type === 'MULTIPLE_CHOICE';

export const newOption = (): OptionDraft => ({ key: crypto.randomUUID(), id: null, label: '', correct: false });

export function newQuestion(type: TestQuestionType): QuestionDraft {
  return {
    key: crypto.randomUUID(),
    id: null,
    type,
    prompt: '',
    points: type === 'CODE' ? '5' : type === 'OPEN' ? '3' : '1',
    options: isChoice(type) ? [newOption(), newOption()] : [],
    codeLanguage: '',
    starterCode: '',
  };
}

/** Change le type en gardant l'énoncé ; un choix unique ne garde qu'une bonne réponse. */
export function withType(question: QuestionDraft, type: TestQuestionType): QuestionDraft {
  if (!isChoice(type)) return { ...question, type, options: [] };
  let options = question.options.length ? question.options : [newOption(), newOption()];
  if (type === 'SINGLE_CHOICE') {
    const first = options.findIndex((option) => option.correct);
    options = options.map((option, index) => ({ ...option, correct: index === first }));
  }
  return { ...question, type, options };
}

export const emptyDraft = (language: Locale): Draft => ({
  title: '',
  instructions: '',
  language,
  duration: '30',
  passScore: '60',
  questions: [newQuestion('SINGLE_CHOICE')],
});

export function toDraft(assessment: Assessment): Draft {
  return {
    title: assessment.title,
    instructions: assessment.instructions ?? '',
    language: assessment.language,
    duration: String(assessment.durationMinutes),
    passScore: assessment.passScore === null ? '' : String(assessment.passScore),
    questions: assessment.questions.map((question) => ({
      key: question.id,
      id: question.id,
      type: question.type,
      prompt: question.prompt,
      points: String(question.points),
      options: question.options.map((option) => ({ ...option, key: option.id })),
      codeLanguage: question.codeLanguage ?? '',
      starterCode: question.starterCode ?? '',
    })),
  };
}

const within = (value: string, min: number, max: number) => /^\d+$/.test(value) && +value >= min && +value <= max;

export type QuestionProblem = 'prompt' | 'points' | 'options' | 'correct';

export function questionProblems(question: QuestionDraft): QuestionProblem[] {
  const problems: QuestionProblem[] = [];
  if (!question.prompt.trim()) problems.push('prompt');
  if (!within(question.points, 1, 100)) problems.push('points');
  if (isChoice(question.type)) {
    if (question.options.length < 2 || question.options.some((option) => !option.label.trim())) {
      problems.push('options');
    }
    const correct = question.options.filter((option) => option.correct).length;
    if (question.type === 'SINGLE_CHOICE' ? correct !== 1 : correct === 0) problems.push('correct');
  }
  return problems;
}

export function draftProblems(draft: Draft) {
  return {
    title: !draft.title.trim(),
    duration: !within(draft.duration, 1, 240),
    passScore: draft.passScore !== '' && !within(draft.passScore, 1, 100),
    noQuestion: draft.questions.length === 0,
    questions: draft.questions.map(questionProblems),
  };
}

export function isValid(draft: Draft) {
  const problems = draftProblems(draft);
  return !(
    problems.title ||
    problems.duration ||
    problems.passScore ||
    problems.noQuestion ||
    problems.questions.some((list) => list.length)
  );
}

export const totalPoints = (draft: Draft) =>
  draft.questions.reduce((total, question) => total + (within(question.points, 1, 100) ? +question.points : 0), 0);

export function toInput(draft: Draft): AssessmentInput {
  return {
    title: draft.title.trim(),
    instructions: draft.instructions.trim() || null,
    language: draft.language,
    durationMinutes: +draft.duration,
    passScore: draft.passScore === '' ? null : +draft.passScore,
    questions: draft.questions.map((question) => ({
      id: question.id,
      type: question.type,
      prompt: question.prompt.trim(),
      points: +question.points,
      options: isChoice(question.type)
        ? question.options.map(({ id, label, correct }) => ({ id, label: label.trim(), correct }))
        : [],
      codeLanguage: question.type === 'CODE' ? question.codeLanguage.trim() || null : null,
      starterCode: question.type === 'CODE' && question.starterCode.trim() ? question.starterCode : null,
    })),
  };
}
