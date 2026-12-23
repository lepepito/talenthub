package ma.talenthub.applications.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import ma.talenthub.shared.persistence.TenantOwnedEntity;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** Une ligne du fil d'activité d'une candidature (B7). */
@Entity
@Table(name = "application_event")
public class ApplicationEvent extends TenantOwnedEntity {

    public enum Type {
        RECEIVED,
        ADDED_MANUALLY,
        DUPLICATE_ATTEMPT,
        STAGE_CHANGED,
        KNOCKOUT_OVERRIDDEN,
        REJECTED,
        REOPENED,
        WITHDRAWN,
        MESSAGE_SENT,
        /** Le candidat a écrit, depuis son lien de suivi ou son espace. */
        CANDIDATE_MESSAGE,
        /** Sur la candidature gardée : une autre, arrivée par un autre canal, l'a rejointe. */
        DUPLICATE_MERGED,
        /** Sur la candidature fermée par la fusion. */
        MERGED_INTO,
        /** La fusion est annulée : chacune retrouve sa fiche et son état. */
        MERGE_UNDONE,
        INTERVIEW_PROPOSED,
        INTERVIEW_CONFIRMED,
        INTERVIEW_CHANGED,
        INTERVIEW_CANCELLED,
        /** Le candidat ne peut venir à aucun des créneaux, ou plus au créneau choisi. */
        INTERVIEW_DECLINED,
        EVALUATION_SUBMITTED,
        /** Une note de l’équipe ; son texte reste dans la note. */
        NOTE_ADDED,
        DECISION_OPENED,
        DECISION_CONCLUDED,
        LETTER_SENT,
        LETTER_SIGNED,
        LETTER_DECLINED,
        ASSESSMENT_SENT,
        ASSESSMENT_SUBMITTED,
        ASSESSMENT_GRADED
    }

    private UUID applicationId;
    @Enumerated(EnumType.STRING)
    private Type type;
    private UUID actorId;
    @JdbcTypeCode(SqlTypes.JSON)
    private Map<String, String> details = new LinkedHashMap<>();

    protected ApplicationEvent() {
    }

    ApplicationEvent(UUID applicationId, Type type, UUID actorId, Map<String, String> details) {
        this.applicationId = applicationId;
        this.type = type;
        this.actorId = actorId;
        this.details = new LinkedHashMap<>(details);
    }

    /** Le seul détail en texte libre est l'objet d'un message ; les autres sont des identifiants. */
    void eraseFreeText() {
        if (details.containsKey("subject")) {
            Map<String, String> kept = new LinkedHashMap<>(details);
            kept.remove("subject");
            this.details = kept;
        }
    }

    UUID applicationId() {
        return applicationId;
    }

    public Type getType() {
        return type;
    }

    public UUID getActorId() {
        return actorId;
    }

    public Map<String, String> getDetails() {
        return details;
    }
}
