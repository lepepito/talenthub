package ma.talenthub.identity.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.UUID;
import ma.talenthub.identity.CompanyType;
import ma.talenthub.identity.CompanyView;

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
            String careerIntro, int retentionMonths) {
        this.name = name;
        this.defaultLocale = defaultLocale;
        this.timezone = timezone;
        this.brandColor = brandColor;
        this.careerDomain = careerDomain;
        this.careerIntro = careerIntro;
        this.retentionMonths = retentionMonths;
    }

    public CompanyView toView() {
        return new CompanyView(id, name, slug, type, defaultLocale, timezone, brandColor, careerDomain, careerIntro,
                retentionMonths);
    }

    public UUID getId() {
        return id;
    }
}
