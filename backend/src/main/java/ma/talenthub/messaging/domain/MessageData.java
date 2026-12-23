package ma.talenthub.messaging.domain;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import ma.talenthub.shared.jobs.JobQueue;
import ma.talenthub.shared.privacy.DataSubject;
import ma.talenthub.shared.privacy.Erasure;
import ma.talenthub.shared.privacy.PersonalData;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/** E-mails envoyés à une personne, ou à l'équipe à son sujet. */
@Component
@Order(30)
class MessageData implements PersonalData {

    record EMail(Instant le, String destinataire, String objet, String texte, String statut) {
    }

    record Reply(Instant le, String texte) {
    }

    record Exchanges(List<EMail> recus, List<Reply> envoyes) {
    }

    private final MessageRepository messages;
    private final CandidateReplyRepository replies;
    private final JobQueue jobs;

    MessageData(MessageRepository messages, CandidateReplyRepository replies, JobQueue jobs) {
        this.messages = messages;
        this.replies = replies;
        this.jobs = jobs;
    }

    @Override
    public String section() {
        return "messages";
    }

    /** Les messages reçus et envoyés par la personne ; les notifications à l'équipe n'en font pas partie. */
    @Override
    public Object export(DataSubject subject) {
        return new Exchanges(all(subject).stream()
                .filter(m -> !m.isToStaff())
                .map(m -> new EMail(m.getCreatedAt(), m.toEmail(), m.subject(), m.body(), m.status().name()))
                .toList(),
                written(subject).stream().map(r -> new Reply(r.getCreatedAt(), r.body())).toList());
    }

    /** Écrire à l'entreprise est une activité du candidat : la conservation repart de là. */
    @Override
    public Optional<Instant> lastActivity(DataSubject subject) {
        return written(subject).stream().map(CandidateReply::getCreatedAt).max(Comparator.naturalOrder());
    }

    @Override
    public void erase(DataSubject subject, Erasure reason) {
        List<UUID> ids = all(subject).stream().map(Message::getId).toList();
        // Un message encore en file n'est alors plus envoyé.
        if (!ids.isEmpty()) {
            messages.eraseByIds(ids);
        }
        replies.deleteAll(written(subject));
        jobs.forgetErrors(MessagingService.SEND_JOB, "messageId", ids);
    }

    private List<CandidateReply> written(DataSubject subject) {
        return replies.findByCandidateIdInOrApplicationIdInOrderByCreatedAt(subject.profileIds(),
                subject.applicationIds());
    }

    private List<Message> all(DataSubject subject) {
        return messages.findByCandidateIdInOrApplicationIdInOrderByCreatedAt(subject.profileIds(),
                subject.applicationIds());
    }
}
