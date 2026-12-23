package ma.talenthub.candidates.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import ma.talenthub.candidates.CandidateContact;
import ma.talenthub.candidates.CandidateView;
import ma.talenthub.shared.persistence.TenantOwnedEntity;

@Entity
@Table(name = "candidate")
public class Candidate extends TenantOwnedEntity {

    private String firstName;
    private String lastName;
    private String email;
    private String emailNormalized;
    private String phone;
    private String phoneNormalized;
    private String city;
    private String locale;
    private Instant updatedAt;
    private Instant lastActivityAt;
    private UUID mergedInto;
    private Instant mergedAt;
    private Instant anonymizedAt;

    protected Candidate() {
    }

    Candidate(CandidateContact contact, String emailNormalized, Instant now) {
        this.firstName = text(contact.firstName());
        this.lastName = text(contact.lastName());
        this.email = emailNormalized == null ? null : contact.email().strip();
        this.emailNormalized = emailNormalized;
        this.phone = blankToNull(contact.phone());
        this.phoneNormalized = Phones.normalize(contact.phone());
        this.city = blankToNull(contact.city());
        this.locale = contact.locale();
        this.updatedAt = now;
        this.lastActivityAt = now;
    }

    /** Modification par la personne elle-même ; l'adresse e-mail n'est pas concernée. */
    void edit(CandidateContact contact, Instant now) {
        firstName = text(contact.firstName());
        lastName = text(contact.lastName());
        phone = blankToNull(contact.phone());
        phoneNormalized = Phones.normalize(contact.phone());
        city = blankToNull(contact.city());
        locale = contact.locale() == null ? locale : contact.locale();
        updatedAt = now;
        lastActivityAt = now;
    }

    /** Complète les champs encore vides, sans jamais remplacer une valeur connue. */
    void complete(CandidateContact contact, Instant now) {
        if (firstName.isEmpty()) {
            firstName = text(contact.firstName());
        }
        if (lastName.isEmpty()) {
            lastName = text(contact.lastName());
        }
        if (phone == null) {
            phone = blankToNull(contact.phone());
            phoneNormalized = Phones.normalize(contact.phone());
        }
        if (city == null) {
            city = blankToNull(contact.city());
        }
        updatedAt = now;
        lastActivityAt = now;
    }

    /** Coordonnées lues dans le CV : seulement celles qui manquent. */
    /**
     * Reprend ce que le profil absorbé savait de plus. La fusion est un geste du recruteur : elle ne
     * compte pas comme une activité du candidat, dont dépend la durée de conservation.
     */
    void absorb(Candidate absorbed, Instant now) {
        Instant activity = lastActivityAt.isAfter(absorbed.lastActivityAt) ? lastActivityAt : absorbed.lastActivityAt;
        complete(absorbed.contact(), now);
        lastActivityAt = activity;
    }

    void completeContact(String cvPhone, String cvCity) {
        if (phone == null) {
            phone = blankToNull(cvPhone);
            phoneNormalized = Phones.normalize(cvPhone);
        }
        if (city == null) {
            city = blankToNull(cvCity);
        }
    }

    /** Reprend l'adresse d'un profil absorbé quand celui-ci n'en avait pas. */
    void takeEmail(String address, String normalized) {
        email = address;
        emailNormalized = normalized;
    }

    void releaseEmail() {
        email = null;
        emailNormalized = null;
    }

    void redirectTo(UUID kept, Instant now) {
        mergedInto = kept;
        mergedAt = mergedAt == null ? now : mergedAt;
        updatedAt = now;
    }

    /**
     * Efface l'identité. La fiche reste, sans nom ni coordonnées, pour que les candidatures comptent
     * toujours dans les statistiques.
     */
    void anonymize(Instant now) {
        firstName = "Candidat";
        lastName = "anonymisé";
        email = null;
        emailNormalized = null;
        phone = null;
        phoneNormalized = null;
        city = null;
        anonymizedAt = anonymizedAt == null ? now : anonymizedAt;
        updatedAt = now;
    }

    boolean isAnonymized() {
        return anonymizedAt != null;
    }

    Instant lastActivityAt() {
        return lastActivityAt;
    }

    CandidateContact contact() {
        return new CandidateContact(firstName, lastName, email, phone, city, locale);
    }

    UUID getMergedInto() {
        return mergedInto;
    }

    CandidateView toView() {
        return new CandidateView(getId(), firstName, lastName, email, phone, city, locale, getCreatedAt(),
                lastActivityAt, isAnonymized());
    }

    private static String text(String value) {
        return value == null ? "" : value.strip();
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
