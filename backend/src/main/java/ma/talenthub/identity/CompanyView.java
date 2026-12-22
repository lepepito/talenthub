package ma.talenthub.identity;

import java.util.UUID;

public record CompanyView(UUID id, String name, String slug, CompanyType type, String defaultLocale, String timezone,
        String brandColor, String careerDomain, String careerIntro, int retentionMonths) {
}
