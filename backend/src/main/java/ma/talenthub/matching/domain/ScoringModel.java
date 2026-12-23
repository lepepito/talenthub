package ma.talenthub.matching.domain;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import ma.talenthub.offers.EducationLevel;
import ma.talenthub.offers.LanguageLevel;
import ma.talenthub.offers.LanguageRequirement;
import ma.talenthub.offers.OfferView;
import ma.talenthub.offers.Skill;
import ma.talenthub.offers.WorkMode;
import ma.talenthub.parsing.Cities;
import ma.talenthub.parsing.CvProfile;
import ma.talenthub.parsing.Referential;
import ma.talenthub.parsing.TextFolding;
import org.springframework.stereotype.Component;

/**
 * Modèle de score : une moyenne pondérée de critères explicites, chacun calculé par une règle
 * lisible. Aucun apprentissage sur les décisions passées, qui reproduirait leurs biais.
 */
@Component
class ScoringModel {

    /** À incrémenter à chaque changement de règle ou de poids : chaque score garde sa version. */
    static final int VERSION = 2;

    private static final int EXPERIENCE_WEIGHT = 4;
    private static final int EDUCATION_WEIGHT = 3;
    private static final int LANGUAGE_WEIGHT = 2;
    private static final int SALARY_WEIGHT = 2;
    private static final int TITLE_WEIGHT = 2;

    /** Métiers proches : un « ingénieur logiciel » répond en partie à une offre de développeur back-end. */
    private static final List<Set<String>> RELATED_ROLES = List.of(
            Set.of("software-engineer", "backend-developer", "frontend-developer", "fullstack-developer",
                    "mobile-developer"),
            Set.of("data-analyst", "data-scientist", "data-engineer"),
            Set.of("devops-engineer", "system-admin"),
            Set.of("financial-analyst", "accountant", "auditor"),
            Set.of("designer", "graphic-designer"));

    /**
     * Ce que la candidature apporte.
     *
     * @param text     texte du CV, ou {@code null} après une saisie manuelle
     * @param language langue du CV, ou {@code null}
     * @param city     ville du CV, à défaut celle saisie à la candidature
     */
    record Candidate(CvProfile profile, String text, String language, String city, Integer expectedSalary) {
    }

    private final Referential referential;

    ScoringModel(Referential referential) {
        this.referential = referential;
    }

    List<Criterion> evaluate(OfferView offer, Candidate candidate) {
        List<Criterion> criteria = new ArrayList<>();
        offer.skills().forEach(skill -> criteria.add(skill(skill, candidate)));
        experience(offer, candidate).ifPresent(criteria::add);
        education(offer, candidate).ifPresent(criteria::add);
        offer.languages().forEach(language -> criteria.add(language(language, candidate)));
        location(offer, candidate).ifPresent(criteria::add);
        salary(offer, candidate).ifPresent(criteria::add);
        title(offer, candidate).ifPresent(criteria::add);
        return criteria;
    }

    private Criterion skill(Skill wanted, Candidate candidate) {
        Optional<Referential.Skill> known = referential.skill(wanted.name());
        String id = known.map(Referential.Skill::id).orElse("custom:" + TextFolding.key(wanted.name()));
        List<CvProfile.SkillMention> mentions = candidate.profile().skills();
        Optional<CvProfile.SkillMention> named = mentions.stream().filter(m -> m.id().equals(id)).findFirst();
        // Une compétence hors référentiel est aussi cherchée telle qu'elle est écrite dans l'offre.
        boolean written = known.isEmpty() && candidate.text() != null
                && referential.mentions(candidate.text(), wanted.name());
        // Une autre compétence pratiquée peut aussi l'impliquer : « Spring Boot » répond à « Java ».
        Optional<CvProfile.SkillMention> via = known.isEmpty() ? Optional.empty() : mentions.stream()
                .filter(m -> referential.implied(m.id()).contains(id))
                .min(Comparator.comparing(CvProfile.SkillMention::basic));
        double ratio;
        String found = null;
        Criterion.Note note = null;
        if (written || named.isPresent() && !named.get().basic()) {
            ratio = 1;
            found = wanted.name();
        } else if (via.isPresent() && !via.get().basic()) {
            ratio = 1;
            found = via.get().name();
            note = Criterion.Note.IMPLIED;
        } else if (named.isPresent() || via.isPresent()) {
            ratio = 0.5;
            found = named.isPresent() ? wanted.name() : via.get().name();
            note = Criterion.Note.BASIC;
        } else {
            ratio = 0;
        }
        return new Criterion("skill:" + id, Criterion.Kind.SKILL, wanted.name(), wanted.weight(), wanted.required(),
                ratio, null, found, note);
    }

    private static Optional<Criterion> experience(OfferView offer, Candidate candidate) {
        if (offer.minExperienceYears() <= 0) {
            return Optional.empty();
        }
        Integer months = candidate.profile().experienceMonths();
        double ratio = months == null ? 0.5 : round(Math.min(1, months / (offer.minExperienceYears() * 12.0)));
        return Optional.of(new Criterion("experience", Criterion.Kind.EXPERIENCE, null, EXPERIENCE_WEIGHT, false,
                ratio, String.valueOf(offer.minExperienceYears() * 12), months == null ? null : months.toString(),
                months == null ? Criterion.Note.NOT_FOUND : null));
    }

    private static Optional<Criterion> education(OfferView offer, Candidate candidate) {
        EducationLevel wanted = offer.educationLevel();
        if (wanted == null || wanted == EducationLevel.NONE) {
            return Optional.empty();
        }
        EducationLevel level = candidate.profile().educationLevel();
        double ratio = level == null ? 0.5
                : level.compareTo(wanted) >= 0 ? 1 : level.ordinal() == wanted.ordinal() - 1 ? 0.5 : 0;
        return Optional.of(new Criterion("education", Criterion.Kind.EDUCATION, null, EDUCATION_WEIGHT, false, ratio,
                wanted.name(), level == null ? null : level.name(),
                level == null ? Criterion.Note.NOT_FOUND : null));
    }

    private static Criterion language(LanguageRequirement wanted, Candidate candidate) {
        Optional<CvProfile.LanguageSkill> spoken = candidate.profile().languages().stream()
                .filter(l -> l.code().equals(wanted.code()))
                .findFirst();
        double ratio;
        String found = null;
        Criterion.Note note = null;
        if (spoken.isEmpty()) {
            boolean written = wanted.code().equals(candidate.language());
            ratio = written ? 0.5 : 0;
            note = written ? Criterion.Note.CV_LANGUAGE : null;
        } else if (spoken.get().level() == null) {
            ratio = 0.5;
            note = Criterion.Note.LEVEL_UNKNOWN;
        } else {
            LanguageLevel level = spoken.get().level();
            found = level.name();
            ratio = level.compareTo(wanted.level()) >= 0 ? 1
                    : level.ordinal() == wanted.level().ordinal() - 1 ? 0.5 : 0;
        }
        return new Criterion("language:" + wanted.code(), Criterion.Kind.LANGUAGE, wanted.code(), LANGUAGE_WEIGHT,
                wanted.required(), ratio, wanted.level().name(), found, note);
    }

    private static Optional<Criterion> location(OfferView offer, Candidate candidate) {
        if (offer.city() == null || offer.city().isBlank() || offer.workMode() == WorkMode.REMOTE) {
            return Optional.empty();
        }
        String city = candidate.city();
        Double ratio = null;
        Criterion.Note note = null;
        if (city != null && !city.isBlank()) {
            if (Cities.same(city, offer.city())) {
                ratio = 1.0;
            } else if (Cities.sameArea(city, offer.city())) {
                ratio = 0.75;
                note = Criterion.Note.SAME_AREA;
            } else {
                ratio = 0.0;
            }
        }
        int weight = offer.workMode() == WorkMode.HYBRID ? 1 : 2;
        return Optional.of(new Criterion("location", Criterion.Kind.LOCATION, null, weight, false, ratio,
                offer.city(), city == null || city.isBlank() ? null : Cities.canonical(city), note));
    }

    private static Optional<Criterion> salary(OfferView offer, Candidate candidate) {
        if (offer.salaryMax() == null) {
            return Optional.empty();
        }
        Integer expected = candidate.expectedSalary();
        Double ratio = expected == null ? null
                : expected <= offer.salaryMax() ? 1.0 : expected <= offer.salaryMax() * 1.1 ? 0.5 : 0.0;
        return Optional.of(new Criterion("salary", Criterion.Kind.SALARY, null, SALARY_WEIGHT, false, ratio,
                offer.salaryMax().toString(), expected == null ? null : expected.toString(), null));
    }

    private Optional<Criterion> title(OfferView offer, Candidate candidate) {
        Optional<Referential.Role> wanted = referential.role(offer.title());
        if (wanted.isEmpty()) {
            return Optional.empty();
        }
        CvProfile profile = candidate.profile();
        String titles = Stream.concat(Stream.ofNullable(profile.headline()),
                        profile.experiences().stream().map(CvProfile.Experience::title).filter(t -> t != null))
                .collect(Collectors.joining("\n"));
        Double ratio = null;
        String found = null;
        Criterion.Note note = null;
        if (!titles.isBlank()) {
            Set<String> roles = referential.rolesIn(titles);
            String id = wanted.get().id();
            if (roles.contains(id)) {
                ratio = 1.0;
                found = wanted.get().name();
            } else if (RELATED_ROLES.stream().anyMatch(f -> f.contains(id) && roles.stream().anyMatch(f::contains))) {
                ratio = 0.5;
                note = Criterion.Note.RELATED_ROLE;
                found = titles.lines().findFirst().orElse(null);
            } else {
                ratio = 0.0;
                found = titles.lines().findFirst().orElse(null);
            }
        }
        return Optional.of(new Criterion("title", Criterion.Kind.TITLE, null, TITLE_WEIGHT, false, ratio,
                wanted.get().name(), found, note));
    }

    private static double round(double value) {
        return Math.round(value * 100) / 100.0;
    }
}
