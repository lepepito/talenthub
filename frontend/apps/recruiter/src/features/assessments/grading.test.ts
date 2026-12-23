import { describe, expect, it } from 'vitest';
import type { Question } from '../../api/types';
import { gradesToSend, parsePoints } from './grading';

const question = (id: string, points: number): Question => ({
  id,
  type: 'OPEN',
  prompt: '?',
  points,
  options: [],
  codeLanguage: null,
  starterCode: null,
});

describe('la saisie des notes', () => {
  it('accepte la virgule et refuse les notes trop hautes', () => {
    expect(parsePoints('2,5', 4)).toBe(2.5);
    expect(parsePoints('', 4)).toBeNull();
    expect(parsePoints('5', 4)).toBe('invalid');
    expect(parsePoints('-1', 4)).toBe('invalid');
  });

  it('n’envoie que les questions notées', () => {
    const questions = [question('a', 2), question('b', 3)];
    expect(gradesToSend(questions, { a: '2' }, { a: ' Bien ' })).toEqual([{ questionId: 'a', points: 2, comment: 'Bien' }]);
    expect(gradesToSend(questions, { a: '9' }, {})).toBeNull();
  });
});
