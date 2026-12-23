package ma.talenthub.assessments.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.List;
import ma.talenthub.shared.persistence.TenantOwnedEntity;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** Un test de la bibliothèque de l'entreprise. */
@Entity
@Table(name = "assessment")
class Assessment extends TenantOwnedEntity {

    private String title;
    private String instructions;
    private String language;
    private int durationMinutes;
    private Integer passScore;
    @JdbcTypeCode(SqlTypes.JSON)
    private List<Question> questions = List.of();
    private Instant archivedAt;

    protected Assessment() {
    }

    Assessment(String language) {
        this.language = language;
    }

    void write(String title, String instructions, String language, int durationMinutes, Integer passScore,
            List<Question> questions) {
        this.title = title;
        this.instructions = instructions;
        this.language = language;
        this.durationMinutes = durationMinutes;
        this.passScore = passScore;
        this.questions = List.copyOf(questions);
    }

    void archive(Instant at) {
        this.archivedAt = at;
    }

    Content content() {
        return new Content(title, instructions, language, questions);
    }

    String title() {
        return title;
    }

    String instructions() {
        return instructions;
    }

    String language() {
        return language;
    }

    int durationMinutes() {
        return durationMinutes;
    }

    Integer passScore() {
        return passScore;
    }

    List<Question> questions() {
        return questions;
    }

    boolean archived() {
        return archivedAt != null;
    }
}
