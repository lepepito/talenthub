package ma.talenthub.evaluations.domain;

import java.time.Clock;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import ma.talenthub.applications.Applications;
import ma.talenthub.applications.StageRef;
import ma.talenthub.identity.CompanyDirectory;
import ma.talenthub.offers.OfferCatalog;
import ma.talenthub.offers.OfferView;
import ma.talenthub.shared.Ids;
import ma.talenthub.shared.audit.AuditTrail;
import ma.talenthub.shared.security.CurrentUser;
import ma.talenthub.shared.security.Role;
import ma.talenthub.shared.tenant.TenantContext;
import ma.talenthub.shared.web.ApiException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Les grilles d'évaluation, une par étape du pipeline d'une offre. */
@Service
@Transactional
public class ScorecardService {

    public record Grid(UUID stageId, List<Criterion> criteria, boolean configured) {
    }

    public record CriterionInput(UUID id, String label, int weight) {
    }

    private final ScorecardRepository scorecards;
    private final Applications applications;
    private final OfferCatalog offers;
    private final CompanyDirectory companies;
    private final AuditTrail audit;
    private final Clock clock;

    ScorecardService(ScorecardRepository scorecards, Applications applications, OfferCatalog offers,
            CompanyDirectory companies, AuditTrail audit, Clock clock) {
        this.scorecards = scorecards;
        this.applications = applications;
        this.offers = offers;
        this.companies = companies;
        this.audit = audit;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public Grid get(UUID offerId, UUID stageId, CurrentUser user) {
        requireStage(offerId, stageId, user);
        return grids(List.of(stageId)).get(stageId);
    }

    public Grid save(UUID offerId, UUID stageId, List<CriterionInput> input, CurrentUser user) {
        requireStage(offerId, stageId, user);
        List<Criterion> criteria = new ArrayList<>();
        Set<UUID> ids = new HashSet<>();
        Set<String> labels = new HashSet<>();
        for (CriterionInput item : input) {
            String label = item.label().strip();
            if (!labels.add(label.toLowerCase(Locale.ROOT))) {
                throw ApiException.badRequest("scorecard.duplicate", "Deux critères portent le même nom : " + label);
            }
            UUID id = item.id() != null && ids.add(item.id()) ? item.id() : Ids.next();
            criteria.add(new Criterion(id, label, item.weight()));
        }
        Scorecard scorecard = scorecards.findByStageId(stageId).orElseGet(() -> new Scorecard(offerId, stageId));
        scorecard.write(criteria, user.userId(), clock.instant());
        scorecards.save(scorecard);
        audit.record("scorecard.updated", "offer", offerId, Map.of("stage", stageId.toString()));
        return new Grid(stageId, criteria, true);
    }

    /** La grille de chaque étape : celle de l'équipe, sinon celle proposée par défaut. */
    Map<UUID, Grid> grids(Collection<UUID> stageIds) {
        Map<UUID, Scorecard> saved = scorecards.findByStageIdIn(stageIds).stream()
                .collect(Collectors.toMap(Scorecard::stageId, Function.identity()));
        String locale = companies.get(TenantContext.require()).defaultLocale();
        return stageIds.stream().distinct().collect(Collectors.toMap(Function.identity(), id -> saved.containsKey(id)
                ? new Grid(id, saved.get(id).criteria(), true)
                : new Grid(id, DefaultScorecard.forStage(id, locale), false)));
    }

    private StageRef requireStage(UUID offerId, UUID stageId, CurrentUser user) {
        OfferView offer = offers.get(offerId);
        if (user.role() == Role.HIRING_MANAGER && !user.userId().equals(offer.managerId())) {
            throw ApiException.notFound("offer.not_found", "Offre introuvable");
        }
        return applications.stages(offerId).stream()
                .filter(s -> s.id().equals(stageId))
                .findFirst()
                .orElseThrow(() -> ApiException.notFound("stage.not_found", "Étape introuvable"));
    }
}
