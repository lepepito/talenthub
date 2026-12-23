package ma.talenthub.shared.privacy;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * Les données personnelles d'un candidat détenues par un module (E2). Chaque module les exporte et
 * les efface lui-même ; la conformité les parcourt toutes, dans la transaction de l'entreprise.
 *
 * <p>L'ordre donné par {@code @Order} va des données dont les autres dépendent (la fiche, puis les
 * candidatures) vers les dépendantes. L'effacement se fait dans l'ordre inverse.
 */
public interface PersonalData {

    /** Ajoute à la personne ce que ce module sait d'elle : profils réunis, candidatures. */
    default DataSubject complete(DataSubject subject) {
        return subject;
    }

    /** Nom de la rubrique dans l'export. */
    String section();

    /** Contenu de la rubrique, sérialisé en JSON. */
    Object export(DataSubject subject);

    default List<DataFile> files(DataSubject subject) {
        return List.of();
    }

    /** Dernière activité connue de ce module, qui fait courir la durée de conservation. */
    default Optional<Instant> lastActivity(DataSubject subject) {
        return Optional.empty();
    }

    /** Supprime ou rend anonyme. Les candidatures restent, sans identité, pour les statistiques. */
    void erase(DataSubject subject, Erasure reason);
}
