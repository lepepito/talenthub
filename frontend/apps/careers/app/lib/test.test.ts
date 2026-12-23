import { describe, expect, it } from 'vitest';
import { formatRemaining, timeWarning, toAnswers, unanswered } from './test';
import type { TakingQuestion } from './types';

const question = (id: string, type: TakingQuestion['type'], starterCode: string | null = null): TakingQuestion => ({
  id,
  type,
  prompt: '?',
  points: 1,
  options: [],
  codeLanguage: null,
  starterCode,
});

describe('toAnswers', () => {
  it('garde une entrée pour chaque question, même vide', () => {
    const form = new FormData();
    form.append('question', 'choice:q1');
    form.append('question', 'choice:q2');
    form.append('question', 'text:q3');
    form.append('choice.q2', 'a');
    form.append('choice.q2', 'b');
    expect(toAnswers(form)).toEqual({
      q1: { choices: [], text: null },
      q2: { choices: ['a', 'b'], text: null },
      q3: { choices: [], text: '' },
    });
  });
});

describe('unanswered', () => {
  it('compte les questions sans réponse, code de départ compris', () => {
    const questions = [
      question('q1', 'SINGLE_CHOICE'),
      question('q2', 'OPEN'),
      question('q3', 'CODE', 'int f() {\n}'),
    ];
    expect(
      unanswered(questions, {
        q1: { choices: ['a'], text: null },
        q2: { choices: [], text: '   ' },
        q3: { choices: [], text: 'int f() {\r\n}' },
      }),
    ).toBe(2);
  });
});

describe('le temps restant', () => {
  it('s’affiche en minutes puis en heures', () => {
    expect(formatRemaining(872_000)).toBe('14:32');
    expect(formatRemaining(3_900_000)).toBe('1:05:00');
    expect(formatRemaining(-500)).toBe('0:00');
  });

  it('annonce les paliers utiles', () => {
    expect(timeWarning(700_000, 1_200_000)).toBeNull();
    expect(timeWarning(590_000, 1_200_000)).toBe('ten');
    expect(timeWarning(290_000, 1_200_000)).toBe('five');
    expect(timeWarning(280_000, 300_000)).toBeNull();
    expect(timeWarning(20_000, 300_000)).toBe('thirty');
    expect(timeWarning(0, 300_000)).toBeNull();
  });
});
