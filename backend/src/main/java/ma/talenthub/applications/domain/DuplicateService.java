package ma.talenthub.applications.domain;

import java.time.Clock;
import java.time.Instant;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import ma.talenthub.applications.ApplicationSource;
import ma.talenthub.applications.ApplicationStatus;
import ma.talenthub.applications.ApplicationsMerged;
import ma.talenthub.candidates.CandidateView;
import ma.talenthub.candidates.Candidates;
import ma.talenthub.candidates.DuplicateReason;
import ma.talenthub.candidates.PossibleDuplicate;
import ma.talenthub.compliance.Consents;
import ma.talenthub.messaging.Messaging;
import ma.talenthub.offers.OfferCatalog;
import ma.talenthub.offers.OfferView;
import ma.talenthub.shared.audit.AuditTrail;
import ma.talenthub.shared.persistence.RowJournal;
import ma.talenthub.shared.security.CurrentUser;
import ma.talenthub.shared.web.ApiException;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Doublons de candidats (B4) : un même candidat arrivé par deux canaux. La détection est
 * automatique, la fusion reste la décision d'un recruteur ; rien de l'historique n'est perdu.
 */
@Service
@Transactional
public class DuplicateService {

    public record Submission(UUID id, UUID offerId, String offerTitle, ApplicationStatus status,
            ApplicationSource source, Instant appliedAt) {
    }

    public record Profile(CandidateView candidate, List<DuplicateReason> reasons, List<Submission> applications) {
    }

    private final JobApplicationRepository applications;
    private final ApplicationEventRepository events;
    private final CandidateMergeRepository merges;
    private final RowJournal journal;
    private final StageRepository stages;
    private final Candidates candidates;
    private final Consents consents;
    private final Messaging messaging;
    private final OfferCatalog offers;
    private final AuditTrail audit;
    private final Clock clock;
    private final ApplicationEventPublisher publisher;

    DuplicateService(JobApplicationRepository applications, ApplicationEventRepository events,
            CandidateMergeRepository merges, RowJournal journal, StageRepository stages,
            Candidates candidates, Consents consents, Messaging messaging, OfferCatalog offers, AuditTrail audit,
            Clock clock, ApplicationEventPublisher publisher) {
        this.applications = applications;
        this.events = events;
        this.merges = merges;
        this.journal = journal;
        this.stages = stages;
        this.candidates = candidates;
        this.consents = consents;
        this.messaging = messaging;
        this.offers = offers;
        this.audit = audit;
        this.clock = clock;
        this.publisher = publisher;
    }

    @Transactional(readOnly = true)
    public List<Profile> of(UUID applicationId) {
        List<PossibleDuplicate> duplicates = candidates.possibleDuplicates(require(applicationId).getCandidateId());
        return duplicates.stream().map(duplicate -> {
            List<JobApplication> theirs = applications
                    .findByCandidateIdOrderByAppliedAtDesc(duplicate.candidate().id());
            Map<UUID, OfferView> byId = offers.byIds(theirs.stream().map(JobApplication::getOfferId).toList());
            return new Profile(duplicate.candidate(), duplicate.reasons(), theirs.stream()
                    .map(a -> new Submission(a.getId(), a.getOfferId(), byId.get(a.getOfferId()).title(),
                            a.getStatus(), a.getSource(), a.getAppliedAt()))
                    .toList());
        }).toList();
    }

    /** « Ce sont deux personnes différentes. » */
    public void dismiss(UUID applicationId, UUID otherCandidateId, CurrentUser user) {
        UUID candidate = require(applicationId).getCandidateId();
        candidates.dismissDuplicate(candidate, otherCandidateId, user.userId());
        audit.record("candidate.duplicate_dismissed", "candidate", candidate,
                Map.of("other", otherCandidateId.toString()));
    }

    /**
     * Réunit l'autre profil avec celui de cette candidature. Quand les deux avaient une candidature en
     * cours à la même offre, la plus avancée est gardée. Tout ce qui change est noté, pour pouvoir
     * annuler ({@link MergeHistory}).
     *
     * @return la candidature à afficher (celle gardée, si la candidature ouverte a été fermée)
     */
    public UUID merge(UUID applicationId, UUID otherCandidateId, CurrentUser user) {
        JobApplication current = require(applicationId);
        UUID kept = current.getCandidateId();
        if (candidates.possibleDuplicates(kept).stream()
                .noneMatch(d -> d.candidate().id().equals(otherCandidateId))) {
            throw ApiException.conflict("candidate.not_a_duplicate", "Ces profils ne sont pas signalés comme doublons");
        }
        List<JobApplication> mine = applications.findByCandidateIdOrderByAppliedAtDesc(kept);
        List<JobApplication> theirs = applications.findByCandidateIdOrderByAppliedAtDesc(otherCandidateId);
        Map<UUID, JobApplication> open = mine.stream().filter(JobApplication::isOpen)
                .collect(Collectors.toMap(JobApplication::getOfferId, Function.identity()));
        CandidateMerge record = merges.saveAndFlush(new CandidateMerge(kept, otherCandidateId, user.userId()));
        journal.start(record.getId());
        Map<UUID, UUID> closed = new LinkedHashMap<>();
        theirs.stream().filter(JobApplication::isOpen)
                .filter(a -> open.containsKey(a.getOfferId()))
                .forEach(a -> resolve(open.get(a.getOfferId()), a, closed, user));
        // Les fermetures d'abord : l'index « une candidature en cours par offre » l'exige.
        applications.flush();

        theirs.forEach(a -> a.reassignCandidate(kept));
        consents.reassign(otherCandidateId, kept);
        messaging.reassign(otherCandidateId, kept);
        candidates.merge(kept, otherCandidateId);
        journal.stop();
        record.closed(closed);
        audit.record("candidate.merged", "candidate", kept, Map.of("absorbed", otherCandidateId.toString()));
        return current.getStatus() == ApplicationStatus.MERGED ? current.getMergedInto() : current.getId();
    }

    private void resolve(JobApplication one, JobApplication other, Map<UUID, UUID> closed, CurrentUser user) {
        Map<UUID, Integer> positions = stages.findByOfferIdOrderByPosition(one.getOfferId()).stream()
                .collect(Collectors.toMap(Stage::getId, Stage::getPosition));
        // Une embauche l'emporte, puis l'étape la plus avancée, puis la première reçue.
        Comparator<JobApplication> progress = Comparator
                .<JobApplication, Boolean>comparing(a -> a.getStatus() == ApplicationStatus.HIRED)
                .thenComparing(a -> positions.getOrDefault(a.getStageId(), 0))
                .thenComparing(JobApplication::getAppliedAt, Comparator.reverseOrder());
        JobApplication winner = progress.compare(one, other) >= 0 ? one : other;
        JobApplication loser = winner == one ? other : one;
        loser.mergeInto(winner.getId(), clock.instant());
        closed.put(loser.getId(), winner.getId());
        events.save(new ApplicationEvent(winner.getId(), ApplicationEvent.Type.DUPLICATE_MERGED, user.userId(),
                Map.of("source", loser.getSource().name(), "appliedAt", loser.getAppliedAt().toString(),
                        "applicationId", loser.getId().toString())));
        events.save(new ApplicationEvent(loser.getId(), ApplicationEvent.Type.MERGED_INTO, user.userId(),
                Map.of("applicationId", winner.getId().toString())));
        publisher.publishEvent(new ApplicationsMerged(winner.getId(), loser.getId()));
    }

    private JobApplication require(UUID id) {
        return applications.findById(id)
                .orElseThrow(() -> ApiException.notFound("application.not_found", "Candidature introuvable"));
    }
}
