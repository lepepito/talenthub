package ma.talenthub.reporting.domain;

import java.util.List;
import java.util.UUID;
import java.util.function.Function;
import ma.talenthub.identity.CompanyDirectory;
import ma.talenthub.offers.OfferCatalog;
import ma.talenthub.reporting.domain.EquityStatistics.Sample;
import ma.talenthub.reporting.domain.EquityViews.DimensionKey;
import ma.talenthub.reporting.domain.EquityViews.EquityReport;
import ma.talenthub.shared.security.CurrentUser;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Contrôle d'équité (C6) : le score est-il réparti de la même façon selon les groupes ? Les groupes
 * viennent du questionnaire facultatif et de données déjà connues (langue du CV, ville, source). Le
 * score ne lit aucune des réponses au questionnaire.
 */
@Service
@Transactional(readOnly = true)
public class EquityService {

    private static final String ROWS = """
            SELECT a.score, a.source, initcap(lower(nullif(btrim(c.city), ''))) AS city, v.language,
                   d.gender, d.age_range,
                   EXISTS (SELECT 1 FROM stage_visit s WHERE s.application_id = a.id
                            AND s.stage_kind IN ('INTERVIEW', 'OFFER', 'HIRED')) AS interviewed
              FROM job_application a
              JOIN candidate c ON c.id = a.candidate_id
              LEFT JOIN cv_analysis v ON v.document_id = a.cv_document_id
              LEFT JOIN self_declaration d ON d.application_id = a.id
             WHERE a.status <> 'MERGED' AND a.score IS NOT NULL AND c.anonymized_at IS NULL
               AND (CAST(:offer AS uuid) IS NULL OR a.offer_id = CAST(:offer AS uuid))
            """;

    private record Row(String source, String city, String language, String gender, String ageRange, Sample sample) {
    }

    private final JdbcClient jdbc;
    private final CompanyDirectory companies;
    private final OfferCatalog offers;

    EquityService(JdbcClient jdbc, CompanyDirectory companies, OfferCatalog offers) {
        this.jdbc = jdbc;
        this.companies = companies;
        this.offers = offers;
    }

    public EquityReport report(UUID offerId, CurrentUser user) {
        if (offerId != null) {
            offers.get(offerId);
        }
        List<Row> rows = jdbc.sql(ROWS)
                .param("offer", offerId)
                .query((rs, i) -> new Row(rs.getString("source"), rs.getString("city"), rs.getString("language"),
                        rs.getString("gender"), rs.getString("age_range"),
                        new Sample(rs.getInt("score"), rs.getBoolean("interviewed"))))
                .list();
        int declared = (int) rows.stream().filter(r -> r.gender() != null || r.ageRange() != null).count();
        return new EquityReport(offerId, rows.size(), declared, companies.get(user.tenantId()).equityQuestionnaire(),
                EquityStatistics.MINIMUM_GROUP,
                List.of(dimension(DimensionKey.GENDER, rows, Row::gender),
                        dimension(DimensionKey.AGE, rows, Row::ageRange),
                        dimension(DimensionKey.LANGUAGE, rows, Row::language),
                        dimension(DimensionKey.CITY, rows, Row::city),
                        dimension(DimensionKey.SOURCE, rows, Row::source)));
    }

    private static EquityViews.Dimension dimension(DimensionKey key, List<Row> rows, Function<Row, String> value) {
        return EquityStatistics.dimension(key, rows, value, Row::sample);
    }
}
