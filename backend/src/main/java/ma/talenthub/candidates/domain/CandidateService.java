package ma.talenthub.candidates.domain;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import ma.talenthub.candidates.CandidateContact;
import ma.talenthub.candidates.CandidateView;
import ma.talenthub.candidates.Candidates;
import ma.talenthub.candidates.CandidatesMerged;
import ma.talenthub.candidates.DocumentContent;
import ma.talenthub.candidates.DocumentKind;
import ma.talenthub.candidates.DocumentView;
import ma.talenthub.candidates.DuplicateReason;
import ma.talenthub.candidates.PossibleDuplicate;
import ma.talenthub.candidates.ProfileUpdated;
import ma.talenthub.shared.Emails;
import ma.talenthub.shared.jobs.JobQueue;
import ma.talenthub.shared.storage.FileStorage;
import ma.talenthub.shared.storage.StorageDeletionJob;
import ma.talenthub.shared.upload.Uploads;
import ma.talenthub.shared.web.ApiException;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class CandidateService implements Candidates {

    private final CandidateRepository candidates;
    private final CandidateDocumentRepository documents;
    private final DuplicateDismissalRepository dismissals;
    private final FileStorage storage;
    private final FileTokens tokens;
    private final Clock clock;
    private final ApplicationEventPublisher events;
    private final JobQueue jobs;

    CandidateService(CandidateRepository candidates, CandidateDocumentRepository documents,
            DuplicateDismissalRepository dismissals, FileStorage storage, FileTokens tokens, Clock clock,
            ApplicationEventPublisher events, JobQueue jobs) {
        this.candidates = candidates;
        this.documents = documents;
        this.dismissals = dismissals;
        this.storage = storage;
        this.tokens = tokens;
        this.clock = clock;
        this.events = events;
        this.jobs = jobs;
    }

    @Override
    public CandidateView register(CandidateContact contact) {
        String email = contact.email() == null || contact.email().isBlank() ? null : Emails.normalize(contact.email());
        Candidate candidate = email == null ? null : byEmail(email).orElse(null);
        if (candidate == null) {
            candidate = candidates.saveAndFlush(new Candidate(contact, email, clock.instant()));
        } else {
            candidate.complete(contact, clock.instant());
        }
        return candidate.toView();
    }

    @Override
    @Transactional(readOnly = true)
    public CandidateView get(UUID id) {
        return candidates.findById(id).map(Candidate::toView).orElseThrow(CandidateService::candidateNotFound);
    }

    @Override
    @Transactional(readOnly = true)
    public Map<UUID, CandidateView> byIds(Collection<UUID> ids) {
        return candidates.findAllById(ids).stream()
                .map(Candidate::toView)
                .collect(Collectors.toMap(CandidateView::id, Function.identity()));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<CandidateView> findByEmail(String email) {
        return byEmail(Emails.normalize(email)).map(Candidate::toView);
    }

    /** L'adresse d'un profil absorbé désigne le profil conservé. */
    private Optional<Candidate> byEmail(String normalized) {
        return candidates.findByEmailNormalized(normalized)
                .map(c -> c.getMergedInto() == null ? c : require(c.getMergedInto()));
    }

    @Override
    @Transactional(readOnly = true)
    public List<UUID> matching(String query) {
        String pattern = "%" + query.strip().toLowerCase(Locale.ROOT) + "%";
        String phone = query.replaceAll("[^0-9]", "");
        // Un numéro tapé « 06 12… » doit retrouver « +212612… ».
        phone = phone.startsWith("0") ? phone.substring(1) : phone;
        return candidates.matching(pattern, phone.length() >= 4 ? "%" + phone + "%" : "-").stream()
                .distinct()
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<PossibleDuplicate> possibleDuplicates(UUID candidateId) {
        Map<UUID, Set<DuplicateReason>> reasons = new LinkedHashMap<>();
        for (CandidateRepository.Match match : candidates.possibleMatches(List.of(candidateId))) {
            reasons.computeIfAbsent(match.getOther(), id -> EnumSet.noneOf(DuplicateReason.class))
                    .add(DuplicateReason.valueOf(match.getReason()));
        }
        Map<UUID, CandidateView> people = byIds(reasons.keySet());
        return reasons.entrySet().stream()
                .map(e -> new PossibleDuplicate(people.get(e.getKey()), List.copyOf(e.getValue())))
                .sorted(Comparator.comparing(d -> d.candidate().createdAt()))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Set<UUID> withPossibleDuplicates(Collection<UUID> candidateIds) {
        if (candidateIds.isEmpty()) {
            return Set.of();
        }
        return candidates.possibleMatches(candidateIds).stream()
                .map(CandidateRepository.Match::getCandidate)
                .collect(Collectors.toSet());
    }

    @Override
    public void updateOwnProfile(UUID candidateId, CandidateContact contact) {
        Candidate candidate = require(candidateId);
        requireIdentified(candidate);
        if (candidate.getMergedInto() != null) {
            throw candidateNotFound();
        }
        candidate.edit(contact, clock.instant());
        events.publishEvent(new ProfileUpdated(candidateId));
    }

    @Override
    public void dismissDuplicate(UUID candidateId, UUID otherId, UUID userId) {
        require(candidateId);
        require(otherId);
        DuplicateDismissal dismissal = new DuplicateDismissal(candidateId, otherId, userId);
        if (!candidateId.equals(otherId) && !dismissals.existsByFirstCandidateIdAndSecondCandidateId(
                dismissal.first(), dismissal.second())) {
            dismissals.save(dismissal);
        }
    }

    @Override
    public void merge(UUID keptId, UUID absorbedId) {
        Candidate kept = require(keptId);
        Candidate absorbed = require(absorbedId);
        if (keptId.equals(absorbedId) || kept.getMergedInto() != null || absorbed.getMergedInto() != null) {
            throw ApiException.conflict("candidate.already_merged", "Ces profils sont déjà réunis");
        }
        requireIdentified(kept);
        requireIdentified(absorbed);
        Instant now = clock.instant();
        // Un seul saut : les profils déjà absorbés par celui qui disparaît suivent le même chemin.
        candidates.findByMergedInto(absorbedId).forEach(c -> c.redirectTo(keptId, now));
        documents.findByCandidateIdOrderByCreatedAtDesc(absorbedId).forEach(d -> d.moveTo(keptId));
        String email = absorbed.contact().email();
        if (kept.contact().email() == null && email != null) {
            absorbed.releaseEmail();
            // L'adresse est unique : elle doit être libérée en base avant d'être reprise.
            candidates.flush();
            kept.takeEmail(email, Emails.normalize(email));
        }
        kept.absorb(absorbed, now);
        absorbed.redirectTo(keptId, now);
        events.publishEvent(new CandidatesMerged(keptId, absorbedId));
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isSearchable(UUID candidateId) {
        return candidates.findById(candidateId)
                .filter(c -> !c.isAnonymized() && c.getMergedInto() == null)
                .isPresent();
    }

    @Override
    @Transactional(readOnly = true)
    public List<UUID> searchableAfter(UUID after, int limit) {
        return candidates.findSearchableAfter(after == null ? new UUID(0, 0) : after, Limit.of(limit));
    }

    @Override
    @Transactional(readOnly = true)
    public List<UUID> inactiveSince(Instant cutoff) {
        return candidates.findInactive(cutoff);
    }

    @Override
    @Transactional(readOnly = true)
    public long anonymizedCount() {
        return candidates.countByAnonymizedAtIsNotNullAndMergedIntoIsNull();
    }

    @Override
    @Transactional(readOnly = true)
    public List<CandidateView> mergedInto(UUID candidateId) {
        return candidates.findByMergedInto(candidateId).stream().map(Candidate::toView).toList();
    }

    @Override
    public void completeFromCv(UUID documentId, String phone, String city) {
        documents.findById(documentId)
                .flatMap(d -> candidates.findById(d.candidateId()))
                .filter(c -> !c.isAnonymized())
                .ifPresent(c -> c.completeContact(phone, city));
    }

    private Candidate require(UUID id) {
        return candidates.findById(id).orElseThrow(CandidateService::candidateNotFound);
    }

    private static void requireIdentified(Candidate candidate) {
        if (candidate.isAnonymized()) {
            throw ApiException.conflict("candidate.anonymized", "Les données de ce candidat ont été effacées");
        }
    }

    @Override
    public DocumentView addDocument(UUID candidateId, DocumentKind kind, Uploads.Upload upload) {
        requireIdentified(require(candidateId));
        CandidateDocument document = new CandidateDocument(candidateId, kind, upload.filename(),
                upload.type().mimeType(), upload.content().length, sha256(upload.content()));
        storage.put(document.storageKey(), upload.content());
        return documents.save(document).toView();
    }

    @Override
    public void removeDocument(UUID documentId) {
        documents.findById(documentId).ifPresent(document -> {
            documents.delete(document);
            documents.flush();
            jobs.enqueue(StorageDeletionJob.TYPE, Map.of("keys", List.of(document.storageKey())));
        });
    }

    @Override
    @Transactional(readOnly = true)
    public List<DocumentView> documents(UUID candidateId) {
        return documents.findByCandidateIdOrderByCreatedAtDesc(candidateId).stream()
                .map(CandidateDocument::toView)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public DocumentContent document(UUID documentId) {
        CandidateDocument document = documents.findById(documentId).orElseThrow(CandidateService::documentNotFound);
        return new DocumentContent(document.filename(), document.contentType(), storage.get(document.storageKey()));
    }

    @Override
    @Transactional(readOnly = true)
    public String downloadToken(UUID documentId, Duration validity) {
        if (!documents.existsById(documentId)) {
            throw documentNotFound();
        }
        return tokens.create(documentId, clock.instant().plus(validity));
    }

    private static String sha256(byte[] content) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static ApiException candidateNotFound() {
        return ApiException.notFound("candidate.not_found", "Candidat introuvable");
    }

    private static ApiException documentNotFound() {
        return ApiException.notFound("document.not_found", "Document introuvable");
    }
}
