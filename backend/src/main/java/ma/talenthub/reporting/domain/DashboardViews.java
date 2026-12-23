package ma.talenthub.reporting.domain;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import ma.talenthub.applications.ApplicationSource;
import ma.talenthub.applications.StageKind;
import ma.talenthub.shared.security.Role;

public final class DashboardViews {

    /** Une barre du graphique d'activité couvre une semaine, ou un mois sur les longues périodes. */
    public enum Bucket {
        WEEK, MONTH
    }

    /**
     * @param funnel     étapes de l'offre choisie, sinon grandes phases communes à toutes les offres
     * @param recruiters {@code null} pour un responsable de recrutement
     */
    public record Dashboard(LocalDate from, LocalDate to, UUID offerId, Kpis kpis, Kpis previous,
            List<FunnelStep> funnel, List<StageDelay> stages, List<SourceRow> sources, Bucket bucket,
            List<ActivityPoint> activity, List<RecruiterLoad> recruiters) {
    }

    /**
     * @param daysToHire          de la publication de l'offre à l'embauche
     * @param daysFromApplication de la candidature à l'embauche
     * @param cost                dépenses de la période ; {@code null} si l'utilisateur ne les voit pas
     * @param firstResponseDays   délai moyen avant la première réponse de l'équipe
     * @param unanswered          candidatures en cours sans réponse depuis plus de sept jours, à ce jour
     * @param topThirdHits        embauchés classés dans le premier tiers par le score, sur {@code topThirdTotal}
     */
    public record Kpis(int received, int hired, Double daysToHire, Double daysFromApplication, BigDecimal cost,
            BigDecimal costPerHire, Double firstResponseDays, int unanswered, int topThirdHits, int topThirdTotal) {
    }

    /**
     * @param key     identifiant d'étape, ou phase commune ({@code RECEIVED}, {@code SCREENED}…)
     * @param stageId {@code null} pour une phase commune
     * @param count   candidatures de la période arrivées au moins jusque-là
     */
    public record FunnelStep(String key, UUID stageId, String name, StageKind kind, int count) {
    }

    /**
     * @param completed   passages terminés pendant la période, et leur durée
     * @param waiting     candidatures actuellement dans l'étape, et depuis combien de temps en moyenne
     */
    public record StageDelay(String key, UUID stageId, String name, StageKind kind, int completed,
            Double averageDays, Double medianDays, int waiting, Double waitingDays) {
    }

    /**
     * @param applications candidatures reçues sur la période, dont {@code interviews} parvenues à l'entretien
     * @param hires        embauches de la période
     */
    public record SourceRow(ApplicationSource source, int applications, int interviews, int hires,
            BigDecimal cost, BigDecimal costPerHire) {
    }

    public record ActivityPoint(LocalDate start, int received, int hired) {
    }

    /**
     * @param userId {@code null} pour les offres sans recruteur
     */
    public record RecruiterLoad(UUID userId, String name, Role role, int openOffers, int activeApplications,
            int unanswered, int upcomingInterviews, int pendingEvaluations, int hires) {
    }

    private DashboardViews() {
    }
}
