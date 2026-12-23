package ma.talenthub.identity.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import ma.talenthub.identity.CompanyType;
import ma.talenthub.identity.CompanyView;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** Entreprise cliente (le « locataire »). Table globale : elle n'appartient à personne d'autre. */
@Entity
@Table(name = "company")
public class Company {

    @Id
    private UUID id;
    private String name;
    private String slug;
    @Enumerated(EnumType.STRING)
    private CompanyType type;
    private String defaultLocale;
    private String timezone;
    private String brandColor;
    private String careerDomain;
    private String careerIntro;
    private int retentionMonths;
    private String careerLocales;
    @JdbcTypeCode(SqlTypes.JSON)
    private Map<String, String> careerTranslations = new LinkedHashMap<>();
    private String logoKey;
    private String logoType;
    private boolean equityQuestionnaire;
    private Instant createdAt;
    @Version
    private Long version;

    protected Company() {
    }

    public Company(UUID id, String name, String slug, CompanyType type, String defaultLocale, String timezone,
            Instant createdAt) {
        this.id = id;
        this.name = name;
        this.slug = slug;
        this.type = type;
        this.defaultLocale = defaultLocale;
        this.timezone = timezone;
        this.brandColor = "#1F5C4A";
        this.retentionMonths = 24;
        this.createdAt = createdAt;
    }

    public void update(String name, String defaultLocale, String timezone, String brandColor, String careerDomain,
            String careerIntro, int retentionMonths, List<String> careerLocales,
            Map<String, String> careerTranslations, boolean equityQuestionnaire) {
        this.name = name;
        this.defaultLocale = defaultLocale;
        this.timezone = timezone;
        this.brandColor = brandColor;
        this.careerDomain = careerDomain;
        this.careerIntro = careerIntro;
        this.retentionMonths = retentionMonths;
        this.careerLocales = careerLocales.isEmpty() ? null : String.join(",", careerLocales);
        this.careerTranslations = new LinkedHashMap<>(careerTranslations);
        this.equityQuestionnaire = equityQuestionnaire;
    }

    public void setLogo(String logoKey, String logoType) {
        this.logoKey = logoKey;
        this.logoType = logoType;
    }

    public String getLogoKey() {
        return logoKey;
    }

    public CompanyView toView() {
        return new CompanyView(id, name, slug, type, defaultLocale, timezone, brandColor, careerDomain, careerIntro,
                retentionMonths, careerLocales == null ? List.of() : List.of(careerLocales.split(",")),
                Map.copyOf(careerTranslations), logoType, equityQuestionnaire, version == null ? 0 : version);
    }

    public UUID getId() {
        return id;
    }
}
