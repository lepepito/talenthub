package ma.talenthub.portal.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import ma.talenthub.shared.persistence.TenantOwnedEntity;

/** Lien de connexion reçu par e-mail, ou session ouverte avec lui. */
@Entity
@Table(name = "candidate_access")
public class CandidateAccess extends TenantOwnedEntity {

    public enum Kind {
        LINK,
        SESSION
    }

    private UUID candidateId;
    @Enumerated(EnumType.STRING)
    private Kind kind;
    private String tokenHash;
    private Instant expiresAt;
    private Instant usedAt;

    protected CandidateAccess() {
    }

    CandidateAccess(UUID candidateId, Kind kind, String tokenHash, Instant expiresAt) {
        this.candidateId = candidateId;
        this.kind = kind;
        this.tokenHash = tokenHash;
        this.expiresAt = expiresAt;
    }

    boolean isValid(Instant now) {
        return usedAt == null && now.isBefore(expiresAt);
    }

    /** Un lien ne sert qu'une fois. */
    void use(Instant now) {
        usedAt = now;
    }

    UUID candidateId() {
        return candidateId;
    }

    Kind kind() {
        return kind;
    }
}
