package ma.talenthub.matching.domain;

import java.time.Instant;
import java.util.UUID;

/** Jugement d'un recruteur qui remplace celui de la machine pour un critère. */
public record ScoreCorrection(double ratio, String note, UUID by, Instant at) {
}
