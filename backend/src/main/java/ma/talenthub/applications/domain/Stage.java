package ma.talenthub.applications.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.util.UUID;
import ma.talenthub.applications.AutoAdvance;
import ma.talenthub.applications.StageKind;
import ma.talenthub.shared.persistence.TenantOwnedEntity;

/** Étape d'un pipeline. Sans offre, elle fait partie du modèle de l'entreprise. */
@Entity
@Table(name = "pipeline_stage")
public class Stage extends TenantOwnedEntity {

    private UUID offerId;
    private int position;
    private String name;
    @Enumerated(EnumType.STRING)
    private StageKind kind;
    private String emailTemplate;
    @Enumerated(EnumType.STRING)
    private AutoAdvance autoAdvance;
    /** Test envoyé à l'arrivée dans cette étape, ou {@code null}. */
    private UUID assessmentId;

    protected Stage() {
    }

    Stage(UUID offerId, int position, String name, StageKind kind, String emailTemplate, AutoAdvance autoAdvance) {
        this.offerId = offerId;
        write(position, name, kind, emailTemplate, autoAdvance, null);
    }

    void write(int position, String name, StageKind kind, String emailTemplate, AutoAdvance autoAdvance,
            UUID assessmentId) {
        this.position = position;
        this.name = name;
        this.kind = kind;
        this.emailTemplate = emailTemplate;
        this.autoAdvance = autoAdvance;
        this.assessmentId = assessmentId;
    }

    void forgetTest() {
        this.assessmentId = null;
        if (autoAdvance == AutoAdvance.TEST_PASSED) {
            this.autoAdvance = AutoAdvance.NONE;
        }
    }

    Stage copyFor(UUID offer) {
        Stage copy = new Stage(offer, position, name, kind, emailTemplate, autoAdvance);
        copy.assessmentId = assessmentId;
        return copy;
    }

    public UUID getOfferId() {
        return offerId;
    }

    public int getPosition() {
        return position;
    }

    public String getName() {
        return name;
    }

    public StageKind getKind() {
        return kind;
    }

    public String getEmailTemplate() {
        return emailTemplate;
    }

    public AutoAdvance getAutoAdvance() {
        return autoAdvance;
    }

    public UUID getAssessmentId() {
        return assessmentId;
    }
}
