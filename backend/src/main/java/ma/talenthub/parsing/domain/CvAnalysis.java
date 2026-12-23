package ma.talenthub.parsing.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import ma.talenthub.parsing.CvAnalysisView;
import ma.talenthub.parsing.CvProfile;
import ma.talenthub.shared.persistence.TenantOwnedEntity;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** Résultat de l'analyse d'un document d'un candidat. */
@Entity
@Table(name = "cv_analysis")
class CvAnalysis extends TenantOwnedEntity {

    private UUID documentId;
    @Enumerated(EnumType.STRING)
    private CvAnalysisView.Status status;
    @Enumerated(EnumType.STRING)
    private CvAnalysisView.Method method;
    private String language;
    private String content;
    @JdbcTypeCode(SqlTypes.JSON)
    private CvProfile profile;
    private boolean edited;
    private String error;
    private int parserVersion;
    private Instant analyzedAt;

    protected CvAnalysis() {
    }

    CvAnalysis(UUID documentId) {
        this.documentId = documentId;
        this.status = CvAnalysisView.Status.PENDING;
        this.profile = CvProfile.empty();
    }

    void restart() {
        this.status = CvAnalysisView.Status.PENDING;
        this.error = null;
        this.edited = false;
    }

    void complete(String content, CvAnalysisView.Method method, String language, CvProfile profile,
            int parserVersion, Instant now) {
        this.status = CvAnalysisView.Status.DONE;
        this.content = content;
        this.method = method;
        this.language = language;
        this.profile = profile;
        this.error = null;
        this.parserVersion = parserVersion;
        this.analyzedAt = now;
    }

    /** Le texte lu, même inexploitable, est gardé pour aider à la saisie manuelle. */
    void fail(String error, String content, CvAnalysisView.Method method, Instant now) {
        this.status = CvAnalysisView.Status.FAILED;
        this.error = error;
        this.content = content;
        this.method = method;
        this.analyzedAt = now;
    }

    void correct(CvProfile corrected, Instant now) {
        if (status != CvAnalysisView.Status.DONE) {
            this.method = CvAnalysisView.Method.MANUAL;
        }
        this.status = CvAnalysisView.Status.DONE;
        this.profile = corrected;
        this.edited = true;
        this.error = null;
        this.analyzedAt = now;
    }

    boolean isPending() {
        return status == CvAnalysisView.Status.PENDING;
    }

    UUID getDocumentId() {
        return documentId;
    }

    CvProfile getProfile() {
        return profile == null ? CvProfile.empty() : profile;
    }

    CvAnalysisView toView() {
        return new CvAnalysisView(documentId, status, method, language, content, getProfile(), edited, error,
                parserVersion, analyzedAt);
    }
}
