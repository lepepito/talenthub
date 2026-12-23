package ma.talenthub.shared.quota;

import java.time.Instant;

/** Utilisation d'une ressource par l'entreprise courante, fournie par le module qui la détient. */
public interface UsageSource {

    Metric metric();

    /**
     * @param monthStart début du mois en cours pour l'entreprise ; ignoré pour les ressources qui ne
     *                   se comptent pas au mois
     */
    long current(Instant monthStart);
}
