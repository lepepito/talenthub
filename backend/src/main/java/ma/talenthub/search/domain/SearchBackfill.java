package ma.talenthub.search.domain;

import java.util.Map;
import java.util.UUID;
import ma.talenthub.candidates.Candidates;
import ma.talenthub.identity.CompanyDirectory;
import ma.talenthub.shared.jobs.JobQueue;
import ma.talenthub.shared.tenant.TenantContext;
import ma.talenthub.shared.tenant.TenantScope;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Remplit les index neufs : première installation, moteur vidé, ou nouveau schéma. La base reste la
 * référence, rien n'est perdu.
 */
@Component
@Profile("worker")
class SearchBackfill {

    private static final Logger log = LoggerFactory.getLogger(SearchBackfill.class);

    private final CompanyDirectory companies;
    private final CandidateIndex index;
    private final JobQueue jobs;
    private final TenantScope tenantScope;
    private final Candidates candidates;

    SearchBackfill(CompanyDirectory companies, CandidateIndex index, JobQueue jobs, TenantScope tenantScope,
            Candidates candidates) {
        this.companies = companies;
        this.index = index;
        this.jobs = jobs;
        this.tenantScope = tenantScope;
        this.candidates = candidates;
    }

    @SchedulerLock(name = "search-backfill", lockAtMostFor = "PT10M")
    @Scheduled(initialDelayString = "PT15S", fixedDelayString = "PT5M")
    void run() {
        for (UUID company : companies.allCompanyIds()) {
            try {
                TenantContext.run(company, () -> {
                    // Pas d'index vide pour une entreprise sans candidats : le moteur en limite le nombre.
                    if (!index.exists()
                            && tenantScope.execute(company, () -> candidates.searchableAfter(null, 1)).isEmpty()) {
                        return;
                    }
                    if (!index.filled()) {
                        tenantScope.run(company, () -> jobs.enqueue(ReindexJob.TYPE, Map.of()));
                        index.markFilled();
                    }
                });
            } catch (RuntimeException e) {
                // Moteur de recherche pas encore prêt : on réessaie au prochain passage.
                log.warn("Index de recherche indisponible : {}", e.getMessage());
                return;
            }
        }
    }
}
