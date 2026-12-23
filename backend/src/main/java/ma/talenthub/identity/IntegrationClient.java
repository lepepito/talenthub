package ma.talenthub.identity;

import java.util.UUID;

/**
 * Partenaire authentifié par sa clé d'API.
 *
 * @param channel nature de la source des candidatures qu'il envoie, par exemple {@code JOB_BOARD}
 */
public record IntegrationClient(UUID keyId, UUID tenantId, String name, String channel) {

    public static final String ROLE = "INTEGRATION";
}
