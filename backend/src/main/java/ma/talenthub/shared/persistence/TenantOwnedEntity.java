package ma.talenthub.shared.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Id;
import jakarta.persistence.MappedSuperclass;
import jakarta.persistence.Version;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import ma.talenthub.shared.Ids;
import org.hibernate.annotations.TenantId;

/**
 * Base des entités appartenant à une entreprise. {@code @TenantId} : Hibernate remplit la colonne
 * à l'insertion et filtre automatiquement toutes les requêtes.
 */
@MappedSuperclass
public abstract class TenantOwnedEntity {

    @Id
    private UUID id = Ids.next();

    @TenantId
    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Version
    private Long version;

    @Column(nullable = false, updatable = false)
    private Instant createdAt = Instant.now().truncatedTo(ChronoUnit.MICROS);

    public UUID getId() {
        return id;
    }

    public UUID getTenantId() {
        return tenantId;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    /**
     * Version pour le verrouillage optimiste : change à chaque modification enregistrée.
     * Pas de préfixe « get » : Spring Data lirait l'accesseur à la place du champ et ne
     * reconnaîtrait plus une entité neuve (elle serait fusionnée au lieu d'être persistée).
     */
    public long revision() {
        return version == null ? 0 : version;
    }

    @Override
    public boolean equals(Object other) {
        return this == other || (other instanceof TenantOwnedEntity entity && id.equals(entity.id));
    }

    @Override
    public int hashCode() {
        return id.hashCode();
    }
}
