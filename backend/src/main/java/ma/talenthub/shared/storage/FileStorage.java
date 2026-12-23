package ma.talenthub.shared.storage;

import java.util.UUID;
import ma.talenthub.shared.tenant.TenantContext;

/**
 * Fichiers des entreprises (CV, logos), chiffrés avant envoi au stockage S3. Les emplacements sont
 * préfixés par entreprise, et l'accès à l'emplacement d'une autre entreprise est refusé.
 */
public interface FileStorage {

    void put(String key, byte[] content);

    byte[] get(String key);

    void delete(String key);

    /** Emplacement d'un nouveau fichier de l'entreprise courante : {@code tenants/{id}/{kind}/{fileId}}. */
    static String keyFor(String kind, UUID fileId) {
        return "tenants/" + TenantContext.require() + "/" + kind + "/" + fileId;
    }
}
