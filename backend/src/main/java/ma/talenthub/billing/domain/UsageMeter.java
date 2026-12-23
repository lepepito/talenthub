package ma.talenthub.billing.domain;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import ma.talenthub.identity.CompanyDirectory;
import ma.talenthub.shared.quota.Metric;
import ma.talenthub.shared.quota.UsageSource;
import ma.talenthub.shared.tenant.TenantContext;
import org.springframework.stereotype.Component;

/** Utilisation de l'entreprise courante, et sa date du jour (dans son fuseau horaire). */
@Component
class UsageMeter {

    private final Map<Metric, UsageSource> sources = new EnumMap<>(Metric.class);
    private final CompanyDirectory companies;
    private final Clock clock;

    UsageMeter(List<UsageSource> sources, CompanyDirectory companies, Clock clock) {
        sources.forEach(source -> this.sources.put(source.metric(), source));
        this.companies = companies;
        this.clock = clock;
    }

    ZoneId zone() {
        return ZoneId.of(companies.get(TenantContext.require()).timezone());
    }

    LocalDate today() {
        return LocalDate.now(clock.withZone(zone()));
    }

    long current(Metric metric) {
        return sources.get(metric).current(today().withDayOfMonth(1).atStartOfDay(zone()).toInstant());
    }
}
