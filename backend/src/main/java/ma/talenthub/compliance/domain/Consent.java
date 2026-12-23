package ma.talenthub.compliance.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import ma.talenthub.compliance.ConsentPurpose;
import ma.talenthub.compliance.ConsentView;
import ma.talenthub.shared.persistence.TenantOwnedEntity;

@Entity
@Table(name = "consent")
public class Consent extends TenantOwnedEntity {

    private UUID candidateId;
    private UUID applicationId;
    @Enumerated(EnumType.STRING)
    private ConsentPurpose purpose;
    private String textVersion;
    private String locale;
    private String ip;
    private Instant grantedAt;
    private Instant withdrawnAt;

    protected Consent() {
    }

    Consent(UUID candidateId, UUID applicationId, ConsentPurpose purpose, String textVersion, String locale, String ip,
            Instant grantedAt) {
        this.candidateId = candidateId;
        this.applicationId = applicationId;
        this.purpose = purpose;
        this.textVersion = textVersion;
        this.locale = locale;
        this.ip = ip;
        this.grantedAt = grantedAt;
    }

    void moveTo(UUID candidate) {
        this.candidateId = candidate;
    }

    void withdraw(Instant at) {
        if (withdrawnAt == null) {
            withdrawnAt = at;
        }
    }

    /** À l'effacement des données : la preuve du consentement reste, sans l'adresse réseau. */
    void eraseProof(Instant at) {
        this.ip = null;
        withdraw(at);
    }

    UUID candidateId() {
        return candidateId;
    }

    ConsentPurpose purpose() {
        return purpose;
    }

    boolean active() {
        return withdrawnAt == null;
    }

    String ip() {
        return ip;
    }

    ConsentView toView() {
        return new ConsentView(getId(), purpose, applicationId, textVersion, locale, grantedAt, withdrawnAt);
    }
}
