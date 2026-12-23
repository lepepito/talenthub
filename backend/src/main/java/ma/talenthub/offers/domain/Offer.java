package ma.talenthub.offers.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import ma.talenthub.offers.ContractType;
import ma.talenthub.offers.EducationLevel;
import ma.talenthub.offers.LanguageRequirement;
import ma.talenthub.offers.OfferStatus;
import ma.talenthub.offers.OfferView;
import ma.talenthub.offers.SalaryPeriod;
import ma.talenthub.offers.ScreeningQuestion;
import ma.talenthub.offers.Skill;
import ma.talenthub.offers.Translation;
import ma.talenthub.offers.WorkMode;
import ma.talenthub.shared.persistence.TenantOwnedEntity;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "offer")
public class Offer extends TenantOwnedEntity {

    private String slug;
    private String title;
    private String summary;
    private String description;
    private String language;
    @JdbcTypeCode(SqlTypes.JSON)
    private Map<String, Translation> translations = new LinkedHashMap<>();
    private String department;
    private String city;
    private String country;
    @Enumerated(EnumType.STRING)
    private WorkMode workMode;
    @Enumerated(EnumType.STRING)
    private ContractType contractType;
    private Integer durationMonths;
    private Integer salaryMin;
    private Integer salaryMax;
    private String salaryCurrency;
    @Enumerated(EnumType.STRING)
    private SalaryPeriod salaryPeriod;
    private boolean salaryPublic;
    private int minExperienceYears;
    @Enumerated(EnumType.STRING)
    private EducationLevel educationLevel;
    @JdbcTypeCode(SqlTypes.JSON)
    private List<Skill> skills = new ArrayList<>();
    @JdbcTypeCode(SqlTypes.JSON)
    private List<LanguageRequirement> languages = new ArrayList<>();
    @JdbcTypeCode(SqlTypes.JSON)
    private List<ScreeningQuestion> questions = new ArrayList<>();
    @Enumerated(EnumType.STRING)
    private OfferStatus status;
    private Instant publishedAt;
    private LocalDate closesOn;
    private Instant closedAt;
    private UUID recruiterId;
    private UUID managerId;
    /** Pour un cabinet, le client pour qui il recrute. */
    private UUID clientId;
    private Instant updatedAt;

    protected Offer() {
    }

    Offer(String slug) {
        this.slug = slug;
        this.status = OfferStatus.DRAFT;
    }

    /** Applique le contenu saisi, déjà contrôlé et normalisé par le service. */
    void write(OfferData data, Instant at) {
        this.title = data.title();
        this.summary = data.summary();
        this.description = data.description();
        this.language = data.language();
        this.translations = new LinkedHashMap<>(data.translations());
        this.department = data.department();
        this.city = data.city();
        this.country = data.country();
        this.workMode = data.workMode();
        this.contractType = data.contractType();
        this.durationMonths = data.durationMonths();
        this.salaryMin = data.salaryMin();
        this.salaryMax = data.salaryMax();
        this.salaryCurrency = data.salaryCurrency();
        this.salaryPeriod = data.salaryPeriod();
        this.salaryPublic = data.salaryPublic();
        this.minExperienceYears = data.minExperienceYears();
        this.educationLevel = data.educationLevel();
        this.skills = new ArrayList<>(data.skills());
        this.languages = new ArrayList<>(data.languages());
        this.questions = new ArrayList<>(data.questions());
        this.closesOn = data.closesOn();
        this.recruiterId = data.recruiterId();
        this.managerId = data.managerId();
        this.clientId = data.clientId();
        this.updatedAt = at;
    }

    void publish(Instant at) {
        this.status = OfferStatus.PUBLISHED;
        this.publishedAt = at;
        this.closedAt = null;
        this.updatedAt = at;
    }

    void close(Instant at) {
        this.status = OfferStatus.CLOSED;
        this.closedAt = at;
        this.updatedAt = at;
    }

    void archive(Instant at) {
        this.status = OfferStatus.ARCHIVED;
        this.updatedAt = at;
    }

    public OfferStatus getStatus() {
        return status;
    }

    public String getSlug() {
        return slug;
    }

    public LocalDate getClosesOn() {
        return closesOn;
    }

    public UUID getManagerId() {
        return managerId;
    }

    public Instant getPublishedAt() {
        return publishedAt;
    }

    public OfferView toView() {
        return new OfferView(getId(), slug, title, summary, description, language, translations, department, city,
                country, workMode, contractType, durationMonths, salaryMin, salaryMax, salaryCurrency, salaryPeriod,
                salaryPublic, minExperienceYears, educationLevel, skills, languages, questions, status, publishedAt,
                closesOn, closedAt, recruiterId, managerId, clientId, getCreatedAt(), updatedAt, revision());
    }
}
