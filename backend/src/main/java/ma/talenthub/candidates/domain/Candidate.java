package ma.talenthub.candidates.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.Instant;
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

    CandidateView toView() {
        return new CandidateView(getId(), firstName, lastName, email, phone, city, locale, getCreatedAt(),
                lastActivityAt);
    }

    private static String text(String value) {
        return value == null ? "" : value.strip();
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
