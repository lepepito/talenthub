package ma.talenthub.candidates;

import java.time.Instant;
import java.util.UUID;

public record CandidateView(UUID id, String firstName, String lastName, String email, String phone, String city,
        String locale, Instant createdAt, Instant lastActivityAt) {
}
