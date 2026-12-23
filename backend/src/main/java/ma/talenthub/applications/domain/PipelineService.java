package ma.talenthub.applications.domain;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import ma.talenthub.applications.AutoAdvance;
import ma.talenthub.applications.StageKind;
import ma.talenthub.applications.StageTests;
import ma.talenthub.applications.TestRemoved;
import ma.talenthub.identity.CompanyDirectory;
import ma.talenthub.messaging.Messaging;
import ma.talenthub.offers.OfferCreated;
import ma.talenthub.offers.OfferDeleting;
import ma.talenthub.shared.audit.AuditTrail;
import ma.talenthub.shared.tenant.TenantContext;
import ma.talenthub.shared.web.ApiException;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Pipeline de chaque offre et modèle de l'entreprise (B2). */
@Service
@Transactional
public class PipelineService {

    /** Étape telle que saisie par le recruteur. */
    public record StageInput(UUID id, String name, StageKind kind, String emailTemplate, AutoAdvance autoAdvance,
            UUID assessmentId) {
    }

    public record StageView(UUID id, String name, StageKind kind, int position, String emailTemplate,
            AutoAdvance autoAdvance, UUID assessmentId) {
    }

    private static final int MAX_STAGES = 12;

    private static final List<StageKind> DEFAULT_KINDS = List.of(StageKind.SCREENING, StageKind.PHONE,
            StageKind.TEST, StageKind.INTERVIEW, StageKind.OFFER, StageKind.HIRED);

    private static final Map<String, List<String>> DEFAULT_NAMES = Map.of(
            "fr", List.of("Tri", "Préqualification", "Test", "Entretien", "Proposition", "Embauche"),
            "ar", List.of("الفرز", "المكالمة الأولى", "الاختبار", "المقابلة", "العرض", "التوظيف"),
            "en", List.of("Screening", "Phone screen", "Test", "Interview", "Offer", "Hired"));

    private final StageRepository stages;
    private final JobApplicationRepository applications;
    private final CompanyDirectory companies;
    private final Messaging messaging;
    private final StageTests tests;
    private final AuditTrail audit;

    PipelineService(StageRepository stages, JobApplicationRepository applications, CompanyDirectory companies,
            Messaging messaging, StageTests tests, AuditTrail audit) {
        this.stages = stages;
        this.applications = applications;
        this.companies = companies;
        this.messaging = messaging;
        this.tests = tests;
        this.audit = audit;
    }

    /** Une offre reçoit son pipeline dès sa création ; une copie reprend celui de l'originale. */
    @EventListener
    void onOfferCreated(OfferCreated event) {
        if (event.copiedFromId() != null) {
            List<Stage> source = stages.findByOfferIdOrderByPosition(event.copiedFromId());
            if (!source.isEmpty()) {
                stages.saveAll(source.stream().map(s -> s.copyFor(event.offerId())).toList());
                return;
            }
        }
        ensure(event.offerId());
    }

    /** Un test retiré de la bibliothèque n'est plus envoyé ni attendu par aucune étape. */
    @EventListener
    void onTestRemoved(TestRemoved event) {
        stages.findByAssessmentId(event.assessmentId()).forEach(Stage::forgetTest);
    }

    /** Un brouillon qui a déjà reçu des candidats ne se supprime pas. */
    @EventListener
    void onOfferDeleting(OfferDeleting event) {
        if (applications.existsByOfferId(event.offerId())) {
            throw ApiException.conflict("offer.has_applications",
                    "Cette offre a des candidatures : archivez-la plutôt que de la supprimer");
        }
    }

    /** Étapes de l'offre, créées depuis le modèle de l'entreprise si elle n'en a pas encore. */
    List<Stage> ensure(UUID offerId) {
        List<Stage> existing = stages.findByOfferIdOrderByPosition(offerId);
        if (!existing.isEmpty()) {
            return existing;
        }
        List<Stage> template = stages.findByOfferIdIsNullOrderByPosition();
        List<Stage> created = template.isEmpty()
                ? defaults(offerId)
                : template.stream().map(s -> s.copyFor(offerId)).toList();
        return stages.saveAll(created);
    }

    List<StageView> views(List<Stage> list) {
        return list.stream()
                .map(s -> new StageView(s.getId(), s.getName(), s.getKind(), s.getPosition(), s.getEmailTemplate(),
                        s.getAutoAdvance(), s.getAssessmentId()))
                .toList();
    }

    public List<StageView> pipeline(UUID offerId) {
        return views(ensure(offerId));
    }

    public List<StageView> template() {
        List<Stage> template = stages.findByOfferIdIsNullOrderByPosition();
        return views(template.isEmpty() ? defaults(null) : template);
    }

    public List<StageView> replace(UUID offerId, List<StageInput> input) {
        List<StageView> result = write(offerId, ensure(offerId), input);
        audit.record("pipeline.updated", "offer", offerId);
        return result;
    }

    public List<StageView> replaceTemplate(List<StageInput> input) {
        List<StageView> result = write(null, stages.findByOfferIdIsNullOrderByPosition(), input);
        audit.record("pipeline.template_updated", "company", TenantContext.require());
        return result;
    }

    private List<StageView> write(UUID offerId, List<Stage> current, List<StageInput> input) {
        check(input);
        Map<UUID, Stage> byId = current.stream().collect(Collectors.toMap(Stage::getId, s -> s));
        Set<UUID> kept = input.stream().map(StageInput::id).filter(Objects::nonNull).collect(Collectors.toSet());
        for (Stage stage : current) {
            if (!kept.contains(stage.getId())) {
                if (offerId != null && applications.existsByStageId(stage.getId())) {
                    throw ApiException.conflict("pipeline.stage_in_use",
                            "Déplacez d'abord les candidatures de l'étape « " + stage.getName() + " »");
                }
                stages.delete(stage);
            }
        }
        List<Stage> result = new ArrayList<>();
        for (int position = 0; position < input.size(); position++) {
            StageInput entry = input.get(position);
            Stage stage = entry.id() == null ? null : byId.get(entry.id());
            AutoAdvance rule = entry.autoAdvance() == null ? AutoAdvance.NONE : entry.autoAdvance();
            if (stage == null) {
                stage = new Stage(offerId, position, entry.name().strip(), entry.kind(), entry.emailTemplate(), rule);
            }
            stage.write(position, entry.name().strip(), entry.kind(), entry.emailTemplate(), rule,
                    entry.assessmentId());
            result.add(stages.save(stage));
        }
        stages.flush();
        return views(result);
    }

    private void check(List<StageInput> input) {
        if (input.isEmpty() || input.size() > MAX_STAGES) {
            throw ApiException.badRequest("pipeline.size", "Un pipeline compte de 1 à " + MAX_STAGES + " étapes");
        }
        Set<String> names = new HashSet<>();
        for (int i = 0; i < input.size(); i++) {
            StageInput stage = input.get(i);
            if (!names.add(stage.name().strip().toLowerCase(Locale.ROOT))) {
                throw ApiException.badRequest("pipeline.duplicate_name", "Deux étapes portent le même nom");
            }
            if (stage.kind() == StageKind.HIRED && (i != input.size() - 1 || i == 0)) {
                throw ApiException.badRequest("pipeline.hired_last", "L'embauche est la dernière étape");
            }
            if (stage.emailTemplate() != null && !messaging.templateExists(stage.emailTemplate())) {
                throw ApiException.badRequest("template.not_found", "Modèle de message introuvable");
            }
            checkTest(stage);
        }
    }

    private void checkTest(StageInput stage) {
        UUID test = stage.assessmentId();
        if (test != null && stage.kind() != StageKind.TEST) {
            throw ApiException.badRequest("pipeline.test_stage", "Seule une étape « test » envoie un test");
        }
        if (test != null && !tests.available(test)) {
            throw ApiException.badRequest("assessment.not_found", "Test introuvable");
        }
        if (stage.autoAdvance() == AutoAdvance.TEST_PASSED && (test == null || !tests.hasPassScore(test))) {
            throw ApiException.badRequest("pipeline.test_required",
                    "Choisissez un test avec un seuil de réussite pour faire avancer après réussite");
        }
    }

    private List<Stage> defaults(UUID offerId) {
        List<String> names = DEFAULT_NAMES.getOrDefault(
                companies.get(TenantContext.require()).defaultLocale(), DEFAULT_NAMES.get("fr"));
        List<Stage> result = new ArrayList<>();
        for (int i = 0; i < DEFAULT_KINDS.size(); i++) {
            StageKind kind = DEFAULT_KINDS.get(i);
            // Le candidat est prévenu quand il est attendu quelque part : test ou entretien.
            String email = kind == StageKind.TEST || kind == StageKind.INTERVIEW ? Messaging.STAGE_ADVANCED : null;
            result.add(new Stage(offerId, i, names.get(i), kind, email, AutoAdvance.NONE));
        }
        return result;
    }
}
