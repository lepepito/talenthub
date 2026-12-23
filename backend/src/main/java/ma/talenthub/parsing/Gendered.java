package ma.talenthub.parsing;

import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Ramène au masculin les mots qui désignent la personne (« développeuse », « élève ingénieure »,
 * « مطورة »). Sans cela, un intitulé ou un diplôme écrit au féminin serait moins bien reconnu, et le
 * score moins bon à parcours égal (C6).
 */
public final class Gendered {

    private static final Map<String, String> FORMS = new HashMap<>();

    static {
        forms("developpeuse developpeur", "programmeuse programmeur", "ingenieure ingenieur",
                "technicienne technicien", "specialisee specialise", "etudiante etudiant",
                "apprentie apprenti", "administratrice administrateur", "integratrice integrateur",
                "conceptrice concepteur", "directrice directeur", "gerante gerant", "cheffe chef",
                "chargee charge", "coordinatrice coordinateur", "superviseuse superviseur",
                "conductrice conducteur", "conseillere conseiller", "testeuse testeur",
                "auditrice auditeur", "controleuse controleur", "acheteuse acheteur", "vendeuse vendeur",
                "commerciale commercial", "collaboratrice collaborateur", "recruteuse recruteur",
                "consultante consultant", "assistante assistant", "agente agent",
                "electromecanicienne electromecanicien", "teleconseillere teleconseiller",
                "teleoperatrice teleoperateur", "operatrice operateur", "formatrice formateur",
                "redactrice redacteur", "animatrice animateur", "chercheuse chercheur",
                "enseignante enseignant", "professeure professeur", "debutante debutant",
                "avancee avance", "professionnelle professionnel", "experimentee experimente",
                "diplomee diplome", "certifiee certifie", "laureate laureat",
                "مطورة مطور", "مهندسة مهندس", "محاسبة محاسب", "مسؤولة مسؤول", "مديرة مدير",
                "رئيسة رئيس", "محللة محلل", "مندوبة مندوب", "عالمة عالم", "مختبرة مختبر", "طالبة طالب",
                "متدربة متدرب");
    }

    /** Un article arabe peut précéder : « المهندسة » devient « المهندس ». */
    private static final Pattern WORD = Pattern.compile(
            "(?<![\\p{L}])(ال)?(" + String.join("|", FORMS.keySet()) + ")(?![\\p{L}])");

    private Gendered() {
    }

    private static void forms(String... pairs) {
        for (String pair : pairs) {
            String[] words = pair.split(" ");
            FORMS.put(TextFolding.fold(words[0]), TextFolding.fold(words[1]));
        }
    }

    /** Sur un texte déjà plié par {@link TextFolding}. */
    public static String neutral(String folded) {
        return WORD.matcher(folded).replaceAll(match -> Matcher.quoteReplacement(
                (match.group(1) == null ? "" : match.group(1)) + FORMS.get(match.group(2))));
    }
}
