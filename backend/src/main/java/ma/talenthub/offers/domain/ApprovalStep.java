package ma.talenthub.offers.domain;

import java.time.Instant;
import java.util.UUID;
import ma.talenthub.offers.ApprovalDecision;

/** Une étape d'une demande, figée à sa création (enregistrée en JSON avec la demande). */
public record ApprovalStep(String name, UUID approverId, ApprovalDecision decision, String comment,
        Instant decidedAt) {

    static ApprovalStep waiting(String name, UUID approverId) {
        return new ApprovalStep(name, approverId, ApprovalDecision.PENDING, null, null);
    }
}
