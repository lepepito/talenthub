import { describe, expect, it } from 'vitest';
import { draftProblems, emptyDraft, isValid, newQuestion, toDraft, toInput, totalPoints, withType } from './draft';

const filled = () => {
  const draft = emptyDraft('fr');
  draft.title = 'Java';
  const [question] = draft.questions;
  question!.prompt = 'Quelle annotation ?';
  question!.options = question!.options.map((option, i) => ({ ...option, label: `R${i}`, correct: i === 1 }));
  return draft;
};

describe('le brouillon d’un test', () => {
  it('signale ce qui manque', () => {
    const problems = draftProblems(emptyDraft('fr'));
    expect(problems.title).toBe(true);
    expect(problems.questions[0]).toEqual(['prompt', 'options', 'correct']);
    expect(isValid(filled())).toBe(true);
  });

  it('exige une seule bonne réponse au choix unique', () => {
    const draft = filled();
    draft.questions[0]!.options = draft.questions[0]!.options.map((option) => ({ ...option, correct: true }));
    expect(draftProblems(draft).questions[0]).toEqual(['correct']);
    draft.questions[0] = withType(draft.questions[0]!, 'SINGLE_CHOICE');
    expect(draft.questions[0].options.filter((option) => option.correct)).toHaveLength(1);
    expect(isValid(draft)).toBe(true);
  });

  it('n’envoie que les champs du type choisi', () => {
    const draft = filled();
    draft.passScore = '';
    draft.questions.push({ ...newQuestion('CODE'), prompt: 'Écrire', starterCode: '   ' });
    expect(totalPoints(draft)).toBe(6);
    const input = toInput(draft);
    expect(input.passScore).toBeNull();
    expect(input.questions[1]).toMatchObject({ options: [], starterCode: null, codeLanguage: null, points: 5 });
  });

  it('reprend un test enregistré à l’identique', () => {
    const input = toInput(filled());
    const saved = {
      id: 'a',
      ...input,
      questions: input.questions.map((question, q) => ({
        ...question,
        id: `q${q}`,
        options: question.options.map((option, o) => ({ ...option, id: `o${o}` })),
      })),
    };
    expect(toInput(toDraft(saved)).questions[0]!.options.map((option) => option.correct)).toEqual([false, true]);
  });
});
