package ma.talenthub.search.domain;

import ma.talenthub.shared.jobs.JobQueue;
import ma.talenthub.shared.privacy.DataSubject;
import ma.talenthub.shared.privacy.Erasure;
import ma.talenthub.shared.privacy.PersonalData;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/** L'index est une copie : il n'apporte rien à l'export et doit oublier avec les autres. */
@Component
@Order(80)
class SearchData implements PersonalData {

    private final JobQueue jobs;

    SearchData(JobQueue jobs) {
        this.jobs = jobs;
    }

    @Override
    public String section() {
        return "recherche";
    }

    @Override
    public Object export(DataSubject subject) {
        return "Index de recherche : copie des rubriques ci-dessus, supprimée avec elles.";
    }

    @Override
    public void erase(DataSubject subject, Erasure reason) {
        // Après validation de l'effacement : la tâche constate que le profil n'existe plus et le retire.
        subject.profileIds().forEach(id -> IndexCandidateJob.enqueue(jobs, id));
    }
}
