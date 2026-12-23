package ma.talenthub.reporting.domain;

import java.util.List;
import java.util.UUID;

/** Répartition des scores par groupe (C6). Aucun groupe de moins de {@code minimumGroup} personnes. */
public final class EquityViews {

    public enum DimensionKey {
        GENDER,
        AGE,
        LANGUAGE,
        CITY,
        SOURCE;

        /** Réponses du questionnaire, visibles nulle part ailleurs : leur anonymat est protégé. */
        boolean selfDeclared() {
            return this == GENDER || this == AGE;
        }
    }

    /**
     * @param candidates candidatures notées, anonymisées et doublons exclus
     * @param declared   parmi elles, celles qui ont répondu au questionnaire
     */
    public record EquityReport(UUID offerId, int candidates, int declared, boolean questionnaireEnabled,
            int minimumGroup, List<Dimension> dimensions) {
    }

    /** @param hidden candidatures des groupes trop petits pour être détaillés */
    public record Dimension(DimensionKey key, List<Group> groups, int hidden) {
    }

    /**
     * @param value          valeur du groupe ; {@code null} : non renseignée
     * @param low            scores inférieurs à 40
     * @param medium         scores de 40 à 69
     * @param high           scores de 70 et plus
     * @param highRatio      part des scores élevés rapportée à celle du groupe le mieux noté
     * @param interviewRatio part des entretiens rapportée à celle du groupe le plus reçu
     */
    public record Group(String value, int count, double meanScore, double medianScore, int low, int medium, int high,
            int interviewed, Double highRatio, Double interviewRatio) {
    }

    private EquityViews() {
    }
}
