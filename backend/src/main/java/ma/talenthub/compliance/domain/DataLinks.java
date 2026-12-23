package ma.talenthub.compliance.domain;

import java.nio.ByteBuffer;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import ma.talenthub.compliance.DataRights;
import ma.talenthub.shared.crypto.SignedTokens;
import org.springframework.stereotype.Component;

/** Liens « mes données », signés et valables un jour. */
@Component
public class DataLinks {

    public record Reference(UUID tenantId, UUID candidateId, DataRights.Request request, Instant expiresAt) {
    }

    static final Duration VALIDITY = Duration.ofHours(24);

    private static final String PURPOSE = "donnees";
    private static final int LENGTH = 16 + 16 + 1 + 8;

    private final SignedTokens tokens;
    private final Clock clock;

    DataLinks(SignedTokens tokens, Clock clock) {
        this.tokens = tokens;
        this.clock = clock;
    }

    String create(UUID tenantId, UUID candidateId, DataRights.Request request) {
        ByteBuffer payload = ByteBuffer.allocate(LENGTH)
                .putLong(tenantId.getMostSignificantBits()).putLong(tenantId.getLeastSignificantBits())
                .putLong(candidateId.getMostSignificantBits()).putLong(candidateId.getLeastSignificantBits())
                .put((byte) request.ordinal())
                .putLong(clock.instant().plus(VALIDITY).getEpochSecond());
        return tokens.sign(PURPOSE, payload.array());
    }

    public Optional<Reference> read(String token) {
        return tokens.verify(PURPOSE, token)
                .filter(bytes -> bytes.length == LENGTH)
                .map(bytes -> {
                    ByteBuffer payload = ByteBuffer.wrap(bytes);
                    return new Reference(new UUID(payload.getLong(), payload.getLong()),
                            new UUID(payload.getLong(), payload.getLong()),
                            DataRights.Request.values()[payload.get()],
                            Instant.ofEpochSecond(payload.getLong()));
                })
                .filter(r -> r.expiresAt().isAfter(clock.instant()));
    }
}
