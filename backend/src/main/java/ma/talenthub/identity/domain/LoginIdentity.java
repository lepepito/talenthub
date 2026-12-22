package ma.talenthub.identity.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PostLoad;
import jakarta.persistence.PostPersist;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import java.util.UUID;
import org.springframework.data.domain.Persistable;

/**
 * Index minimal « adresse e-mail → entreprise », consulté à la connexion, avant de connaître
 * l'entreprise. Il ne contient aucune autre donnée.
 */
@Entity
@Table(name = "login_identity")
public class LoginIdentity implements Persistable<String> {

    @Id
    private String email;
    private UUID userId;
    private UUID tenantId;
    @Transient
    private boolean isNew = true;

    protected LoginIdentity() {
    }

    public LoginIdentity(String email, UUID userId, UUID tenantId) {
        this.email = email;
        this.userId = userId;
        this.tenantId = tenantId;
    }

    @PostLoad
    @PostPersist
    void markStored() {
        isNew = false;
    }

    @Override
    public String getId() {
        return email;
    }

    @Override
    public boolean isNew() {
        return isNew;
    }

    public UUID getUserId() {
        return userId;
    }

    public UUID getTenantId() {
        return tenantId;
    }
}
