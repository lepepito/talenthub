package ma.talenthub.compliance;

import java.util.UUID;

/** Un candidat a retiré son accord : les modules qui s'appuyaient dessus agissent. */
public record ConsentWithdrawn(UUID candidateId, ConsentPurpose purpose) {
}
