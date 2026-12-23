package ma.talenthub.matching.domain;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import ma.talenthub.applications.ApplicationRef;
import ma.talenthub.applications.Applications;
import ma.talenthub.applications.UnmetCriterion;
import ma.talenthub.candidates.Candidates;
import ma.talenthub.identity.UserDirectory;
import ma.talenthub.identity.UserView;
import ma.talenthub.offers.OfferCatalog;
import ma.talenthub.offers.OfferView;
import ma.talenthub.parsing.CvAnalyses;
import ma.talenthub.parsing.CvAnalysisView;
import ma.talenthub.shared.audit.AuditTrail;
import ma.talenthub.shared.security.CurrentUser;
import ma.talenthub.shared.web.ApiException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Calcul, consultation et correction des scores. */
@Service
@Transactional
public class MatchingService {

    public record CorrectionView(double ratio, String note, String byName, Instant at) {
    }

    /**
     * @param ratio     après correction
     * @param points    contribution au score, sur {@code maxPoints}
     */
    public record CriterionView(String key, Criterion.Kind kind, String label, int weight, boolean required,
            Double ratio, Double computedRatio, String expected, String found, Criterion.Note note, Double points,
            Double maxPoints, CorrectionView correction) {
    }

    public record ScoreView(Integer score, Integer computedScore, int modelVersion, Instant computedAt,
            List<CriterionView> criteria) {
    }

    private final MatchScoreRepository scores;
    private final ScoringModel model;
    private final Applications applications;
    private final Candidates candidates;
    private final OfferCatalog offers;
    private final CvAnalyses analyses;
    private final UserDirectory users;
    private final AuditTrail audit;
    private final Clock clock;

    MatchingService(MatchScoreRepository scores, ScoringModel model, Applications applications, Candidates candidates,
            OfferCatalog offers, CvAnalyses analyses, UserDirectory users, AuditTrail audit, Clock clock) {
        this.scores = scores;
        this.model = model;
        this.applications = applications;
        this.candidates = candidates;
        this.offers = offers;
        this.analyses = analyses;
        this.users = users;
        this.audit = audit;
        this.clock = clock;
    }

    /** Recalcule le score d'une candidature dont le CV a été lu ; sans effet sinon. */
    public void compute(UUID applicationId) {
        ApplicationRef application = applications.find(applicationId).orElse(null);
        if (application == null || application.documentId() == null) {
            return;
        }
        CvAnalysisView analysis = analyses.find(application.documentId())
                .filter(a -> a.status() == CvAnalysisView.Status.DONE)
                .orElse(null);
        if (analysis == null) {
            return;
        }
        compute(application, offers.get(application.offerId()), analysis);
    }

    void compute(ApplicationRef application, OfferView offer, CvAnalysisView analysis) {
        String city = analysis.profile().city() != null ? analysis.profile().city()
                : candidates.get(application.candidateId()).city();
        List<Criterion> criteria = model.evaluate(offer, new ScoringModel.Candidate(analysis.profile(),
                analysis.text(), analysis.language(), city, application.expectedSalary()));
        MatchScore score = scores.findByApplicationId(application.id())
                .orElseGet(() -> new MatchScore(application.id()));
        score.compute(criteria, ScoringModel.VERSION, clock.instant());
        scores.save(score);
        publish(application.id(), score);
    }

    private void publish(UUID applicationId, MatchScore score) {
        applications.applyScore(applicationId, score.getScore(), score.unmet().stream()
                .map(c -> new UnmetCriterion(c.kind() == Criterion.Kind.LANGUAGE ? UnmetCriterion.Kind.LANGUAGE
                        : c.note() == Criterion.Note.BASIC ? UnmetCriterion.Kind.SKILL_BASIC : UnmetCriterion.Kind.SKILL,
                        c.label(), c.kind() == Criterion.Kind.LANGUAGE ? c.expected() : null))
                .toList());
    }

    @Transactional(readOnly = true)
    public ScoreView get(UUID applicationId, CurrentUser user) {
        applications.requireVisible(applicationId, user);
        return view(require(applicationId));
    }

    /** Le recruteur remplace le jugement d'un critère ; {@code ratio} nul retire la correction. */
    public ScoreView correct(UUID applicationId, String key, Double ratio, String note, CurrentUser user) {
        applications.requireVisible(applicationId, user);
        MatchScore score = require(applicationId);
        if (score.getCriteria().stream().noneMatch(c -> c.key().equals(key))) {
            throw ApiException.notFound("score.criterion_not_found", "Critère introuvable");
        }
        score.correct(key, ratio == null ? null
                : new ScoreCorrection(ratio, note == null || note.isBlank() ? null : note.strip(), user.userId(),
                        clock.instant()));
        audit.record("application.score_corrected", "application", applicationId,
                Map.of("criterion", key, "ratio", ratio == null ? "removed" : ratio.toString()));
        publish(applicationId, score);
        return view(score);
    }

    private MatchScore require(UUID applicationId) {
        return scores.findByApplicationId(applicationId)
                .orElseThrow(() -> ApiException.notFound("score.not_computed", "Cette candidature n'a pas de score"));
    }

    private ScoreView view(MatchScore score) {
        Map<UUID, UserView> authors = users.byIds(score.getCorrections().values().stream()
                .map(ScoreCorrection::by).filter(Objects::nonNull).distinct().toList());
        double weights = score.getCriteria().stream()
                .filter(c -> score.effective(c) != null)
                .mapToInt(Criterion::weight)
                .sum();
        List<CriterionView> criteria = score.getCriteria().stream().map(c -> {
            Double ratio = score.effective(c);
            ScoreCorrection correction = score.getCorrections().get(c.key());
            CorrectionView corrected = correction == null ? null
                    : new CorrectionView(correction.ratio(), correction.note(),
                            authors.containsKey(correction.by()) ? authors.get(correction.by()).fullName() : null,
                            correction.at());
            return new CriterionView(c.key(), c.kind(), c.label(), c.weight(), c.required(), ratio, c.ratio(),
                    c.expected(), c.found(), c.note(), ratio == null ? null : tenth(100 * c.weight() * ratio / weights),
                    ratio == null ? null : tenth(100 * c.weight() / weights), corrected);
        }).toList();
        return new ScoreView(score.getScore(), score.getComputedScore(), score.getModelVersion(), score.getComputedAt(),
                criteria);
    }

    private static double tenth(double value) {
        return Math.round(value * 10) / 10.0;
    }
}
