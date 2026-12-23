package ma.talenthub.sharing.domain;

import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import ma.talenthub.applications.ApplicationRef;
import ma.talenthub.applications.ApplicationStatus;
import ma.talenthub.applications.Applications;
import ma.talenthub.candidates.CandidateContact;
import ma.talenthub.candidates.DocumentContent;
import ma.talenthub.compliance.ConsentPurpose;
import ma.talenthub.compliance.Consents;
import ma.talenthub.shared.audit.AuditTrail;
import ma.talenthub.shared.jobs.JobQueue;
import ma.talenthub.shared.security.CurrentUser;
import ma.talenthub.shared.storage.FileStorage;
import ma.talenthub.shared.storage.StorageDeletionJob;
import ma.talenthub.shared.upload.DocumentType;
import ma.talenthub.shared.upload.Uploads;
import ma.talenthub.shared.web.ApiException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Les profils reçus d'un cabinet : le client les ajoute à une offre ou les écarte. */
@Service
@Transactional
public class ReceivedProfileService {

    /** @param offerId offre à laquelle la personne a été ajoutée, pour y aller */
    public record View(UUID id, String agencyName, String firstName, String lastName, String email, String phone,
            String city, String presentation, String cvFilename, ReceivedProfile.Status status, Instant receivedAt,
            UUID applicationId, UUID offerId) {
    }

    /** Ce qui reste à faire chez le client après le retrait de l'accord. */
    record Retraction(UUID candidateId, UUID applicationId, boolean erase) {
    }

    private final ReceivedProfileRepository profiles;
    private final Applications applications;
    private final Consents consents;
    private final FileStorage storage;
    private final JobQueue jobs;
    private final SharingNotifier notifier;
    private final AuditTrail audit;

    ReceivedProfileService(ReceivedProfileRepository profiles, Applications applications, Consents consents,
            FileStorage storage, JobQueue jobs, SharingNotifier notifier, AuditTrail audit) {
        this.profiles = profiles;
        this.applications = applications;
        this.consents = consents;
        this.storage = storage;
        this.jobs = jobs;
        this.notifier = notifier;
        this.audit = audit;
    }

    /** Sans effet si ce partage a déjà été reçu : la tâche qui le transmet peut être rejouée. */
    void receive(IncomingProfile incoming) {
        if (profiles.existsByShareId(incoming.shareId())) {
            return;
        }
        ReceivedProfile profile = new ReceivedProfile(incoming);
        DocumentContent cv = incoming.cv();
        if (cv != null) {
            String key = FileStorage.keyFor("received", profile.getId());
            storage.put(key, cv.content());
            profile.attach(cv.filename(), cv.contentType(), key);
        }
        profiles.save(profile);
        audit.record("sharing.received", "received_profile", profile.getId(),
                Map.of("agency", incoming.agencyName()));
        notifier.profileReceived(incoming.agencyName());
    }

    @Transactional(readOnly = true)
    public List<View> list() {
        List<ReceivedProfile> list = profiles.findByStatusInOrderByCreatedAtDesc(EnumSet.of(
                ReceivedProfile.Status.NEW, ReceivedProfile.Status.ADDED, ReceivedProfile.Status.WITHDRAWN));
        Map<UUID, ApplicationRef> added = applications
                .byIds(list.stream().map(ReceivedProfile::getApplicationId).filter(Objects::nonNull).toList())
                .stream().collect(Collectors.toMap(ApplicationRef::id, Function.identity()));
        return list.stream().map(p -> {
            ApplicationRef application = p.getApplicationId() == null ? null : added.get(p.getApplicationId());
            return new View(p.getId(), p.getAgencyName(), p.getFirstName(), p.getLastName(), p.getEmail(),
                    p.getPhone(), p.getCity(), p.getPresentation(), p.getCvFilename(), p.getStatus(),
                    p.getCreatedAt(), application == null ? null : application.id(),
                    application == null ? null : application.offerId());
        }).toList();
    }

    @Transactional(readOnly = true)
    public long waiting() {
        return profiles.countByStatus(ReceivedProfile.Status.NEW);
    }

    public DocumentContent cv(UUID id) {
        ReceivedProfile profile = require(id);
        if (profile.getCvKey() == null) {
            throw ApiException.notFound("document.not_found", "Document introuvable");
        }
        audit.record("sharing.cv_downloaded", "received_profile", id);
        byte[] content = storage.get(profile.getCvKey());
        return new DocumentContent(profile.getCvFilename(), profile.getCvContentType(), content);
    }

    /** La personne entre dans les candidats du client, avec son CV et la trace de son accord. */
    public UUID add(UUID id, UUID offerId, CurrentUser user) {
        ReceivedProfile profile = requireNew(id);
        CandidateContact contact = new CandidateContact(profile.getFirstName(), profile.getLastName(),
                profile.getEmail(), profile.getPhone(), profile.getCity(), profile.getLocale());
        UUID applicationId = applications.addReferred(offerId, contact, profile.getAgencyName(), upload(profile), user);
        UUID candidateId = applications.find(applicationId).orElseThrow().candidateId();
        consents.relay(candidateId, applicationId, ConsentPurpose.AGENCY_SHARING, profile.getLocale());
        deleteFile(profile);
        profile.added(candidateId, applicationId);
        audit.record("sharing.added", "application", applicationId);
        return applicationId;
    }

    /** Écarter un profil efface aussitôt la copie reçue. */
    public void dismiss(UUID id) {
        ReceivedProfile profile = requireNew(id);
        deleteFile(profile);
        profile.clear(ReceivedProfile.Status.DISMISSED);
        audit.record("sharing.dismissed", "received_profile", id);
    }

    /**
     * La personne a repris son accord : la copie reçue est effacée. Rend ce qui reste à faire si elle
     * avait été ajoutée à une offre.
     */
    Optional<Retraction> retract(UUID shareId) {
        ReceivedProfile profile = profiles.lockByShareId(shareId).orElse(null);
        if (profile == null || profile.getStatus() == ReceivedProfile.Status.ERASED) {
            return Optional.empty();
        }
        Optional<Retraction> retraction = Optional.ofNullable(profile.getApplicationId())
                .flatMap(applications::find)
                .filter(a -> a.status() != ApplicationStatus.HIRED)
                // Effacer toute la personne seulement si elle n'est là que par ce cabinet.
                .map(a -> new Retraction(a.candidateId(), a.id(), applications.history(a.candidateId()).stream()
                        .allMatch(other -> other.id().equals(a.id()))));
        if (profile.getStatus() != ReceivedProfile.Status.WITHDRAWN) {
            deleteFile(profile);
            profile.clear(ReceivedProfile.Status.WITHDRAWN);
            audit.record("sharing.retracted", "received_profile", profile.getId());
        }
        return retraction;
    }

    /** Un profil jamais traité ne se garde pas au-delà de la durée de conservation de l'entreprise. */
    int purge(Instant cutoff) {
        List<ReceivedProfile> due = profiles.findByStatusAndCreatedAtBefore(ReceivedProfile.Status.NEW, cutoff);
        due.forEach(this::erase);
        return due.size();
    }

    void erase(ReceivedProfile profile) {
        deleteFile(profile);
        profile.clear(ReceivedProfile.Status.ERASED);
    }

    private Uploads.Upload upload(ReceivedProfile profile) {
        if (profile.getCvKey() == null) {
            return null;
        }
        byte[] content = storage.get(profile.getCvKey());
        DocumentType type = DocumentType.detect(content)
                .orElseThrow(() -> ApiException.conflict("upload.unsupported_type", "Format de fichier non accepté"));
        return new Uploads.Upload(profile.getCvFilename(), type, content);
    }

    private void deleteFile(ReceivedProfile profile) {
        if (profile.getCvKey() != null) {
            jobs.enqueue(StorageDeletionJob.TYPE, Map.of("keys", List.of(profile.getCvKey())));
        }
    }

    private ReceivedProfile requireNew(UUID id) {
        ReceivedProfile profile = profiles.lockById(id).orElseThrow(ReceivedProfileService::notFound);
        if (profile.getStatus() != ReceivedProfile.Status.NEW) {
            throw ApiException.conflict("sharing.already_handled", "Ce profil a déjà été traité");
        }
        return profile;
    }

    private ReceivedProfile require(UUID id) {
        return profiles.findById(id).orElseThrow(ReceivedProfileService::notFound);
    }

    private static ApiException notFound() {
        return ApiException.notFound("sharing.profile_not_found", "Profil introuvable");
    }
}
