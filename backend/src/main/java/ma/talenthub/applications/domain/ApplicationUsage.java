package ma.talenthub.applications.domain;

import java.time.Instant;
import ma.talenthub.applications.ApplicationStatus;
import ma.talenthub.shared.quota.Metric;
import ma.talenthub.shared.quota.UsageSource;
import org.springframework.stereotype.Component;

/** Candidatures reçues depuis le début du mois, pour le quota du forfait (les doublons fusionnés exclus). */
@Component
class ApplicationUsage implements UsageSource {

    private final JobApplicationRepository applications;

    ApplicationUsage(JobApplicationRepository applications) {
        this.applications = applications;
    }

    @Override
    public Metric metric() {
        return Metric.APPLICATIONS;
    }

    @Override
    public long current(Instant monthStart) {
        return applications.countByAppliedAtGreaterThanEqualAndStatusNot(monthStart, ApplicationStatus.MERGED);
    }
}
