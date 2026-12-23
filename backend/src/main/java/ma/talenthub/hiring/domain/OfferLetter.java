package ma.talenthub.hiring.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;
import ma.talenthub.hiring.LetterStatus;
import ma.talenthub.shared.persistence.TenantOwnedEntity;

/** Une lettre d'offre, de son brouillon à la signature (ou au refus) du candidat. */
@Entity
@Table(name = "offer_letter")
public class OfferLetter extends TenantOwnedEntity {

    /** Au-delà, il faut demander un nouveau code. */
    static final int MAX_CODE_ATTEMPTS = 5;

    private UUID applicationId;
    private String locale;
    /** Seuls DRAFT, SENT, SIGNED, DECLINED et CANCELLED sont enregistrés. */
    @Enumerated(EnumType.STRING)
    private LetterStatus status;
    private String content;
    private LocalDate respondBy;
    private UUID createdBy;
    private Instant sentAt;
    private Instant viewedAt;
    private Instant signedAt;
    private Instant declinedAt;
    private String declineReason;
    private String signerName;
    private String signerIp;
    private String signerAgent;
    private String documentKey;
    private String documentSha256;
    private String signedKey;
    private String codeHash;
    private Instant codeExpiresAt;
    private int codeAttempts;

    protected OfferLetter() {
    }

    OfferLetter(UUID applicationId, String locale, String content, LocalDate respondBy, UUID createdBy) {
        this.applicationId = applicationId;
        this.locale = locale;
        this.status = LetterStatus.DRAFT;
        this.content = content;
        this.respondBy = respondBy;
        this.createdBy = createdBy;
    }

    void edit(String content, LocalDate respondBy) {
        this.content = content;
        this.respondBy = respondBy;
    }

    void send(String key, String sha256, Instant at) {
        this.status = LetterStatus.SENT;
        this.documentKey = key;
        this.documentSha256 = sha256;
        this.sentAt = at;
    }

    void viewed(Instant at) {
        if (viewedAt == null) {
            viewedAt = at;
        }
    }

    void newCode(String hash, Duration validity, Instant now) {
        this.codeHash = hash;
        this.codeExpiresAt = now.plus(validity);
        this.codeAttempts = 0;
    }

    /** Vérifie le code à usage unique ; chaque essai raté compte. */
    boolean useCode(String hash, Instant now) {
        if (codeHash == null || codeExpiresAt.isBefore(now) || codeAttempts >= MAX_CODE_ATTEMPTS) {
            return false;
        }
        if (!Objects.equals(codeHash, hash)) {
            codeAttempts++;
            return false;
        }
        codeHash = null;
        return true;
    }

    void sign(String name, String ip, String agent, String key, Instant at) {
        this.status = LetterStatus.SIGNED;
        this.signerName = name;
        this.signerIp = ip;
        this.signerAgent = agent;
        this.signedKey = key;
        this.signedAt = at;
    }

    void decline(String reason, Instant at) {
        this.status = LetterStatus.DECLINED;
        this.declineReason = reason;
        this.declinedAt = at;
        this.codeHash = null;
    }

    void cancel() {
        this.status = LetterStatus.CANCELLED;
        this.codeHash = null;
    }

    void moveTo(UUID keptApplicationId) {
        this.applicationId = keptApplicationId;
    }

    /** Effacement des données : on garde les dates et l'issue, pas le texte ni les fichiers. */
    void forget() {
        if (status == LetterStatus.DRAFT || status == LetterStatus.SENT) {
            cancel();
        }
        this.content = "";
        this.declineReason = null;
        this.signerName = null;
        this.signerIp = null;
        this.signerAgent = null;
        this.documentKey = null;
        this.signedKey = null;
        this.codeHash = null;
    }

    /** L'état présenté, qui tient compte de la consultation et de la date limite. */
    LetterStatus shownStatus(LocalDate today) {
        if (status != LetterStatus.SENT) {
            return status;
        }
        if (respondBy.isBefore(today)) {
            return LetterStatus.EXPIRED;
        }
        return viewedAt == null ? LetterStatus.SENT : LetterStatus.VIEWED;
    }

    /** En attente d'une réponse du candidat. */
    boolean isAwaiting(LocalDate today) {
        return status == LetterStatus.SENT && !respondBy.isBefore(today);
    }

    public UUID getApplicationId() {
        return applicationId;
    }

    public String getLocale() {
        return locale;
    }

    public LetterStatus getStatus() {
        return status;
    }

    public String getContent() {
        return content;
    }

    public LocalDate getRespondBy() {
        return respondBy;
    }

    public UUID getCreatedBy() {
        return createdBy;
    }

    public Instant getSentAt() {
        return sentAt;
    }

    public Instant getViewedAt() {
        return viewedAt;
    }

    public Instant getSignedAt() {
        return signedAt;
    }

    public Instant getDeclinedAt() {
        return declinedAt;
    }

    public String getDeclineReason() {
        return declineReason;
    }

    public String getSignerName() {
        return signerName;
    }

    public String getDocumentKey() {
        return documentKey;
    }

    public String getDocumentSha256() {
        return documentSha256;
    }

    public String getSignedKey() {
        return signedKey;
    }
}
