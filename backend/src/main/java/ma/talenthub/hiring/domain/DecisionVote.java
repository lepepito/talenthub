package ma.talenthub.hiring.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import ma.talenthub.hiring.VoteChoice;
import ma.talenthub.shared.persistence.TenantOwnedEntity;

/** L'avis attendu d'une personne ; sans choix tant qu'elle n'a pas répondu. */
@Entity
@Table(name = "decision_vote")
public class DecisionVote extends TenantOwnedEntity {

    private UUID decisionId;
    private UUID userId;
    @Enumerated(EnumType.STRING)
    private VoteChoice choice;
    private String comment;
    private Instant votedAt;

    protected DecisionVote() {
    }

    DecisionVote(UUID decisionId, UUID userId) {
        this.decisionId = decisionId;
        this.userId = userId;
    }

    void cast(VoteChoice choice, String comment, Instant at) {
        this.choice = choice;
        this.comment = comment;
        this.votedAt = at;
    }

    void forgetComment() {
        this.comment = null;
    }

    public UUID getDecisionId() {
        return decisionId;
    }

    public UUID getUserId() {
        return userId;
    }

    public VoteChoice getChoice() {
        return choice;
    }

    public String getComment() {
        return comment;
    }

    public Instant getVotedAt() {
        return votedAt;
    }
}
