package ma.talenthub.collaboration.domain;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import ma.talenthub.applications.Activity;
import ma.talenthub.applications.ApplicationRef;
import ma.talenthub.applications.Applications;
import ma.talenthub.candidates.CandidateView;
import ma.talenthub.candidates.Candidates;
import ma.talenthub.identity.UserDirectory;
import ma.talenthub.identity.UserView;
import ma.talenthub.offers.OfferCatalog;
import ma.talenthub.offers.OfferView;
import ma.talenthub.shared.audit.AuditTrail;
import ma.talenthub.shared.jobs.JobQueue;
import ma.talenthub.shared.security.CurrentUser;
import ma.talenthub.shared.security.Role;
import ma.talenthub.shared.storage.FileStorage;
import ma.talenthub.shared.storage.StorageDeletionJob;
import ma.talenthub.shared.upload.Uploads;
import ma.talenthub.shared.web.ApiException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Notes internes d'une candidature (B7). Seuls ceux qui peuvent consulter la candidature les lisent
 * et peuvent y être cités.
 */
@Service
@Transactional
public class NoteService {

    static final int MAX_ATTACHMENTS = 3;
    private static final Duration DOWNLOAD_VALIDITY = Duration.ofMinutes(10);
    private static final int EXCERPT = 160;

    public record Mention(UUID userId, String name) {
    }

    public record Attachment(UUID id, String filename, String contentType, long size) {
    }

    public record NoteView(UUID id, UUID authorId, String authorName, String body, List<Mention> mentions,
            List<Attachment> attachments, Instant createdAt, boolean canDelete) {
    }

    public record Colleague(UUID id, String name, Role role) {
    }

    /** Les notes, de la plus récente à la plus ancienne, et les collègues que l'on peut citer. */
    public record Notes(List<NoteView> notes, List<Colleague> mentionable) {
    }

    /** Une note qui cite l'utilisateur, pour sa page d'accueil. */
    public record MentionView(UUID noteId, UUID applicationId, UUID offerId, String offerTitle,
            String candidateName, String authorName, String excerpt, Instant createdAt, boolean unread) {
    }

    public record Download(String filename, String contentType, byte[] content) {
    }

    private final NoteRepository notes;
    private final NoteMentionRepository mentions;
    private final NoteAttachmentRepository attachments;
    private final Applications applications;
    private final Candidates candidates;
    private final OfferCatalog offers;
    private final UserDirectory users;
    private final NoteNotifier notifier;
    private final FileStorage storage;
    private final JobQueue jobs;
    private final AttachmentTokens tokens;
    private final AuditTrail audit;
    private final Clock clock;

    NoteService(NoteRepository notes, NoteMentionRepository mentions, NoteAttachmentRepository attachments,
            Applications applications, Candidates candidates, OfferCatalog offers, UserDirectory users,
            NoteNotifier notifier, FileStorage storage, JobQueue jobs, AttachmentTokens tokens, AuditTrail audit,
            Clock clock) {
        this.notes = notes;
        this.mentions = mentions;
        this.attachments = attachments;
        this.applications = applications;
        this.candidates = candidates;
        this.offers = offers;
        this.users = users;
        this.notifier = notifier;
        this.storage = storage;
        this.jobs = jobs;
        this.tokens = tokens;
        this.audit = audit;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public Notes list(UUID applicationId, CurrentUser user) {
        ApplicationRef application = applications.requireVisible(applicationId, user);
        List<Note> list = notes.findByApplicationIdOrderByCreatedAtDesc(applicationId);
        return new Notes(views(list, user), colleagues(application.offerId(), user));
    }

    public NoteView add(UUID applicationId, String body, List<Uploads.Upload> files, CurrentUser user) {
        ApplicationRef application = applications.requireVisible(applicationId, user);
        String text = body == null ? "" : body.strip();
        if (text.isEmpty() && files.isEmpty()) {
            throw ApiException.badRequest("note.empty", "Écrivez une note ou joignez un fichier");
        }
        if (files.size() > MAX_ATTACHMENTS) {
            throw ApiException.badRequest("note.too_many_files", "Trois pièces jointes au maximum");
        }
        Set<UUID> cited = MentionText.mentions(text).stream()
                .filter(id -> !id.equals(user.userId()))
                .collect(Collectors.toSet());
        Set<UUID> allowed = colleagues(application.offerId(), user).stream()
                .map(Colleague::id)
                .collect(Collectors.toSet());
        if (!allowed.containsAll(cited)) {
            throw ApiException.badRequest("note.mention_no_access",
                    "Un collègue cité n'a pas accès à cette candidature");
        }
        Note note = notes.save(new Note(applicationId, user.userId(), text));
        cited.forEach(id -> mentions.save(new NoteMention(note.getId(), id)));
        for (Uploads.Upload file : files) {
            NoteAttachment attachment = attachments.save(new NoteAttachment(note.getId(), file));
            storage.put(attachment.storageKey(), file.content());
        }
        applications.recordActivity(applicationId, Activity.NOTE_ADDED, user.userId(),
                Map.of("noteId", note.getId().toString()));
        if (!cited.isEmpty()) {
            notifier.mentioned(users.byIds(cited).values(), application, user.userId());
        }
        return views(List.of(note), user).getFirst();
    }

    /** Son auteur ou un administrateur ; les pièces jointes sont supprimées avec la note. */
    public void delete(UUID noteId, CurrentUser user) {
        Note note = require(noteId);
        applications.requireVisible(note.applicationId(), user);
        if (!note.authorId().equals(user.userId()) && user.role() != Role.COMPANY_ADMIN) {
            throw ApiException.forbidden("note.not_yours", "Seul son auteur ou un administrateur peut la supprimer");
        }
        remove(List.of(note));
        audit.record("note.deleted", "application", note.applicationId());
    }

    /** Lien de courte durée ; l'ouverture est journalisée comme celle des documents du candidat. */
    public String downloadToken(UUID attachmentId, CurrentUser user) {
        NoteAttachment attachment = attachments.findById(attachmentId).orElseThrow(NoteService::attachmentNotFound);
        Note note = require(attachment.noteId());
        applications.requireVisible(note.applicationId(), user);
        audit.record("note.attachment_viewed", "application", note.applicationId(),
                Map.of("attachmentId", attachmentId.toString()));
        return tokens.create(attachmentId, clock.instant().plus(DOWNLOAD_VALIDITY));
    }

    @Transactional(readOnly = true)
    public Download download(UUID attachmentId) {
        NoteAttachment attachment = attachments.findById(attachmentId).orElseThrow(NoteService::attachmentNotFound);
        return new Download(attachment.filename(), attachment.contentType(), storage.get(attachment.storageKey()));
    }

    /** L'utilisateur a ouvert les notes de cette candidature : ses mentions sont lues. */
    public void markRead(UUID applicationId, CurrentUser user) {
        applications.requireVisible(applicationId, user);
        List<UUID> ids = notes.findByApplicationIdOrderByCreatedAtDesc(applicationId).stream()
                .map(Note::getId)
                .toList();
        Instant now = clock.instant();
        mentions.findByNoteIdIn(ids).stream()
                .filter(m -> m.userId().equals(user.userId()))
                .forEach(m -> m.read(now));
    }

    /** Les trente dernières notes qui citent l'utilisateur, parmi celles qu'il peut encore consulter. */
    @Transactional(readOnly = true)
    public List<MentionView> mentionsOf(CurrentUser user) {
        List<NoteMention> mine = mentions.findTop30ByUserIdOrderByCreatedAtDesc(user.userId());
        Map<UUID, Note> byId = notes.findAllById(mine.stream().map(NoteMention::noteId).toList()).stream()
                .collect(Collectors.toMap(Note::getId, Function.identity()));
        Map<UUID, ApplicationRef> refs = applications
                .byIds(byId.values().stream().map(Note::applicationId).collect(Collectors.toSet())).stream()
                .collect(Collectors.toMap(ApplicationRef::id, Function.identity()));
        Map<UUID, OfferView> offered = offers.byIds(refs.values().stream().map(ApplicationRef::offerId).toList());
        Map<UUID, CandidateView> people = candidates.byIds(
                refs.values().stream().map(ApplicationRef::candidateId).toList());
        Map<UUID, UserView> names = users.byIds(Stream.concat(
                byId.values().stream().map(Note::authorId),
                byId.values().stream().flatMap(n -> MentionText.mentions(n.body()).stream()))
                .collect(Collectors.toSet()));
        List<MentionView> views = new ArrayList<>();
        for (NoteMention mention : mine) {
            Note note = byId.get(mention.noteId());
            ApplicationRef ref = note == null ? null : refs.get(note.applicationId());
            OfferView offer = ref == null ? null : offered.get(ref.offerId());
            if (offer == null || (user.role() == Role.HIRING_MANAGER && !user.userId().equals(offer.managerId()))) {
                continue;
            }
            CandidateView candidate = people.get(ref.candidateId());
            String text = MentionText.readable(note.body(), id -> name(names, id));
            views.add(new MentionView(note.getId(), ref.id(), offer.id(), offer.title(),
                    (candidate.firstName() + " " + candidate.lastName()).strip(), name(names, note.authorId()),
                    text.length() > EXCERPT ? text.substring(0, EXCERPT).strip() + "…" : text,
                    note.getCreatedAt(), mention.unread()));
        }
        return views;
    }

    /** Notes et fichiers d'une personne effacée. */
    void remove(List<Note> list) {
        if (list.isEmpty()) {
            return;
        }
        List<String> keys = attachments.findByNoteIdInOrderByCreatedAt(list.stream().map(Note::getId).toList())
                .stream()
                .map(NoteAttachment::storageKey)
                .toList();
        if (!keys.isEmpty()) {
            jobs.enqueue(StorageDeletionJob.TYPE, Map.of("keys", keys));
        }
        // La base supprime mentions et pièces jointes avec la note.
        notes.deleteAll(list);
    }

    private List<NoteView> views(List<Note> list, CurrentUser user) {
        List<UUID> ids = list.stream().map(Note::getId).toList();
        Map<UUID, List<NoteMention>> cited = mentions.findByNoteIdIn(ids).stream()
                .collect(Collectors.groupingBy(NoteMention::noteId));
        Map<UUID, List<NoteAttachment>> files = attachments.findByNoteIdInOrderByCreatedAt(ids).stream()
                .collect(Collectors.groupingBy(NoteAttachment::noteId));
        Map<UUID, UserView> names = users.byIds(Stream.concat(
                list.stream().map(Note::authorId),
                cited.values().stream().flatMap(List::stream).map(NoteMention::userId))
                .collect(Collectors.toSet()));
        return list.stream().map(note -> new NoteView(note.getId(), note.authorId(), name(names, note.authorId()),
                note.body(),
                cited.getOrDefault(note.getId(), List.of()).stream()
                        .map(m -> new Mention(m.userId(), name(names, m.userId())))
                        .toList(),
                files.getOrDefault(note.getId(), List.of()).stream()
                        .map(a -> new Attachment(a.getId(), a.filename(), a.contentType(), a.sizeBytes()))
                        .toList(),
                note.getCreatedAt(),
                note.authorId().equals(user.userId()) || user.role() == Role.COMPANY_ADMIN))
                .toList();
    }

    /** Les collègues qui peuvent consulter les candidatures de cette offre, soi excepté. */
    private List<Colleague> colleagues(UUID offerId, CurrentUser user) {
        UUID manager = offers.get(offerId).managerId();
        return users.activeUsers().stream()
                .filter(u -> !u.id().equals(user.userId()))
                .filter(u -> u.role() == Role.COMPANY_ADMIN || u.role() == Role.RECRUITER
                        || (u.role() == Role.HIRING_MANAGER && u.id().equals(manager)))
                .map(u -> new Colleague(u.id(), u.fullName(), u.role()))
                .toList();
    }

    private Note require(UUID noteId) {
        return notes.findById(noteId)
                .orElseThrow(() -> ApiException.notFound("note.not_found", "Note introuvable"));
    }

    private static String name(Map<UUID, UserView> names, UUID id) {
        UserView user = names.get(id);
        return user == null ? "?" : user.fullName();
    }

    private static ApiException attachmentNotFound() {
        return ApiException.notFound("note.attachment_not_found", "Pièce jointe introuvable");
    }
}
