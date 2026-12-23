package ma.talenthub.offers.domain;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import ma.talenthub.offers.ContractType;
import ma.talenthub.offers.EducationLevel;
import ma.talenthub.offers.LanguageRequirement;
import ma.talenthub.offers.SalaryPeriod;
import ma.talenthub.offers.ScreeningQuestion;
import ma.talenthub.offers.Skill;
import ma.talenthub.offers.Translation;
import ma.talenthub.offers.WorkMode;

/** Contenu saisi par le recruteur pour créer ou modifier une offre. */
public record OfferData(
        @NotBlank @Size(max = 150) String title,
        @Size(max = 300) String summary,
        @Size(max = 20000) String description,
        @NotNull @Pattern(regexp = "fr|ar|en") String language,
        Map<@Pattern(regexp = "fr|ar|en") String, @Valid Translation> translations,
        @Size(max = 80) String department,
        @Size(max = 80) String city,
        @Pattern(regexp = "[A-Z]{2}") String country,
        @NotNull WorkMode workMode,
        @NotNull ContractType contractType,
        @Min(1) @Max(120) Integer durationMonths,
        @Min(0) @Max(100_000_000) Integer salaryMin,
        @Min(0) @Max(100_000_000) Integer salaryMax,
        @Pattern(regexp = "[A-Z]{3}") String salaryCurrency,
        SalaryPeriod salaryPeriod,
        boolean salaryPublic,
        @Min(0) @Max(50) int minExperienceYears,
        EducationLevel educationLevel,
        @Size(max = 30) List<@Valid Skill> skills,
        @Size(max = 10) List<@Valid LanguageRequirement> languages,
        @Size(max = 10) List<@Valid ScreeningQuestion> questions,
        LocalDate closesOn,
        UUID recruiterId,
        UUID managerId,
        UUID clientId,
        Long version) {
}
