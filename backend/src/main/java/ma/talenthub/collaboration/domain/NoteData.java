package ma.talenthub.collaboration.domain;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import ma.talenthub.shared.privacy.DataFile;
import ma.talenthub.shared.privacy.DataSubject;
import ma.talenthub.shared.privacy.Erasure;
import ma.talenthub.shared.privacy.PersonalData;
import ma.talenthub.shared.storage.FileStorage;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/** Les notes parlent du candidat : il peut les demander, et elles disparaissent avec ses données. */
@Component
@Order(45)
class NoteData implements PersonalData {

    record Annotation(Instant le, String texte, List<String> piecesJointes) {
    }

    private final NoteRepository notes;
    private final NoteAttachmentRepository attachments;
    private final NoteService service;
    private final FileStorage storage;

    NoteData(NoteRepository notes, NoteAttachmentRepository attachments, NoteService service, FileStorage storage) {
        this.notes = notes;
        this.attachments = attachments;
        this.service = service;
        this.storage = storage;
    }

    @Override
    public String section() {
        return "notes";
    }

    /** Sans le nom des auteurs ni des collègues cités, comme pour les avis. */
    @Override
    public Object export(DataSubject subject) {
        List<Note> list = of(subject);
        Map<UUID, List<NoteAttachment>> files = files(list);
        return list.stream()
                .map(n -> new Annotation(n.getCreatedAt(), MentionText.readable(n.body(), id -> "collègue"),
                        files.getOrDefault(n.getId(), List.of()).stream().map(NoteAttachment::filename).toList()))
                .toList();
    }

    @Override
    public List<DataFile> files(DataSubject subject) {
        List<DataFile> files = new ArrayList<>();
        files(of(subject)).values().stream().flatMap(List::stream).forEach(a -> files.add(
                new DataFile("notes/" + (files.size() + 1) + "-" + a.filename(), storage.get(a.storageKey()))));
        return files;
    }

    @Override
    public void erase(DataSubject subject, Erasure reason) {
        service.remove(of(subject));
    }

    private List<Note> of(DataSubject subject) {
        return notes.findByApplicationIdInOrderByCreatedAt(subject.applicationIds());
    }

    private Map<UUID, List<NoteAttachment>> files(List<Note> list) {
        return attachments.findByNoteIdInOrderByCreatedAt(list.stream().map(Note::getId).toList()).stream()
                .collect(Collectors.groupingBy(NoteAttachment::noteId));
    }
}
