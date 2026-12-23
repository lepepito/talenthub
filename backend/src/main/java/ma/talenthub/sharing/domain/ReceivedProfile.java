package ma.talenthub.sharing.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.util.UUID;
import ma.talenthub.shared.persistence.TenantOwnedEntity;

/** Copie d'un profil transmis par un cabinet, chez le client. */
@Entity
@Table(name = "received_profile")
public class ReceivedProfile extends TenantOwnedEntity {

    public enum Status {
        /** En attente d'une décision du client. */
        NEW,
        /** Ajouté à une offre : la personne fait désormais partie de ses candidats. */
        ADDED,
        DISMISSED,
        /** La personne a repris son accord. */
        WITHDRAWN,
        ERASED
    }

    private UUID shareId;
    private UUID agencyId;
    private String agencyName;
    private String firstName;
    private String lastName;
    private String email;
    private String phone;
    private String city;
    private String locale;
    private String presentation;
    private String cvFilename;
    private String cvContentType;
    private String cvKey;
    @Enumerated(EnumType.STRING)
    private Status status;
    private UUID candidateId;
    private UUID applicationId;

    protected ReceivedProfile() {
    }

    ReceivedProfile(IncomingProfile profile) {
        this.shareId = profile.shareId();
        this.agencyId = profile.agencyId();
        this.agencyName = profile.agencyName();
        this.firstName = profile.firstName();
        this.lastName = profile.lastName();
        this.email = profile.email();
        this.phone = profile.phone();
        this.city = profile.city();
        this.locale = profile.locale() == null ? "fr" : profile.locale();
        this.presentation = profile.presentation();
        this.status = Status.NEW;
    }

    void attach(String filename, String contentType, String key) {
        this.cvFilename = filename;
        this.cvContentType = contentType;
        this.cvKey = key;
    }

    /** Les coordonnées et le CV vivent désormais dans la fiche du candidat. */
    void added(UUID candidate, UUID application) {
        this.status = Status.ADDED;
        this.candidateId = candidate;
        this.applicationId = application;
        this.email = null;
        this.phone = null;
        this.city = null;
        this.cvFilename = null;
        this.cvContentType = null;
        this.cvKey = null;
    }

    /** Il ne reste que la trace : qui a transmis, quand, et ce qu'il en est advenu. */
    void clear(Status next) {
        this.status = next;
        this.firstName = null;
        this.lastName = null;
        this.email = null;
        this.phone = null;
        this.city = null;
        this.presentation = null;
        this.cvFilename = null;
        this.cvContentType = null;
        this.cvKey = null;
    }

    void moveTo(UUID candidate) {
        this.candidateId = candidate;
    }

    public UUID getShareId() {
        return shareId;
    }

    public String getAgencyName() {
        return agencyName;
    }

    public String getFirstName() {
        return firstName;
    }

    public String getLastName() {
        return lastName;
    }

    public String getEmail() {
        return email;
    }

    public String getPhone() {
        return phone;
    }

    public String getCity() {
        return city;
    }

    public String getLocale() {
        return locale;
    }

    public String getPresentation() {
        return presentation;
    }

    public String getCvFilename() {
        return cvFilename;
    }

    public String getCvContentType() {
        return cvContentType;
    }

    public String getCvKey() {
        return cvKey;
    }

    public Status getStatus() {
        return status;
    }

    public UUID getCandidateId() {
        return candidateId;
    }

    public UUID getApplicationId() {
        return applicationId;
    }
}
