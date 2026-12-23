package ma.talenthub.identity.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import ma.talenthub.shared.persistence.TenantOwnedEntity;

/** Clé d'un partenaire : seule son empreinte SHA-256 est stockée. */
@Entity
@Table(name = "api_key")
public class ApiKey extends TenantOwnedEntity {

    private String name;
    private String channel;
    private String hint;
    private String keyHash;
    private UUID createdBy;
    private Instant lastUsedAt;
    private Instant revokedAt;

    protected ApiKey() {
    }

    ApiKey(String name, String channel, String hint, String keyHash, UUID createdBy) {
        this.name = name;
        this.channel = channel;
        this.hint = hint;
        this.keyHash = keyHash;
        this.createdBy = createdBy;
    }

    void used(Instant at) {
        this.lastUsedAt = at;
    }

    void revoke(Instant at) {
        this.revokedAt = at;
    }

    boolean revoked() {
        return revokedAt != null;
    }

    String getName() {
        return name;
    }

    String getChannel() {
        return channel;
    }

    String getHint() {
        return hint;
    }

    UUID getCreatedBy() {
        return createdBy;
    }

    Instant getLastUsedAt() {
        return lastUsedAt;
    }

    Instant getRevokedAt() {
        return revokedAt;
    }
}
