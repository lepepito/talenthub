package ma.talenthub.assessments.domain;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import ma.talenthub.applications.Activity;
import ma.talenthub.applications.ApplicationRef;
import ma.talenthub.applications.Applications;
import ma.talenthub.assessments.AssessmentStatus;
import ma.talenthub.assessments.QuestionType;
import ma.talenthub.assessments.domain.AssessmentViews.CandidateTest;
import ma.talenthub.assessments.domain.AssessmentViews.PublicOption;
import ma.talenthub.assessments.domain.AssessmentViews.PublicQuestion;
import ma.talenthub.assessments.domain.AssessmentViews.TakingView;
import ma.talenthub.candidates.CandidateView;
import ma.talenthub.candidates.Candidates;
import ma.talenthub.identity.CompanyDirectory;
import ma.talenthub.identity.CompanyView;
import ma.talenthub.offers.OfferCatalog;
import ma.talenthub.shared.audit.AuditTrail;
import ma.talenthub.shared.jobs.JobQueue;
import ma.talenthub.shared.tenant.TenantContext;
import ma.talenthub.shared.web.ApiException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * La passation, côté candidat : le temps et l'état sont tenus par le serveur, l'écran ne fait que les
 * montrer. Les bonnes réponses ne sortent jamais.
 */
@Service
@Transactional
public class TakingService {

    private static final int MAX_TEXT = 5_000;
    private static final int MAX_CODE = 20_000;

    private final AssessmentSessionRepository sessions;
    private final Applications applications;
    private final Candidates candidates;
    private final OfferCatalog offers;
    private final CompanyDirectory companies;
    private final AssessmentNotifier notifier;
    private final AssessmentLinks links;
    private final JobQueue jobs;
    private final AuditTrail audit;
    private final Clock clock;

    TakingService(AssessmentSessionRepository sessions, Applications applications, Candidates candidates,
            OfferCatalog offers, CompanyDirectory companies, AssessmentNotifier notifier, AssessmentLinks links,
            JobQueue jobs, AuditTrail audit, Clock clock) {
        this.sessions = sessions;
        this.applications = applications;
        this.candidates = candidates;
        this.offers = offers;
        this.companies = companies;
        this.notifier = notifier;
        this.links = links;
        this.jobs = jobs;
        this.audit = audit;
        this.clock = clock;
    }

    public TakingView view(UUID id) {
        AssessmentSession session = require(id);
        finishIfOverdue(session);
        return taking(session);
    }

    /** Lance le compte à rebours. Recharger la page ensuite ne le relance pas. */
    public TakingView start(UUID id) {
        AssessmentSession session = require(id);
        Instant now = now();
        AssessmentStatus status = session.statusAt(now);
        if (status == AssessmentStatus.SENT) {
            session.start(now);
            sessions.flush();
            jobs.enqueue(AssessmentDeadlineJob.TYPE, Map.of("sessionId", id.toString()),
                    session.dueAt().plus(AssessmentSession.GRACE).plusSeconds(1));
        } else if (status != AssessmentStatus.STARTED) {
            throw notOpen();
        }
        finishIfOverdue(session);
        return taking(session);
    }

    /** Sauvegarde au fil de l'eau : rien n'est perdu si la connexion ou l'appareil lâche. */
    public void save(UUID id, Map<String, Answer> answers) {
        AssessmentSession session = require(id);
        if (!session.accepting(now())) {
            throw ApiException.conflict("assessment.time_over", "Le temps est écoulé");
        }
        session.answer(clean(session.questions(), answers));
    }

    /**
     * Remise. Passé le délai, les réponses jointes sont ignorées : la copie part avec ce qui a été
     * enregistré à temps.
     */
    public void submit(UUID id, Map<String, Answer> answers) {
        AssessmentSession session = require(id);
        AssessmentStatus status = session.status();
        if (status == AssessmentStatus.SUBMITTED || status == AssessmentStatus.GRADED) {
            return;
        }
        if (status != AssessmentStatus.STARTED) {
            throw notOpen();
        }
        Instant now = now();
        if (session.accepting(now)) {
            session.answer(clean(session.questions(), answers));
        }
        finish(session, now);
    }

    /** Appelé à l'échéance : remet la copie dont le temps est écoulé, ou périme l'invitation ignorée. */
    void deadline(UUID id) {
        sessions.lockById(id).ifPresent(session -> {
            finishIfOverdue(session);
            if (session.statusAt(now()) == AssessmentStatus.EXPIRED) {
                session.expire();
            }
        });
    }

    /** Les tests d'une candidature, pour la page de suivi du candidat. */
    @Transactional(readOnly = true)
    public List<CandidateTest> forCandidate(UUID applicationId) {
        Instant now = now();
        return sessions.findByApplicationIdOrderByCreatedAtDesc(applicationId).stream()
                .map(session -> {
                    AssessmentStatus status = session.statusAt(now);
                    boolean open = status == AssessmentStatus.SENT || status == AssessmentStatus.STARTED;
                    return new CandidateTest(session.getId(), session.content().title(), status,
                            session.durationMinutes(), session.expiresAt(), session.submittedAt(),
                            open ? links.url(session.getId()) : null);
                })
                .filter(t -> t.status() != AssessmentStatus.CANCELLED && t.status() != AssessmentStatus.EXPIRED)
                .toList();
    }

    private void finishIfOverdue(AssessmentSession session) {
        Instant now = now();
        if (session.overdue(now)) {
            finish(session, now);
        }
    }

    private void finish(AssessmentSession session, Instant now) {
        session.submit(now);
        sessions.flush();
        ApplicationRef application = applications.find(session.applicationId()).orElseThrow();
        applications.recordActivity(application.id(), Activity.ASSESSMENT_SUBMITTED, null,
                Map.of("title", session.content().title()));
        audit.record("assessment.submitted", "application", application.id(),
                Map.of("assessmentId", session.assessmentId().toString()));
        if (session.status() == AssessmentStatus.SUBMITTED) {
            notifier.toGrade(session, application);
        } else if (Boolean.TRUE.equals(session.passed())) {
            applications.advanceAfterTest(application.id(), session.assessmentId());
        }
    }

    private TakingView taking(AssessmentSession session) {
        ApplicationRef application = applications.find(session.applicationId())
                .orElseThrow(() -> ApiException.notFound("assessment.session_not_found", "Test introuvable"));
        CandidateView candidate = candidates.get(application.candidateId());
        CompanyView company = companies.get(TenantContext.require());
        Instant now = now();
        AssessmentStatus status = session.statusAt(now);
        boolean started = status == AssessmentStatus.STARTED;
        Content content = session.content();
        return new TakingView(company.slug(), company.name(), company.brandColor(), session.locale(),
                candidate.anonymized() ? "" : candidate.firstName(),
                AssessmentNotifier.title(offers.get(application.offerId()), session.locale()), content.title(),
                content.instructions(), content.language(), session.durationMinutes(), content.questions().size(),
                status, session.expiresAt(), session.dueAt(), now,
                started ? content.questions().stream().map(TakingService::withoutSolutions).toList() : List.of(),
                started ? session.answers() : Map.of());
    }

    private static PublicQuestion withoutSolutions(Question question) {
        return new PublicQuestion(question.id(), question.type(), question.prompt(), question.points(),
                question.options().stream().map(o -> new PublicOption(o.id(), o.label())).toList(),
                question.codeLanguage(), question.starterCode());
    }

    /** Ne garde que ce qui répond à une question du test, dans les limites prévues. */
    static Map<String, Answer> clean(List<Question> questions, Map<String, Answer> given) {
        Map<String, Question> byId = questions.stream()
                .collect(Collectors.toMap(Question::id, Function.identity()));
        Map<String, Answer> result = new LinkedHashMap<>();
        given.forEach((id, answer) -> {
            Question question = byId.get(id);
            if (question == null || answer == null) {
                return;
            }
            if (question.type().automatic()) {
                Set<String> options = question.options().stream()
                        .map(Question.Option::id)
                        .collect(Collectors.toSet());
                List<String> choices = answer.choices().stream().filter(options::contains).distinct().toList();
                if (question.type() == QuestionType.SINGLE_CHOICE && choices.size() > 1) {
                    throw ApiException.badRequest("assessment.one_choice", "Une seule réponse possible");
                }
                result.put(id, new Answer(choices, null));
            } else {
                String text = answer.text() == null ? "" : answer.text().replace("\r\n", "\n");
                if (text.length() > (question.type() == QuestionType.CODE ? MAX_CODE : MAX_TEXT)) {
                    throw ApiException.badRequest("assessment.answer_too_long", "Réponse trop longue");
                }
                result.put(id, new Answer(List.of(), untouched(question, text) ? null : text));
            }
        });
        return result;
    }

    /** Un champ vide, ou le code de départ laissé tel quel, n'est pas une réponse. */
    private static boolean untouched(Question question, String text) {
        String starter = question.starterCode() == null ? "" : question.starterCode().replace("\r\n", "\n");
        return text.isBlank() || text.strip().equals(starter.strip());
    }

    private AssessmentSession require(UUID id) {
        return sessions.lockById(id)
                .orElseThrow(() -> ApiException.notFound("assessment.session_not_found", "Test introuvable"));
    }

    private Instant now() {
        return clock.instant().truncatedTo(ChronoUnit.MICROS);
    }

    private static ApiException notOpen() {
        return ApiException.conflict("assessment.not_open", "Ce test n'est plus ouvert");
    }
}
