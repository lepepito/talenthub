package ma.talenthub.search.domain;

import java.util.List;
import ma.talenthub.applications.ApplicationReceived;
import ma.talenthub.applications.Applications;
import ma.talenthub.applications.ApplicationsMerged;
import ma.talenthub.candidates.CandidatesMerged;
import ma.talenthub.candidates.CandidatesSplit;
import ma.talenthub.candidates.ProfileUpdated;
import ma.talenthub.parsing.CvAnalyzed;
import ma.talenthub.shared.jobs.JobQueue;
import ma.talenthub.talent.CandidateLabelsChanged;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/** Demande une mise à jour de l'index quand ce qu'on sait d'un candidat change. */
@Component
class SearchListener {

    private final Applications applications;
    private final CandidateIndexer indexer;
    private final JobQueue jobs;

    SearchListener(Applications applications, CandidateIndexer indexer, JobQueue jobs) {
        this.applications = applications;
        this.indexer = indexer;
        this.jobs = jobs;
    }

    @EventListener
    void onApplication(ApplicationReceived event) {
        IndexCandidateJob.enqueue(jobs, event.candidateId());
    }

    @EventListener
    void onCvAnalyzed(CvAnalyzed event) {
        applications.byDocument(event.documentId()).stream()
                .map(a -> a.candidateId())
                .distinct()
                .forEach(id -> IndexCandidateJob.enqueue(jobs, id));
    }

    @EventListener
    void onApplicationsMerged(ApplicationsMerged event) {
        indexer.candidatesOf(List.of(event.keptApplicationId(), event.mergedApplicationId())).stream()
                .distinct()
                .forEach(id -> IndexCandidateJob.enqueue(jobs, id));
    }

    @EventListener
    void onProfileUpdated(ProfileUpdated event) {
        IndexCandidateJob.enqueue(jobs, event.candidateId());
    }

    @EventListener
    void onLabelsChanged(CandidateLabelsChanged event) {
        IndexCandidateJob.enqueue(jobs, event.candidateId());
    }

    @EventListener
    void onCandidatesMerged(CandidatesMerged event) {
        IndexCandidateJob.enqueue(jobs, event.keptId());
        IndexCandidateJob.enqueue(jobs, event.absorbedId());
    }

    @EventListener
    void onCandidatesSplit(CandidatesSplit event) {
        IndexCandidateJob.enqueue(jobs, event.keptId());
        IndexCandidateJob.enqueue(jobs, event.restoredId());
    }
}
