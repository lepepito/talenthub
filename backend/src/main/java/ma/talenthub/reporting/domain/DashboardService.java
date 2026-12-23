package ma.talenthub.reporting.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import ma.talenthub.applications.ApplicationSource;
import ma.talenthub.applications.StageKind;
import ma.talenthub.identity.CompanyDirectory;
import ma.talenthub.identity.UserDirectory;
import ma.talenthub.identity.UserView;
import ma.talenthub.offers.OfferCatalog;
import ma.talenthub.offers.OfferView;
import ma.talenthub.reporting.domain.DashboardViews.ActivityPoint;
import ma.talenthub.reporting.domain.DashboardViews.Bucket;
import ma.talenthub.reporting.domain.DashboardViews.Dashboard;
import ma.talenthub.reporting.domain.DashboardViews.FunnelStep;
import ma.talenthub.reporting.domain.DashboardViews.Kpis;
import ma.talenthub.reporting.domain.DashboardViews.RecruiterLoad;
import ma.talenthub.reporting.domain.DashboardViews.SourceRow;
import ma.talenthub.reporting.domain.DashboardViews.StageDelay;
import ma.talenthub.shared.security.CurrentUser;
import ma.talenthub.shared.security.Role;
import ma.talenthub.shared.web.ApiException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Indicateurs du recrutement (E4). Les volumes (reçues, entonnoir, entretiens) portent sur les
 * candidatures reçues pendant la période ; les embauches, les dépenses et les délais sur ce qui s'est
 * passé pendant la période. Une purge de conservation ne les change pas : les candidatures
 * anonymisées restent comptées. Un responsable de recrutement ne voit que ses offres, sans les
 * dépenses ni la charge de l'équipe.
 */
@Service
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
public class DashboardService {

    static final int MAX_DAYS = 1096;

    private static final int DEFAULT_DAYS = 90;
    private static final int WEEKLY_UP_TO_DAYS = 182;
    private static final Duration UNANSWERED_AFTER = Duration.ofDays(7);
    private static final Duration UPCOMING = Duration.ofDays(14);

    /** Candidatures vues par l'utilisateur : hors doublons fusionnés, filtrées par offre et responsable. */
    private static final String APPS = """
            WITH apps AS (
                SELECT a.id, a.offer_id, a.status, a.source, a.applied_at, a.score, o.recruiter_id,
                       coalesce(o.published_at, o.created_at) AS opened_at,
                       c.anonymized_at IS NOT NULL AS erased,
                       EXISTS (SELECT 1 FROM stage_visit v WHERE v.application_id = a.id
                                AND v.stage_kind IN ('INTERVIEW', 'OFFER', 'HIRED')) AS interviewed
                  FROM job_application a
                  JOIN offer o ON o.id = a.offer_id
                  JOIN candidate c ON c.id = a.candidate_id
                 WHERE a.status <> 'MERGED'
                   AND (CAST(:offer AS uuid) IS NULL OR a.offer_id = CAST(:offer AS uuid))
                   AND (CAST(:manager AS uuid) IS NULL OR o.manager_id = CAST(:manager AS uuid))
            ),
            hires AS (
                SELECT p.*, (SELECT max(v.entered_at) FROM stage_visit v
                              WHERE v.application_id = p.id AND v.stage_kind = 'HIRED') AS hired_at
                  FROM apps p WHERE p.status = 'HIRED'
            ),
            responses AS (
                SELECT p.id, p.status, p.applied_at, p.erased,
                       (SELECT min(e.created_at) FROM application_event e
                         WHERE e.application_id = p.id AND e.actor_id IS NOT NULL
                           AND e.type IN ('STAGE_CHANGED', 'REJECTED', 'MESSAGE_SENT',
                                          'INTERVIEW_PROPOSED', 'KNOCKOUT_OVERRIDDEN')) AS responded_at
                  FROM apps p WHERE p.source <> 'MANUAL'
            )
            """;

    private final JdbcClient jdbc;
    private final CompanyDirectory companies;
    private final OfferCatalog offers;
    private final UserDirectory users;
    private final Clock clock;

    DashboardService(JdbcClient jdbc, CompanyDirectory companies, OfferCatalog offers, UserDirectory users,
            Clock clock) {
        this.jdbc = jdbc;
        this.companies = companies;
        this.offers = offers;
        this.users = users;
        this.clock = clock;
    }

    /** Ce que la requête filtre : une période de jours entiers dans le fuseau de l'entreprise. */
    private record Scope(UUID offer, UUID manager, ZoneId zone, LocalDate from, LocalDate to) {

        OffsetDateTime start() {
            return from.atStartOfDay(zone).toOffsetDateTime();
        }

        OffsetDateTime end() {
            return to.plusDays(1).atStartOfDay(zone).toOffsetDateTime();
        }

        long days() {
            return ChronoUnit.DAYS.between(from, to) + 1;
        }

        Scope previous() {
            return new Scope(offer, manager, zone, from.minusDays(days()), from.minusDays(1));
        }
    }

    public Dashboard build(LocalDate from, LocalDate to, UUID offerId, CurrentUser user) {
        UUID manager = user.role() == Role.HIRING_MANAGER ? user.userId() : null;
        if (offerId != null) {
            OfferView offer = offers.get(offerId);
            if (manager != null && !manager.equals(offer.managerId())) {
                throw ApiException.notFound("offer.not_found", "Offre introuvable");
            }
        }
        ZoneId zone = ZoneId.of(companies.get(user.tenantId()).timezone());
        LocalDate last = to != null ? to : LocalDate.ofInstant(clock.instant(), zone);
        LocalDate first = from != null ? from : last.minusDays(DEFAULT_DAYS - 1);
        if (first.isAfter(last) || ChronoUnit.DAYS.between(first, last) >= MAX_DAYS) {
            throw ApiException.badRequest("dashboard.invalid_period", "La période demandée n'est pas valable");
        }
        Scope scope = new Scope(offerId, manager, zone, first, last);
        boolean costs = manager == null;
        Bucket bucket = scope.days() <= WEEKLY_UP_TO_DAYS ? Bucket.WEEK : Bucket.MONTH;

        return new Dashboard(first, last, offerId, kpis(scope, costs), kpis(scope.previous(), costs),
                offerId != null ? offerFunnel(scope) : commonFunnel(scope),
                offerId != null ? offerDelays(scope) : commonDelays(scope),
                sources(scope, costs), bucket, activity(scope, bucket),
                manager == null ? recruiters(scope) : null);
    }

    private JdbcClient.StatementSpec query(String sql, Scope scope) {
        Instant now = clock.instant();
        return jdbc.sql(sql)
                .param("offer", scope.offer())
                .param("manager", scope.manager())
                .param("start", scope.start())
                .param("end", scope.end())
                .param("from", scope.from())
                .param("to", scope.to())
                .param("zone", scope.zone().getId())
                .param("now", at(now))
                .param("overdue", at(now.minus(UNANSWERED_AFTER)))
                .param("upcoming", at(now.plus(UPCOMING)));
    }

    private Kpis kpis(Scope scope, boolean costs) {
        record Figures(int received, int hired, Double toHire, Double fromApplication, Double firstResponse,
                int unanswered) {
        }
        Figures figures = query(APPS + """
                SELECT (SELECT count(*) FROM apps WHERE applied_at >= :start AND applied_at < :end) AS received,
                       (SELECT count(*) FROM hires WHERE hired_at >= :start AND hired_at < :end) AS hired,
                       (SELECT avg(extract(epoch FROM greatest(hired_at - opened_at, interval '0')) / 86400)
                          FROM hires WHERE hired_at >= :start AND hired_at < :end) AS to_hire,
                       (SELECT avg(extract(epoch FROM hired_at - applied_at) / 86400)
                          FROM hires WHERE hired_at >= :start AND hired_at < :end) AS from_application,
                       (SELECT avg(extract(epoch FROM responded_at - applied_at) / 86400) FROM responses
                         WHERE applied_at >= :start AND applied_at < :end) AS first_response,
                       (SELECT count(*) FROM responses WHERE status = 'ACTIVE' AND NOT erased
                           AND responded_at IS NULL AND applied_at < :overdue) AS unanswered
                """, scope)
                .query((rs, n) -> new Figures(rs.getInt("received"), rs.getInt("hired"), days(rs, "to_hire"),
                        days(rs, "from_application"), days(rs, "first_response"), rs.getInt("unanswered")))
                .single();

        // Qualité du classement (§2) : embauchés classés dans le premier tiers des candidats de leur offre.
        int[] topThird = query(APPS + """
                , ranked AS (
                    SELECT id, rank() OVER (PARTITION BY offer_id ORDER BY score DESC) AS position,
                           count(*) OVER (PARTITION BY offer_id) AS total
                      FROM apps WHERE score IS NOT NULL
                )
                SELECT count(*) FILTER (WHERE r.position <= ceil(r.total / 3.0)) AS hits, count(*) AS total
                  FROM hires h JOIN ranked r ON r.id = h.id
                 WHERE h.hired_at >= :start AND h.hired_at < :end
                """, scope)
                .query((rs, n) -> new int[] {rs.getInt("hits"), rs.getInt("total")})
                .single();

        BigDecimal cost = null;
        BigDecimal costPerHire = null;
        if (costs) {
            cost = query("""
                    SELECT coalesce(sum(amount), 0) FROM recruitment_expense
                     WHERE spent_on >= :from AND spent_on <= :to
                       AND (CAST(:offer AS uuid) IS NULL OR offer_id = CAST(:offer AS uuid))
                    """, scope)
                    .query(BigDecimal.class)
                    .single();
            costPerHire = perHire(cost, figures.hired());
        }
        return new Kpis(figures.received(), figures.hired(), figures.toHire(), figures.fromApplication(), cost,
                costPerHire, figures.firstResponse(), figures.unanswered(), topThird[0], topThird[1]);
    }

    /** Étapes de l'offre : une candidature arrivée à une étape a passé toutes les précédentes. */
    private List<FunnelStep> offerFunnel(Scope scope) {
        return query(APPS + """
                , reached AS (
                    SELECT p.id, coalesce(max(s.position), 0) AS position
                      FROM apps p
                      LEFT JOIN stage_visit v ON v.application_id = p.id
                      LEFT JOIN pipeline_stage s ON s.id = v.stage_id
                     WHERE p.applied_at >= :start AND p.applied_at < :end
                     GROUP BY p.id
                )
                SELECT s.id, s.name, s.kind, (SELECT count(*) FROM reached r WHERE r.position >= s.position) AS total
                  FROM pipeline_stage s WHERE s.offer_id = CAST(:offer AS uuid) ORDER BY s.position
                """, scope)
                .query((rs, n) -> {
                    UUID id = rs.getObject("id", UUID.class);
                    return new FunnelStep(id.toString(), id, rs.getString("name"),
                            StageKind.valueOf(rs.getString("kind")), rs.getInt("total"));
                })
                .list();
    }

    /** Toutes offres confondues, les pipelines diffèrent : on regroupe en grandes phases. */
    private List<FunnelStep> commonFunnel(Scope scope) {
        record Phase(String key, StageKind kind) {
        }
        List<Phase> phases = List.of(new Phase("RECEIVED", null), new Phase("SCREENED", StageKind.PHONE),
                new Phase("INTERVIEW", StageKind.INTERVIEW), new Phase("OFFER", StageKind.OFFER),
                new Phase("HIRED", StageKind.HIRED));
        List<Integer> counts = query(APPS + """
                , reached AS (
                    SELECT p.id, coalesce(max(CASE v.stage_kind WHEN 'PHONE' THEN 2 WHEN 'TEST' THEN 2
                               WHEN 'INTERVIEW' THEN 3 WHEN 'OFFER' THEN 4 WHEN 'HIRED' THEN 5 ELSE 1 END), 1) AS rank
                      FROM apps p
                      LEFT JOIN stage_visit v ON v.application_id = p.id
                     WHERE p.applied_at >= :start AND p.applied_at < :end
                     GROUP BY p.id
                )
                SELECT step, (SELECT count(*) FROM reached WHERE rank >= step) AS total
                  FROM generate_series(1, 5) AS step ORDER BY step
                """, scope)
                .query((rs, n) -> rs.getInt("total"))
                .list();
        List<FunnelStep> funnel = new ArrayList<>();
        for (int i = 0; i < phases.size(); i++) {
            funnel.add(new FunnelStep(phases.get(i).key(), null, null, phases.get(i).kind(), counts.get(i)));
        }
        return funnel;
    }

    private static final String DELAY_COLUMNS = """
            count(v.id) FILTER (WHERE v.left_at >= :start AND v.left_at < :end) AS completed,
            avg(extract(epoch FROM v.left_at - v.entered_at) / 86400)
                FILTER (WHERE v.left_at >= :start AND v.left_at < :end) AS average,
            percentile_cont(0.5) WITHIN GROUP (ORDER BY extract(epoch FROM v.left_at - v.entered_at) / 86400)
                FILTER (WHERE v.left_at >= :start AND v.left_at < :end) AS median,
            count(v.id) FILTER (WHERE v.left_at IS NULL AND p.status = 'ACTIVE' AND NOT p.erased) AS waiting,
            avg(extract(epoch FROM CAST(:now AS timestamptz) - v.entered_at) / 86400)
                FILTER (WHERE v.left_at IS NULL AND p.status = 'ACTIVE' AND NOT p.erased) AS waiting_days
            """;

    private List<StageDelay> offerDelays(Scope scope) {
        return query(APPS + "SELECT s.id, s.name, s.kind, " + DELAY_COLUMNS + """
                  FROM pipeline_stage s
                  LEFT JOIN (stage_visit v JOIN apps p ON p.id = v.application_id) ON v.stage_id = s.id
                 WHERE s.offer_id = CAST(:offer AS uuid) AND s.kind <> 'HIRED'
                 GROUP BY s.id, s.name, s.kind, s.position
                 ORDER BY s.position
                """, scope)
                .query((rs, n) -> {
                    UUID id = rs.getObject("id", UUID.class);
                    return delay(rs, id.toString(), id, rs.getString("name"), StageKind.valueOf(rs.getString("kind")));
                })
                .list();
    }

    private List<StageDelay> commonDelays(Scope scope) {
        return query(APPS + "SELECT v.stage_kind, " + DELAY_COLUMNS + """
                  FROM stage_visit v JOIN apps p ON p.id = v.application_id
                 WHERE v.stage_kind <> 'HIRED'
                 GROUP BY v.stage_kind
                 ORDER BY array_position(ARRAY['SCREENING','PHONE','TEST','INTERVIEW','OFFER','OTHER']::varchar[],
                                         v.stage_kind)
                """, scope)
                .query((rs, n) -> {
                    StageKind kind = StageKind.valueOf(rs.getString("stage_kind"));
                    return delay(rs, kind.name(), null, null, kind);
                })
                .list();
    }

    private static StageDelay delay(ResultSet rs, String key, UUID stageId, String name, StageKind kind)
            throws SQLException {
        return new StageDelay(key, stageId, name, kind, rs.getInt("completed"), days(rs, "average"),
                days(rs, "median"), rs.getInt("waiting"), days(rs, "waiting_days"));
    }

    private List<SourceRow> sources(Scope scope, boolean costs) {
        Map<ApplicationSource, int[]> volumes = new EnumMap<>(ApplicationSource.class);
        query(APPS + """
                SELECT p.source,
                       count(*) FILTER (WHERE p.applied_at >= :start AND p.applied_at < :end) AS applications,
                       count(*) FILTER (WHERE p.applied_at >= :start AND p.applied_at < :end AND p.interviewed)
                           AS interviews,
                       count(*) FILTER (WHERE h.hired_at >= :start AND h.hired_at < :end) AS hires
                  FROM apps p
                  LEFT JOIN hires h ON h.id = p.id
                 GROUP BY p.source
                """, scope)
                .query(rs -> {
                    volumes.put(ApplicationSource.valueOf(rs.getString("source")), new int[] {
                            rs.getInt("applications"), rs.getInt("interviews"), rs.getInt("hires")});
                });
        Map<ApplicationSource, BigDecimal> spent = new EnumMap<>(ApplicationSource.class);
        if (costs) {
            query("""
                    SELECT source, sum(amount) AS total FROM recruitment_expense
                     WHERE spent_on >= :from AND spent_on <= :to AND source IS NOT NULL
                       AND (CAST(:offer AS uuid) IS NULL OR offer_id = CAST(:offer AS uuid))
                     GROUP BY source
                    """, scope)
                    .query(rs -> {
                        spent.put(ApplicationSource.valueOf(rs.getString("source")), rs.getBigDecimal("total"));
                    });
        }
        Set<ApplicationSource> present = new LinkedHashSet<>(volumes.keySet());
        present.addAll(spent.keySet());
        return present.stream()
                .map(source -> {
                    int[] v = volumes.getOrDefault(source, new int[3]);
                    BigDecimal cost = spent.get(source);
                    return new SourceRow(source, v[0], v[1], v[2], cost, perHire(cost, v[2]));
                })
                .filter(row -> row.applications() > 0 || row.hires() > 0 || row.cost() != null)
                .sorted(Comparator.comparingInt(SourceRow::hires).thenComparingInt(SourceRow::applications).reversed())
                .toList();
    }

    private List<ActivityPoint> activity(Scope scope, Bucket bucket) {
        Map<LocalDate, int[]> points = new HashMap<>();
        for (LocalDate start = truncate(scope.from(), bucket); !start.isAfter(scope.to());
                start = bucket == Bucket.WEEK ? start.plusWeeks(1) : start.plusMonths(1)) {
            points.put(start, new int[2]);
        }
        count(points, 0, scope, bucket, "SELECT applied_at AS happened_at FROM apps");
        count(points, 1, scope, bucket, "SELECT hired_at AS happened_at FROM hires");
        return points.entrySet().stream()
                .sorted(Map.Entry.comparingByKey())
                .map(e -> new ActivityPoint(e.getKey(), e.getValue()[0], e.getValue()[1]))
                .toList();
    }

    private void count(Map<LocalDate, int[]> points, int column, Scope scope, Bucket bucket, String events) {
        query(APPS + """
                SELECT CAST(date_trunc(:unit, happened_at AT TIME ZONE :zone) AS date) AS start, count(*) AS total
                  FROM (%s) e
                 WHERE happened_at >= :start AND happened_at < :end
                 GROUP BY 1
                """.formatted(events), scope)
                .param("unit", bucket.name().toLowerCase())
                .query(rs -> {
                    int[] point = points.get(rs.getObject("start", LocalDate.class));
                    if (point != null) {
                        point[column] = rs.getInt("total");
                    }
                });
    }

    private static LocalDate truncate(LocalDate date, Bucket bucket) {
        return bucket == Bucket.WEEK
                ? date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                : date.withDayOfMonth(1);
    }

    /** Charge par recruteur : offres publiées, candidatures en cours, entretiens et avis à venir. */
    private List<RecruiterLoad> recruiters(Scope scope) {
        Map<UUID, int[]> load = new HashMap<>();
        // Colonnes : offres, candidatures en cours, sans réponse, entretiens, avis, embauches.
        collect(load, scope, """
                SELECT recruiter_id AS user_id, count(*) AS total FROM offer
                 WHERE status = 'PUBLISHED' AND (CAST(:offer AS uuid) IS NULL OR id = CAST(:offer AS uuid))
                 GROUP BY recruiter_id
                """, 0);
        collect(load, scope, APPS + """
                SELECT recruiter_id AS user_id, count(*) AS total FROM apps
                 WHERE status = 'ACTIVE' AND NOT erased GROUP BY recruiter_id
                """, 1);
        collect(load, scope, APPS + """
                SELECT p.recruiter_id AS user_id, count(*) AS total FROM responses r JOIN apps p ON p.id = r.id
                 WHERE r.status = 'ACTIVE' AND NOT r.erased AND r.responded_at IS NULL AND r.applied_at < :overdue
                 GROUP BY p.recruiter_id
                """, 2);
        collect(load, scope, APPS + """
                SELECT part.user_id, count(*) AS total
                  FROM interview i
                  JOIN interview_participant part ON part.interview_id = i.id
                  JOIN apps p ON p.id = i.application_id
                 WHERE i.status = 'CONFIRMED' AND i.starts_at >= :now AND i.starts_at < :upcoming
                 GROUP BY part.user_id
                """, 3);
        // Même définition que la page « Mes avis ».
        collect(load, scope, APPS + """
                , expected AS (
                    SELECT user_id, application_id, stage_id FROM evaluation_access WHERE requested_at IS NOT NULL
                    UNION
                    SELECT part.user_id, i.application_id, i.stage_id
                      FROM interview i JOIN interview_participant part ON part.interview_id = i.id
                     WHERE i.status = 'CONFIRMED' AND i.starts_at < :now AND i.stage_id IS NOT NULL
                    UNION
                    SELECT evaluator_id, application_id, stage_id FROM evaluation WHERE submitted_at IS NULL
                )
                SELECT x.user_id, count(*) AS total
                  FROM expected x
                  JOIN apps p ON p.id = x.application_id AND p.status = 'ACTIVE' AND NOT p.erased
                 WHERE NOT EXISTS (SELECT 1 FROM evaluation e WHERE e.application_id = x.application_id
                                    AND e.stage_id = x.stage_id AND e.evaluator_id = x.user_id
                                    AND e.submitted_at IS NOT NULL)
                   AND NOT EXISTS (SELECT 1 FROM evaluation_access r WHERE r.application_id = x.application_id
                                    AND r.stage_id = x.stage_id AND r.user_id = x.user_id
                                    AND r.revealed_at IS NOT NULL)
                 GROUP BY x.user_id
                """, 4);
        collect(load, scope, APPS + """
                SELECT recruiter_id AS user_id, count(*) AS total FROM hires
                 WHERE hired_at >= :start AND hired_at < :end GROUP BY recruiter_id
                """, 5);

        // Les recruteurs figurent même sans charge : c'est ce qu'on veut comparer.
        users.activeUsers().stream()
                .filter(u -> u.role() == Role.RECRUITER)
                .forEach(u -> load.computeIfAbsent(u.id(), id -> new int[6]));
        Map<UUID, UserView> names = users.byIds(load.keySet().stream().filter(id -> id != null).toList());

        return load.entrySet().stream()
                .map(e -> {
                    UserView member = e.getKey() == null ? null : names.get(e.getKey());
                    int[] v = e.getValue();
                    return new RecruiterLoad(e.getKey(), member == null ? null : member.fullName(),
                            member == null ? null : member.role(), v[0], v[1], v[2], v[3], v[4], v[5]);
                })
                .sorted(Comparator.comparing((RecruiterLoad r) -> r.userId() == null)
                        .thenComparing(Comparator.comparingInt(RecruiterLoad::activeApplications).reversed())
                        .thenComparing(r -> r.name() == null ? "" : r.name()))
                .toList();
    }

    private void collect(Map<UUID, int[]> load, Scope scope, String sql, int column) {
        query(sql, scope).query(rs -> {
            load.computeIfAbsent(rs.getObject("user_id", UUID.class), id -> new int[6])[column] = rs.getInt("total");
        });
    }

    private static OffsetDateTime at(Instant instant) {
        return instant.atOffset(ZoneOffset.UTC);
    }

    /** Une durée en jours, à une décimale ; {@code null} sans donnée. */
    private static Double days(ResultSet rs, String column) throws SQLException {
        BigDecimal value = rs.getBigDecimal(column);
        return value == null ? null : value.setScale(1, RoundingMode.HALF_UP).doubleValue();
    }

    private static BigDecimal perHire(BigDecimal cost, int hires) {
        return cost == null || cost.signum() == 0 || hires == 0
                ? null
                : cost.divide(BigDecimal.valueOf(hires), 0, RoundingMode.HALF_UP);
    }
}
