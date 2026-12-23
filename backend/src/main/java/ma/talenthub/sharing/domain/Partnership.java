package ma.talenthub.sharing.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.EnumSet;
import java.util.Set;
import java.util.UUID;
import ma.talenthub.shared.Ids;

/**
 * Lien entre le compte d'un cabinet et celui d'un client. Il appartient aux deux : la base le montre à
 * l'un comme à l'autre, et à eux seuls.
 */
@Entity
@Table(name = "agency_partnership")
public class Partnership {

    public enum Status {
        /** Le client n'a pas encore répondu. */
        INVITED,
        ACTIVE,
        DECLINED,
        ENDED;

        static final Set<Status> OPEN = EnumSet.of(INVITED, ACTIVE);
    }

    @Id
    private UUID id = Ids.next();
    private UUID agencyId;
    private UUID clientId;
    private UUID contactId;
    @Enumerated(EnumType.STRING)
    private Status status;
    private Instant createdAt;
    private Instant updatedAt;
    @Version
    private Long version;

    protected Partnership() {
    }

    Partnership(UUID agencyId, UUID clientId, UUID contactId, Instant now) {
        this.agencyId = agencyId;
        this.clientId = clientId;
        this.contactId = contactId;
        this.status = Status.INVITED;
        this.createdAt = now;
        this.updatedAt = now;
    }

    void move(Status next, Instant now) {
        this.status = next;
        this.updatedAt = now;
    }

    public UUID getId() {
        return id;
    }

    public UUID getAgencyId() {
        return agencyId;
    }

    public UUID getClientId() {
        return clientId;
    }

    public UUID getContactId() {
        return contactId;
    }

    public Status getStatus() {
        return status;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
