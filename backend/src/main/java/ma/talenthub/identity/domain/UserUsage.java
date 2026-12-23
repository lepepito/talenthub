package ma.talenthub.identity.domain;

import java.time.Instant;
import ma.talenthub.shared.quota.Metric;
import ma.talenthub.shared.quota.UsageSource;
import org.springframework.stereotype.Component;

/** Comptes actifs de l'équipe, pour le quota du forfait. */
@Component
class UserUsage implements UsageSource {

    private final UserAccountRepository users;

    UserUsage(UserAccountRepository users) {
        this.users = users;
    }

    @Override
    public Metric metric() {
        return Metric.USERS;
    }

    @Override
    public long current(Instant monthStart) {
        return users.countByActiveTrue();
    }
}
