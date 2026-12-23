package ma.talenthub.candidates.domain;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import ma.talenthub.shared.jobs.JobQueue;
import ma.talenthub.shared.privacy.DataFile;
import ma.talenthub.shared.privacy.DataSubject;
import ma.talenthub.shared.privacy.Erasure;
import ma.talenthub.shared.privacy.PersonalData;
import ma.talenthub.shared.storage.FileStorage;
import ma.talenthub.shared.storage.StorageDeletionJob;
import ma.talenthub.shared.web.ApiException;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/** Fiche, profils réunis et documents d'un candidat. */
@Component
@Order(10)
class CandidateData implements PersonalData {

    record Fiche(String prenom, String nom, String email, String telephone, String ville, String langue,
            Instant creeeLe, Instant derniereActiviteLe) {
    }

    record Document(String type, String nomDuFichier, long taille, Instant deposeLe) {
    }

    private final CandidateRepository candidates;
    private final CandidateDocumentRepository documents;
    private final DuplicateDismissalRepository dismissals;
    private final FileStorage storage;
    private final JobQueue jobs;
    private final Clock clock;

    CandidateData(CandidateRepository candidates, CandidateDocumentRepository documents,
            DuplicateDismissalRepository dismissals, FileStorage storage, JobQueue jobs, Clock clock) {
        this.candidates = candidates;
        this.documents = documents;
        this.dismissals = dismissals;
        this.storage = storage;
        this.jobs = jobs;
        this.clock = clock;
    }

    /** La personne est la fiche conservée, avec tous les profils qu'elle a absorbés. */
    @Override
    public DataSubject complete(DataSubject subject) {
        Candidate candidate = candidates.findById(subject.candidateId())
                .orElseThrow(() -> ApiException.notFound("candidate.not_found", "Candidat introuvable"));
        UUID kept = candidate.getMergedInto() == null ? candidate.getId() : candidate.getMergedInto();
        Set<UUID> profiles = new LinkedHashSet<>(subject.profileIds());
        profiles.add(kept);
        candidates.findByMergedInto(kept).forEach(c -> profiles.add(c.getId()));
        return new DataSubject(kept, profiles, subject.applicationIds());
    }

    @Override
    public String section() {
        return "identite";
    }

    @Override
    public Object export(DataSubject subject) {
        List<Fiche> profiles = candidates.findAllById(subject.profileIds()).stream().map(c -> {
            var contact = c.contact();
            return new Fiche(contact.firstName(), contact.lastName(), contact.email(), contact.phone(),
                    contact.city(), contact.locale(), c.getCreatedAt(), c.lastActivityAt());
        }).toList();
        List<Document> files = documentsOf(subject).stream()
                .map(CandidateDocument::toView)
                .map(d -> new Document(d.kind().name(), d.filename(), d.size(), d.uploadedAt()))
                .toList();
        return Map.of("fiches", profiles, "documents", files);
    }

    @Override
    public List<DataFile> files(DataSubject subject) {
        List<DataFile> files = new ArrayList<>();
        for (CandidateDocument document : documentsOf(subject)) {
            files.add(new DataFile("documents/" + (files.size() + 1) + "-" + document.filename(),
                    storage.get(document.storageKey())));
        }
        return files;
    }

    @Override
    public Optional<Instant> lastActivity(DataSubject subject) {
        return candidates.findAllById(subject.profileIds()).stream()
                .map(Candidate::lastActivityAt)
                .max(Instant::compareTo);
    }

    @Override
    public void erase(DataSubject subject, Erasure reason) {
        List<String> keys = new ArrayList<>();
        for (CandidateDocument document : documentsOf(subject)) {
            keys.add(document.storageKey());
            documents.delete(document);
        }
        // La base détache ces CV des candidatures et supprime leurs analyses.
        documents.flush();
        dismissals.deleteByFirstCandidateIdInOrSecondCandidateIdIn(subject.profileIds(), subject.profileIds());
        candidates.findAllById(subject.profileIds()).forEach(c -> c.anonymize(clock.instant()));
        if (!keys.isEmpty()) {
            // Les fichiers ne sont retirés qu'une fois l'effacement validé en base.
            jobs.enqueue(StorageDeletionJob.TYPE, Map.of("keys", keys));
        }
    }

    private List<CandidateDocument> documentsOf(DataSubject subject) {
        return subject.profileIds().stream()
                .flatMap(id -> documents.findByCandidateIdOrderByCreatedAtDesc(id).stream())
                .toList();
    }
}
