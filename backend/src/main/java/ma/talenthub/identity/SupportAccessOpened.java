package ma.talenthub.identity;

import java.time.Instant;
import java.util.UUID;

/** L'éditeur a ouvert un accès de support (lecture seule) ; publié dans la transaction de l'entreprise. */
public record SupportAccessOpened(UUID companyId, String reason, Instant until) {
}
