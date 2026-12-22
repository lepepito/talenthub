package ma.talenthub.identity.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PostLoad;
import jakarta.persistence.PostPersist;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import java.time.Instant;
import java.util.UUID;
import ma.talenthub.shared.Ids;
import org.springframework.data.domain.Persistable;

/** Jeton de rafraîchissement : seule son empreinte SHA-256 est stockée. */
@Entity
@Table(name = "refresh_token")
public class RefreshToken implements Persistable<UUID> {

    @Id
    private UUID id;
    private UUID familyId;
    private UUID userId;
    private UUID tenantId;
    private String tokenHash;
    private Instant expiresAt;
    private Instant revokedAt;
    private UUID replacedBy;
    private Instant createdAt;
    @Transient
    private boolean isNew = true;

    protected RefreshToken() {
    }

    public RefreshToken(UUID familyId, UUID userId, UUID tenantId, String tokenHash, Instant now, Instant expiresAt) {
        this.id = Ids.next();
        this.familyId = familyId;
        this.userId = userId;
        this.tenantId = tenantId;
        this.tokenHash = tokenHash;
        this.createdAt = now;
        this.expiresAt = expiresAt;
    }

    public void rotate(Instant now, UUID successor) {
        this.revokedAt = now;
        this.replacedBy = successor;
    }

    @PostLoad
    @PostPersist
    void markStored() {
        isNew = false;
    }

    @Override
    public UUID getId() {
        return id;
    }

    @Override
    public boolean isNew() {
        return isNew;
    }

    public UUID getFamilyId() {
        return familyId;
    }

    public UUID getUserId() {
        return userId;
    }

    public UUID getTenantId() {
        return tenantId;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public Instant getRevokedAt() {
        return revokedAt;
    }

    public UUID getReplacedBy() {
        return replacedBy;
    }
}
