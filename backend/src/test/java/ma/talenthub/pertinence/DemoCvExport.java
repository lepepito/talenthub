package ma.talenthub.pertinence;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

/**
 * Regénère les CV du jeu de démonstration ({@code data/demo/}). Ce n'est pas un test : son nom
 * l'écarte de la suite ordinaire.
 *
 * <p>{@code mvn test -Dtest=DemoCvExport} écrit les fichiers et {@code candidats.json}. La graine et le
 * mois de référence sont fixés : le jeu ne change que si le générateur change.
 */
class DemoCvExport {

    private static final long SEED = 7;
    private static final int COUNT = 56;
    private static final YearMonth MONTH = YearMonth.of(2026, 12);

    @Test
    void export() throws IOException {
        Path demo = Path.of(System.getProperty("demo.dir", "../data/demo"));
        Path cvs = demo.resolve("cv");
        Files.createDirectories(cvs);
        List<Map<String, Object>> candidates = new ArrayList<>();
        for (CvCorpus.Person person : CvCorpus.generate(SEED, COUNT, MONTH, "example.com")) {
            String file = person.slug() + "." + person.format().name().toLowerCase();
            Files.write(cvs.resolve(file), CvRenderer.render(person));
            Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("fichier", file);
            entry.put("prenom", person.firstName());
            entry.put("genre", CvCorpus.female(person.firstName()) ? "FEMALE" : "MALE");
            entry.put("nom", person.lastName());
            entry.put("email", person.email());
            entry.put("telephone", person.phone());
            entry.put("ville", person.city());
            entry.put("profil", person.track().name());
            entry.put("moisExperience", person.months());
            entry.put("competences", person.skills());
            entry.put("francais", person.french());
            entry.put("pretentions", person.expectedSalary());
            entry.put("langueCv", person.language());
            candidates.add(entry);
        }
        String json = JsonMapper.builder().build().writerWithDefaultPrettyPrinter().writeValueAsString(candidates);
        Files.writeString(demo.resolve("candidats.json"), json + "\n", StandardCharsets.UTF_8);
    }
}
