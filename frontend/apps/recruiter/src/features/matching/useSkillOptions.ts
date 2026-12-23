import { useMemo } from 'react';
import { useSkillsQuery } from '../../api/api';
import { fold } from '../applications/filter';

/** Compétences du référentiel ; taper un synonyme (« postgres ») propose le nom retenu. */
export function useSkillOptions() {
  const { data } = useSkillsQuery();
  return useMemo(() => {
    const searchable = new Map((data ?? []).map((skill) => [skill.name, fold([skill.name, ...skill.synonyms].join(' | '))]));
    return {
      names: [...searchable.keys()],
      filterOptions: (options: string[], { inputValue }: { inputValue: string }) => {
        const typed = fold(inputValue).trim();
        return options.filter((name) => (searchable.get(name) ?? fold(name)).includes(typed)).slice(0, 30);
      },
    };
  }, [data]);
}
