package ma.talenthub.compliance;

import java.time.Instant;
import java.util.UUID;

public record ConsentView(UUID id, ConsentPurpose purpose, UUID applicationId, String textVersion, String locale,
        Instant grantedAt, Instant withdrawnAt) {
}
