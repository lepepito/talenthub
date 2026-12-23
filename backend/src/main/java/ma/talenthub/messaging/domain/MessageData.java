package ma.talenthub.messaging.domain;

import java.time.Instant;
import java.util.List;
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

    private final MessageRepository messages;
    private final JobQueue jobs;

    MessageData(MessageRepository messages, JobQueue jobs) {
        this.messages = messages;
        this.jobs = jobs;
    }

    @Override
    public String section() {
        return "messages";
    }

    /** Les messages reçus par la personne ; les notifications internes à l'équipe n'en font pas partie. */
    @Override
    public Object export(DataSubject subject) {
        return all(subject).stream()
                .filter(m -> !m.isToStaff())
                .map(m -> new EMail(m.getCreatedAt(), m.toEmail(), m.subject(), m.body(), m.status().name()))
                .toList();
    }

    @Override
    public void erase(DataSubject subject, Erasure reason) {
        List<Message> list = all(subject);
        List<UUID> ids = list.stream().map(Message::getId).toList();
        // Un message encore en file n'est alors plus envoyé.
        messages.deleteAll(list);
        jobs.forgetErrors(MessagingService.SEND_JOB, "messageId", ids);
    }

    private List<Message> all(DataSubject subject) {
        return messages.findByCandidateIdInOrApplicationIdInOrderByCreatedAt(subject.profileIds(),
                subject.applicationIds());
    }
}
