package ma.talenthub.candidates;

import java.time.Instant;
import java.util.UUID;

/** @param anonymized identité effacée (durée de conservation dépassée ou demande du candidat) */
public record CandidateView(UUID id, String firstName, String lastName, String email, String phone, String city,
        String locale, Instant createdAt, Instant lastActivityAt, boolean anonymized) {
}
