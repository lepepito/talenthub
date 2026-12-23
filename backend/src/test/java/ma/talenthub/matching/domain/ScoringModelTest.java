package ma.talenthub.matching.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import ma.talenthub.offers.EducationLevel;
import ma.talenthub.offers.LanguageLevel;
import ma.talenthub.offers.LanguageRequirement;
import ma.talenthub.offers.OfferView;
import ma.talenthub.offers.Skill;
import ma.talenthub.offers.WorkMode;
import ma.talenthub.parsing.CvProfile;
import ma.talenthub.parsing.ReferentialFixture;
import org.junit.jupiter.api.Test;

class ScoringModelTest {

    private final ScoringModel model = new ScoringModel(ReferentialFixture.load());

    @Test
    void aSkillImpliedByAnotherOneCounts() {
        Criterion java = evaluate(offer(List.of(new Skill("Java", 5, true))),
                candidate(profile().skills("spring-boot", "Spring Boot").build())).get("skill:java");

        assertThat(java.ratio()).isEqualTo(1);
        assertThat(java.note()).isEqualTo(Criterion.Note.IMPLIED);
        assertThat(java.found()).isEqualTo("Spring Boot");
    }

    @Test
    void aMissingRequiredSkillIsUnmetButAnOptionalOneIsNot() {
        Map<String, Criterion> criteria = evaluate(
                offer(List.of(new Skill("Kubernetes", 4, true), new Skill("Docker", 2, false))),
                candidate(profile().build()));

        assertThat(criteria.get("skill:kubernetes").unmet()).isTrue();
        assertThat(criteria.get("skill:docker").unmet()).isFalse();
    }

    @Test
    void aSkillOnlyDiscoveredCountsHalfAndIsFlagged() {
        CvProfile profile = new CvProfile(null, null, null, null, null, null, null, 0, null, List.of(), List.of(),
                List.of(new CvProfile.SkillMention("spring-boot", "Spring Boot", "Spring Boot", -1, -1, true)),
                List.of());

        Criterion java = evaluate(offer(List.of(new Skill("Java", 5, true))), candidate(profile)).get("skill:java");

        assertThat(java.ratio()).isEqualTo(0.5);
        assertThat(java.note()).isEqualTo(Criterion.Note.BASIC);
        assertThat(java.unmet()).isTrue();
    }

    @Test
    void aSkillOutsideTheReferentialIsSearchedInTheCvText() {
        Criterion skill = evaluate(offer(List.of(new Skill("Sage X3", 3, true))),
                new ScoringModel.Candidate(profile().build(), "Paramétrage de Sage X3 et formation.", "fr", null, null))
                .get("skill:custom:sage x3");

        assertThat(skill.ratio()).isEqualTo(1);
    }

    @Test
    void experienceIsProportional() {
        OfferView offer = offer(List.of(), 4, EducationLevel.NONE, List.of(), null);

        assertThat(evaluate(offer, candidate(profile().experience(12).build())).get("experience").ratio())
                .isEqualTo(0.25);
    }

    @Test
    void aCvThatSaysNothingDoesNotScoreAsIfItMetTheRequirement() {
        OfferView offer = offer(List.of(), 4, EducationLevel.BAC5, List.of(), "Safi");

        Map<String, Criterion> criteria = evaluate(offer, candidate(profile().build()));

        assertThat(criteria.get("experience").ratio()).isEqualTo(0.5);
        assertThat(criteria.get("experience").note()).isEqualTo(Criterion.Note.NOT_FOUND);
        assertThat(criteria.get("education").ratio()).isEqualTo(0.5);
        // La ville n'est pas un mérite : inconnue, elle n'est pas comptée.
        assertThat(criteria.get("location").ratio()).isNull();
    }

    @Test
    void oneEducationLevelBelowCountsHalf() {
        OfferView offer = offer(List.of(), 0, EducationLevel.BAC5, List.of(), null);

        assertThat(evaluate(offer, candidate(profile().education(EducationLevel.BAC3).build()))
                .get("education").ratio()).isEqualTo(0.5);
        assertThat(evaluate(offer, candidate(profile().education(EducationLevel.BAC2).build()))
                .get("education").ratio()).isZero();
    }

    @Test
    void aLanguageThatIsNotStatedDoesNotFlagWhenTheCvIsWrittenInIt() {
        OfferView offer = offer(List.of(), 0, EducationLevel.NONE,
                List.of(new LanguageRequirement("fr", LanguageLevel.B2, true),
                        new LanguageRequirement("en", LanguageLevel.C1, true)), null);

        Map<String, Criterion> criteria = evaluate(offer, candidate(profile().build()));

        assertThat(criteria.get("language:fr").note()).isEqualTo(Criterion.Note.CV_LANGUAGE);
        assertThat(criteria.get("language:fr").unmet()).isFalse();
        assertThat(criteria.get("language:en").ratio()).isZero();
        assertThat(criteria.get("language:en").unmet()).isTrue();
    }

    @Test
    void theSameMetropolitanAreaAlmostCounts() {
        OfferView offer = offer(List.of(), 0, EducationLevel.NONE, List.of(), "Rabat");

        assertThat(evaluate(offer, candidate("سلا", profile().build())).get("location").ratio()).isEqualTo(0.75);
        assertThat(evaluate(offer, candidate("rabat", profile().build())).get("location").ratio()).isEqualTo(1);
        assertThat(evaluate(offer, candidate("Casa", profile().build())).get("location").ratio()).isZero();
    }

    @Test
    void aRelatedJobTitleCountsHalf() {
        Criterion title = evaluate(offer(List.of()), candidate(profile().headline("Ingénieur logiciel").build()))
                .get("title");

        assertThat(title.ratio()).isEqualTo(0.5);
        assertThat(title.note()).isEqualTo(Criterion.Note.RELATED_ROLE);
    }

    @Test
    void theScoreIgnoresUnknownCriteriaAndAppliesCorrections() {
        MatchScore score = new MatchScore(UUID.randomUUID());
        score.compute(List.of(criterion("a", 3, 1.0), criterion("b", 1, 0.0), criterion("c", 5, null)), 1,
                Instant.now());

        assertThat(score.getScore()).isEqualTo(75);

        score.correct("b", new ScoreCorrection(1, "vu en entretien", UUID.randomUUID(), Instant.now()));

        assertThat(score.getScore()).isEqualTo(100);
        assertThat(score.getComputedScore()).isEqualTo(75);
    }

    @Test
    void aRecruiterJudgementDecidesTheFlag() {
        MatchScore score = new MatchScore(UUID.randomUUID());
        score.compute(List.of(new Criterion("language:en", Criterion.Kind.LANGUAGE, "en", 2, true, 0.5, "B2", null,
                Criterion.Note.LEVEL_UNKNOWN)), 1, Instant.now());

        assertThat(score.unmet()).isEmpty();

        score.correct("language:en", new ScoreCorrection(0, null, UUID.randomUUID(), Instant.now()));

        assertThat(score.unmet()).hasSize(1);
    }

    private Map<String, Criterion> evaluate(OfferView offer, ScoringModel.Candidate candidate) {
        return model.evaluate(offer, candidate).stream()
                .collect(Collectors.toMap(Criterion::key, Function.identity()));
    }

    private static Criterion criterion(String key, int weight, Double ratio) {
        return new Criterion(key, Criterion.Kind.SKILL, key, weight, false, ratio, null, null, null);
    }

    private static ScoringModel.Candidate candidate(CvProfile profile) {
        return new ScoringModel.Candidate(profile, "", "fr", null, null);
    }

    private static ScoringModel.Candidate candidate(String city, CvProfile profile) {
        return new ScoringModel.Candidate(profile, "", "fr", city, null);
    }

    private static OfferView offer(List<Skill> skills) {
        return offer(skills, 0, EducationLevel.NONE, List.of(), null);
    }

    private static OfferView offer(List<Skill> skills, int years, EducationLevel education,
            List<LanguageRequirement> languages, String city) {
        return new OfferView(UUID.randomUUID(), "dev", "Développeur back-end", null, null, "fr", Map.of(), null, city,
                "MA", WorkMode.ONSITE, null, null, null, null, "MAD", null, false, years, education, skills,
                languages, List.of(), null, null, null, null, null, null, null, null, null, 0);
    }

    private static Builder profile() {
        return new Builder();
    }

    private static final class Builder {
        private String headline;
        private Integer months;
        private EducationLevel education;
        private List<CvProfile.SkillMention> skills = List.of();

        Builder headline(String value) {
            headline = value;
            return this;
        }

        Builder experience(int value) {
            months = value;
            return this;
        }

        Builder education(EducationLevel value) {
            education = value;
            return this;
        }

        Builder skills(String id, String name) {
            skills = List.of(new CvProfile.SkillMention(id, name, name, -1, -1, false));
            return this;
        }

        CvProfile build() {
            return new CvProfile(null, null, null, null, null, headline, months, 0, education, List.of(), List.of(),
                    skills, List.of());
        }
    }
}
