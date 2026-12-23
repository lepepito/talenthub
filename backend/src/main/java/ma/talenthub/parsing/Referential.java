package ma.talenthub.parsing;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * Référentiel des compétences et des intitulés de poste, avec leurs synonymes (C2). « JS »,
 * « javascript » et « ECMAScript » désignent la même compétence ; une compétence peut en impliquer
 * d'autres (Spring Boot implique Spring et Java).
 */
@Component
public class Referential {

    /**
     * @param synonyms un synonyme écrit avec une majuscule (« Go », « Oracle ») est un mot ambigu :
     *                 il n'est reconnu qu'avec cette casse, dans la rubrique des compétences
     * @param exclude  expressions où le synonyme ne désigne pas la compétence (« régression logistique »)
     */
    public record Skill(String id, String name, List<String> synonyms, List<String> implies, List<String> exclude) {

        public Skill {
            implies = implies == null ? List.of() : implies;
            exclude = exclude == null ? List.of() : exclude;
        }
    }

    public record Role(String id, String name, List<String> synonyms) {
    }

    /**
     * Occurrence d'une compétence dans un texte.
     *
     * @param basic le texte ne la cite que comme une notion, jamais comme une pratique
     */
    public record Match(Skill skill, String term, int start, int end, boolean basic) {
    }

    private record Compiled(Skill skill, Pattern common, Pattern ambiguous, List<Pattern> exclusions) {
    }

    private record CompiledRole(Role role, Pattern pattern) {
    }

    private final List<Skill> skills;
    private final List<Compiled> compiled;
    private final List<CompiledRole> roles;
    private final Map<String, Skill> byId = new HashMap<>();
    private final Map<String, Skill> byName = new HashMap<>();

    Referential(JsonMapper json) {
        skills = load(json, "referential/skills.json", new TypeReference<List<Skill>>() {
        });
        for (Skill skill : skills) {
            byId.put(skill.id(), skill);
        }
        for (Skill skill : skills) {
            byName.put(TextFolding.key(skill.name()), skill);
            skill.synonyms().forEach(s -> byName.putIfAbsent(TextFolding.key(s), skill));
        }
        compiled = skills.stream().map(s -> {
            List<String> common = s.synonyms().stream().filter(t -> !isAmbiguous(t)).toList();
            List<String> ambiguous = s.synonyms().stream().filter(Referential::isAmbiguous).toList();
            return new Compiled(s, common.isEmpty() ? null : words(common, false),
                    ambiguous.isEmpty() ? null : words(ambiguous, true),
                    s.exclude().stream().map(e -> words(List.of(e), false)).toList());
        }).toList();
        roles = load(json, "referential/jobs.json", new TypeReference<List<Role>>() {
        }).stream().map(r -> new CompiledRole(r, words(r.synonyms().stream()
                .map(s -> Gendered.neutral(TextFolding.fold(s)))
                .toList(), false))).toList();
    }

    public List<Skill> skills() {
        return skills;
    }

    public Optional<Skill> byId(String id) {
        return Optional.ofNullable(byId.get(id));
    }

    /** Compétence désignée par un nom saisi librement (dans une offre, par exemple). */
    public Optional<Skill> skill(String name) {
        return Optional.ofNullable(byName.get(TextFolding.key(name)));
    }

    /** Tout ce que la possession d'une compétence implique, elle exclue. */
    public Set<String> implied(String id) {
        Set<String> result = new LinkedHashSet<>();
        Deque<String> pending = new ArrayDeque<>(byId(id).map(Skill::implies).orElse(List.of()));
        while (!pending.isEmpty()) {
            String next = pending.pop();
            if (result.add(next)) {
                pending.addAll(byId(next).map(Skill::implies).orElse(List.of()));
            }
        }
        result.remove(id);
        return result;
    }

    /**
     * Pour chaque compétence du référentiel présente dans le texte, sa première occurrence comme
     * compétence pratiquée, à défaut sa première occurrence comme notion.
     *
     * @param text     texte du CV, tel quel
     * @param sections intervalles des rubriques de compétences, seuls lieux où chercher les noms ambigus
     */
    public List<Match> find(String text, List<int[]> sections) {
        String folded = TextFolding.fold(text);
        List<Match> matches = new ArrayList<>();
        for (Compiled entry : compiled) {
            Optional<Match> match = first(entry, entry.common(), folded, folded, text, null);
            if (match.isEmpty() || match.get().basic()) {
                Optional<Match> ambiguous = first(entry, entry.ambiguous(), text, folded, text, sections);
                if (ambiguous.isPresent() && (match.isEmpty() || !ambiguous.get().basic())) {
                    match = ambiguous;
                }
            }
            match.ifPresent(matches::add);
        }
        matches.sort(Comparator.comparingInt(Match::start));
        return matches;
    }

    /** Vrai si le texte contient le terme, entier (pour une compétence absente du référentiel). */
    public boolean mentions(String text, String term) {
        return words(List.of(term), false).matcher(TextFolding.fold(text)).find();
    }

    /** Métier désigné par un intitulé : le synonyme le plus long l'emporte. */
    public Optional<Role> role(String title) {
        String folded = Gendered.neutral(TextFolding.fold(title));
        Role best = null;
        int length = 0;
        for (CompiledRole entry : roles) {
            Matcher matcher = entry.pattern().matcher(folded);
            while (matcher.find()) {
                if (matcher.end() - matcher.start() > length) {
                    best = entry.role();
                    length = matcher.end() - matcher.start();
                }
            }
        }
        return Optional.ofNullable(best);
    }

    /** Tous les métiers cités dans un texte (les rubriques d'expérience d'un CV). */
    public Set<String> rolesIn(String text) {
        String folded = Gendered.neutral(TextFolding.fold(text));
        return roles.stream()
                .filter(r -> r.pattern().matcher(folded).find())
                .map(r -> r.role().id())
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    /**
     * Première occurrence admise, les pratiques avant les notions ; {@code sections} restreint la
     * recherche quand il n'est pas nul.
     */
    private static Optional<Match> first(Compiled entry, Pattern pattern, String searched, String folded,
            String text, List<int[]> sections) {
        if (pattern == null) {
            return Optional.empty();
        }
        Matcher matcher = pattern.matcher(searched);
        Match notion = null;
        while (matcher.find()) {
            int start = matcher.start();
            int end = matcher.end();
            boolean outside = sections != null && sections.stream().noneMatch(s -> start >= s[0] && end <= s[1]);
            if (!outside && !excluded(entry, folded, start, end)) {
                boolean basic = SkillLevel.basic(folded, start, end);
                Match match = new Match(entry.skill(), text.substring(start, end), start, end, basic);
                if (!basic) {
                    return Optional.of(match);
                }
                notion = notion == null ? match : notion;
            }
        }
        return Optional.ofNullable(notion);
    }

    private static boolean isAmbiguous(String synonym) {
        return synonym.chars().anyMatch(Character::isUpperCase);
    }

    private static boolean excluded(Compiled entry, String folded, int start, int end) {
        for (Pattern exclusion : entry.exclusions()) {
            Matcher matcher = exclusion.matcher(folded);
            while (matcher.find()) {
                if (matcher.start() <= start && matcher.end() >= end) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * Expression qui reconnaît l'un des termes comme mot entier. « + » et « # » font partie des
     * mots : « C » n'est pas trouvé dans « C++ » ni « C# ».
     */
    static Pattern words(List<String> terms, boolean caseSensitive) {
        String alternatives = terms.stream()
                .map(t -> caseSensitive ? t : TextFolding.fold(t))
                .sorted(Comparator.comparingInt(String::length).reversed())
                .map(t -> Pattern.compile("\\s+").splitAsStream(t).map(Pattern::quote)
                        .collect(Collectors.joining("\\s+")))
                .collect(Collectors.joining("|"));
        return Pattern.compile("(?<![\\p{L}\\p{N}+#])(?:" + alternatives + ")(?![\\p{L}\\p{N}+#])");
    }

    private static <T> T load(JsonMapper json, String path, TypeReference<T> type) {
        try (InputStream in = new ClassPathResource(path).getInputStream()) {
            return json.readValue(in, type);
        } catch (IOException e) {
            throw new IllegalStateException("Référentiel illisible : " + path, e);
        }
    }
}
