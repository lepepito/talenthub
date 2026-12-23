package ma.talenthub.applications.domain;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;
import ma.talenthub.candidates.Candidates;
import ma.talenthub.candidates.CandidatesSplit;
import ma.talenthub.shared.audit.AuditTrail;
import ma.talenthub.identity.UserDirectory;
import ma.talenthub.identity.UserView;
import ma.talenthub.shared.persistence.RowJournal;
import ma.talenthub.shared.security.CurrentUser;
import ma.talenthub.shared.web.ApiException;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Annulation d'une fusion de doublons : les deux fiches et leurs candidatures reprennent l'état d'avant,
 * sauf ce qui a été modifié depuis. Plusieurs fusions d'une même fiche s'annulent de la plus récente à
 * la plus ancienne.
 */
@Service
@Transactional
public class MergeHistory {

    /** Pourquoi une fusion ne peut pas être annulée pour l'instant. */
    public enum Blocker {
        LATER_MERGE,
        ERASED
    }

    public record Merge(UUID id, UUID profileId, Instant mergedAt, String mergedBy, Blocker blocker) {
    }

    /** @param keptAsChanged éléments laissés tels quels parce qu'ils ont changé depuis la fusion */
    public record Undone(int restored, int keptAsChanged) {
    }

    private final CandidateMergeRepository merges;
    private final JobApplicationRepository applications;
    private final ApplicationEventRepository events;
    private final Candidates candidates;
    private final UserDirectory users;
    private final RowJournal journal;
    private final AuditTrail audit;
    private final Clock clock;
    private final ApplicationEventPublisher publisher;

    MergeHistory(CandidateMergeRepository merges, JobApplicationRepository applications,
            ApplicationEventRepository events, Candidates candidates, UserDirectory users, RowJournal journal,
            AuditTrail audit, Clock clock, ApplicationEventPublisher publisher) {
        this.merges = merges;
        this.applications = applications;
        this.events = events;
        this.candidates = candidates;
        this.users = users;
        this.journal = journal;
        this.audit = audit;
        this.clock = clock;
        this.publisher = publisher;
    }

    /** Les fusions qui ont fait la fiche de cette candidature, la plus récente d'abord. */
    @Transactional(readOnly = true)
    public List<Merge> of(UUID applicationId) {
        List<CandidateMerge> history = merges
                .findByKeptIdAndUndoneAtIsNullOrderByCreatedAtDesc(candidateOf(applicationId));
        Map<UUID, UserView> people = users.byIds(history.stream().map(CandidateMerge::mergedBy).toList());
        return history.stream()
                .map(m -> new Merge(m.getId(), m.absorbedId(), m.getCreatedAt(),
                        Optional.ofNullable(people.get(m.mergedBy())).map(UserView::fullName).orElse(null),
                        blocker(m).orElse(null)))
                .toList();
    }

    /** @param differentPeople ne plus proposer ces deux profils comme doublons */
    public Undone undo(UUID applicationId, UUID mergeId, boolean differentPeople, CurrentUser user) {
        UUID keptId = candidateOf(applicationId);
        CandidateMerge merge = merges.findById(mergeId)
                .filter(m -> m.keptId().equals(keptId))
                .orElseThrow(() -> ApiException.notFound("merge.not_found", "Fusion introuvable"));
        if (merge.undone()) {
            throw ApiException.conflict("merge.already_undone", "Cette fusion est déjà annulée");
        }
        blocker(merge).ifPresent(blocker -> {
            throw switch (blocker) {
                case LATER_MERGE -> ApiException.conflict("merge.later_first",
                        "Annulez d'abord les fusions faites après celle-ci");
                case ERASED -> ApiException.conflict("candidate.anonymized",
                        "Les données de ce candidat ont été effacées");
            };
        });
        UUID absorbedId = merge.absorbedId();
        Map<UUID, UUID> closed = merge.closedApplications();
        RowJournal.Reverted reverted;
        try {
            reverted = journal.revert(mergeId);
        } catch (DataIntegrityViolationException e) {
            throw ApiException.conflict("merge.conflict",
                    "Des données enregistrées depuis la fusion empêchent de l'annuler");
        }
        journal.forget(mergeId);
        // Le journal rejoué a vidé le contexte : on relit la fusion avant de la marquer.
        merges.findById(mergeId).orElseThrow().undo(user.userId(), clock.instant());
        closed.forEach((loser, winner) -> Stream.of(
                new ApplicationEvent(loser, ApplicationEvent.Type.MERGE_UNDONE, user.userId(),
                        Map.of("applicationId", winner.toString())),
                new ApplicationEvent(winner, ApplicationEvent.Type.MERGE_UNDONE, user.userId(),
                        Map.of("applicationId", loser.toString()))).forEach(events::save));
        if (differentPeople) {
            candidates.dismissDuplicate(keptId, absorbedId, user.userId());
        }
        publisher.publishEvent(new CandidatesSplit(keptId, absorbedId));
        audit.record("candidate.merge_undone", "candidate", keptId, Map.of("restored", absorbedId.toString()));
        return new Undone(reverted.restored(), reverted.keptAsChanged());
    }

    private Optional<Blocker> blocker(CandidateMerge merge) {
        if (candidates.get(merge.keptId()).anonymized() || candidates.get(merge.absorbedId()).anonymized()) {
            return Optional.of(Blocker.ERASED);
        }
        List<UUID> both = List.of(merge.keptId(), merge.absorbedId());
        boolean later = merges.findByKeptIdInOrAbsorbedIdIn(both, both).stream()
                .anyMatch(other -> !other.undone() && other.getCreatedAt().isAfter(merge.getCreatedAt()));
        return later ? Optional.of(Blocker.LATER_MERGE) : Optional.empty();
    }

    private UUID candidateOf(UUID applicationId) {
        return applications.findById(applicationId)
                .orElseThrow(() -> ApiException.notFound("application.not_found", "Candidature introuvable"))
                .getCandidateId();
    }
}
