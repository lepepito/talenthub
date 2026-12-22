package ma.talenthub.shared.tenant;

import java.util.UUID;
import org.hibernate.context.spi.CurrentTenantIdentifierResolver;

/** Indique à Hibernate quelle valeur mettre dans les colonnes {@code @TenantId}. */
class CurrentTenantResolver implements CurrentTenantIdentifierResolver<UUID> {

    /** Valeur sans correspondance : hors contexte, aucune ligne n'est visible. */
    private static final UUID NONE = new UUID(0L, 0L);

    @Override
    public UUID resolveCurrentTenantIdentifier() {
        return TenantContext.current().orElse(NONE);
    }

    @Override
    public boolean validateExistingCurrentSessions() {
        return false;
    }
}
