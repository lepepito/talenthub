package ma.talenthub.billing.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.UUID;
import ma.talenthub.shared.Ids;

/** Alerte déjà envoyée : une seule par ressource, seuil et mois. */
@Entity
@Table(name = "quota_alert")
class QuotaAlert {

    @Id
    private UUID id = Ids.next();
    private UUID companyId;
    private String metric;
    private int level;
    private String period;
    private Instant createdAt;
    @Version
    private Long version;

    protected QuotaAlert() {
    }

    QuotaAlert(UUID companyId, String metric, int level, String period, Instant now) {
        this.companyId = companyId;
        this.metric = metric;
        this.level = level;
        this.period = period;
        this.createdAt = now;
    }
}
