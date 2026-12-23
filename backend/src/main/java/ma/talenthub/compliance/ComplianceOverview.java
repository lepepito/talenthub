package ma.talenthub.compliance;

/** Situation de conformité de l'entreprise courante, sans aucune donnée personnelle. */
public interface ComplianceOverview {

    /**
     * @param retentionMonths durée de conservation des candidatures
     * @param expiringSoon    candidats dont les données seront effacées dans les 30 jours
     * @param erased          candidats déjà effacés ou anonymisés
     */
    record Summary(int retentionMonths, long expiringSoon, long erased) {
    }

    Summary summary();
}
