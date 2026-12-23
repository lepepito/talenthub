package ma.talenthub.offers.web;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import ma.talenthub.offers.ContractType;
import ma.talenthub.offers.EducationLevel;
import ma.talenthub.offers.LanguageRequirement;
import ma.talenthub.offers.OfferView;
import ma.talenthub.offers.QuestionType;
import ma.talenthub.offers.SalaryPeriod;
import ma.talenthub.offers.Skill;
import ma.talenthub.offers.Translation;
import ma.talenthub.offers.WorkMode;

/** Ce que le site carrière montre : jamais les critères éliminatoires ni les pondérations. */
final class PublicOffers {

    private PublicOffers() {
    }

    record Summary(String slug, String title, String summary, String department, String city, String country,
            WorkMode workMode, ContractType contractType, Instant publishedAt, LocalDate closesOn) {
    }

    record Salary(Integer min, Integer max, String currency, SalaryPeriod period) {
    }

    record Question(UUID id, String label, QuestionType type, List<String> options, boolean required) {
    }

    record Detail(String slug, String title, String summary, String description, String language,
            List<String> languages, String department, String city, String country, WorkMode workMode,
            ContractType contractType, Integer durationMonths, Salary salary, int minExperienceYears,
            EducationLevel educationLevel, List<String> skills, List<LanguageRequirement> requiredLanguages,
            List<Question> questions, Instant publishedAt, LocalDate closesOn, boolean acceptingApplications) {
    }

    static Summary summary(OfferView offer, String locale) {
        Translation text = translation(offer, locale);
        return new Summary(offer.slug(), text.title(), text.summary(), offer.department(), offer.city(),
                offer.country(), offer.workMode(), offer.contractType(), offer.publishedAt(), offer.closesOn());
    }

    static Detail detail(OfferView offer, String locale, boolean acceptingApplications) {
        Translation text = translation(offer, locale);
        String language = offer.translations().containsKey(locale) ? locale : offer.language();
        List<String> available = new ArrayList<>(List.of(offer.language()));
        available.addAll(offer.translations().keySet());
        boolean hasSalary = offer.salaryPublic() && (offer.salaryMin() != null || offer.salaryMax() != null);
        return new Detail(offer.slug(), text.title(), text.summary(), text.description(), language, available,
                offer.department(), offer.city(), offer.country(), offer.workMode(), offer.contractType(),
                offer.durationMonths(),
                hasSalary
                        ? new Salary(offer.salaryMin(), offer.salaryMax(), offer.salaryCurrency(), offer.salaryPeriod())
                        : null,
                offer.minExperienceYears(), offer.educationLevel(),
                offer.skills().stream().map(Skill::name).toList(), offer.languages(),
                offer.questions().stream()
                        .map(q -> new Question(q.id(), q.label(), q.type(), q.options(), q.required()))
                        .toList(),
                offer.publishedAt(), offer.closesOn(), acceptingApplications);
    }

    private static Translation translation(OfferView offer, String locale) {
        Translation translated = locale == null ? null : offer.translations().get(locale);
        return translated != null ? translated : new Translation(offer.title(), offer.summary(), offer.description());
    }
}
