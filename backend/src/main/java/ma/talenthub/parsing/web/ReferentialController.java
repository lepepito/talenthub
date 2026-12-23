package ma.talenthub.parsing.web;

import java.util.Comparator;
import java.util.List;
import ma.talenthub.parsing.Referential;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Compétences connues, proposées à la saisie pour que l'offre et les CV emploient les mêmes noms. */
@RestController
@Profile("api")
@RequestMapping("/api/v1/referential")
class ReferentialController {

    record SkillOption(String id, String name, List<String> synonyms) {
    }

    private final List<SkillOption> skills;

    ReferentialController(Referential referential) {
        this.skills = referential.skills().stream()
                .map(s -> new SkillOption(s.id(), s.name(), s.synonyms()))
                .sorted(Comparator.comparing(SkillOption::name, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    /** Liste commune à toutes les entreprises : elle ne contient aucune donnée d'entreprise. */
    @GetMapping("/skills")
    List<SkillOption> skills() {
        return skills;
    }
}
