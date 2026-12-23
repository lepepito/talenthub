package ma.talenthub.offers;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public record OfferView(UUID id, String slug, String title, String summary, String description, String language,
        Map<String, Translation> translations, String department, String city, String country, WorkMode workMode,
        ContractType contractType, Integer durationMonths, Integer salaryMin, Integer salaryMax,
        String salaryCurrency, SalaryPeriod salaryPeriod, boolean salaryPublic, int minExperienceYears,
        EducationLevel educationLevel, List<Skill> skills, List<LanguageRequirement> languages,
        List<ScreeningQuestion> questions, OfferStatus status, Instant publishedAt, LocalDate closesOn,
        Instant closedAt, UUID recruiterId, UUID managerId, UUID clientId, Instant createdAt, Instant updatedAt,
        long version) {
}
