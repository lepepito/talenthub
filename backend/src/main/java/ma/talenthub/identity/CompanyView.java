package ma.talenthub.identity;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * @param careerLocales      langues choisies pour le site carrière ; vide : déduites des offres
 * @param careerTranslations texte d'accueil par langue ; {@code careerIntro} sert dans la langue par défaut
 * @param logoType           type du logo, ou {@code null} sans logo
 * @param equityQuestionnaire le formulaire de candidature propose le questionnaire d'équité (C6)
 */
public record CompanyView(UUID id, String name, String slug, CompanyType type, String defaultLocale, String timezone,
        String brandColor, String careerDomain, String careerIntro, int retentionMonths, List<String> careerLocales,
        Map<String, String> careerTranslations, String logoType, boolean equityQuestionnaire, long version) {

    public boolean hasLogo() {
        return logoType != null;
    }
}
