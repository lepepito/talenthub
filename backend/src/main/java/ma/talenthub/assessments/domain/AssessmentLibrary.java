package ma.talenthub.assessments.domain;

import java.time.Clock;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import ma.talenthub.applications.StageTests;
import ma.talenthub.applications.TestRemoved;
import ma.talenthub.assessments.QuestionType;
import ma.talenthub.assessments.domain.AssessmentViews.AssessmentInput;
import ma.talenthub.assessments.domain.AssessmentViews.AssessmentSummary;
import ma.talenthub.assessments.domain.AssessmentViews.AssessmentView;
import ma.talenthub.assessments.domain.AssessmentViews.OptionInput;
import ma.talenthub.assessments.domain.AssessmentViews.QuestionInput;
import ma.talenthub.shared.audit.AuditTrail;
import ma.talenthub.shared.web.ApiException;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** La bibliothèque de tests de l'entreprise. */
@Service
@Transactional
public class AssessmentLibrary implements StageTests {

    private final AssessmentRepository assessments;
    private final AssessmentSessionRepository sessions;
    private final AuditTrail audit;
    private final Clock clock;
    private final ApplicationEventPublisher events;

    AssessmentLibrary(AssessmentRepository assessments, AssessmentSessionRepository sessions, AuditTrail audit,
            Clock clock, ApplicationEventPublisher events) {
        this.assessments = assessments;
        this.sessions = sessions;
        this.audit = audit;
        this.clock = clock;
        this.events = events;
    }

    @Transactional(readOnly = true)
    public List<AssessmentSummary> list() {
        return assessments.findByArchivedAtIsNullOrderByTitle().stream().map(AssessmentLibrary::summary).toList();
    }

    @Transactional(readOnly = true)
    public AssessmentView get(UUID id) {
        return view(require(id));
    }

    public AssessmentView create(AssessmentInput input) {
        Assessment assessment = new Assessment(input.language());
        write(assessment, input);
        assessments.saveAndFlush(assessment);
        audit.record("assessment.saved", "assessment", assessment.getId());
        return view(assessment);
    }

    /** Les tests déjà envoyés gardent leur contenu d'origine. */
    public AssessmentView update(UUID id, AssessmentInput input) {
        Assessment assessment = require(id);
        write(assessment, input);
        assessments.flush();
        audit.record("assessment.saved", "assessment", id);
        return view(assessment);
    }

    /**
     * Retire le test de la bibliothèque. Archivé plutôt que supprimé : les copies passées et les étapes
     * du pipeline y font référence.
     */
    public void archive(UUID id) {
        require(id).archive(clock.instant());
        events.publishEvent(new TestRemoved(id));
        audit.record("assessment.archived", "assessment", id);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean available(UUID assessmentId) {
        return find(assessmentId).isPresent();
    }

    @Override
    @Transactional(readOnly = true)
    public boolean hasPassScore(UUID assessmentId) {
        return find(assessmentId).map(a -> a.passScore() != null).orElse(false);
    }

    Optional<Assessment> find(UUID id) {
        return assessments.findById(id).filter(a -> !a.archived());
    }

    Assessment require(UUID id) {
        return find(id).orElseThrow(() -> ApiException.notFound("assessment.not_found", "Test introuvable"));
    }

    private static void write(Assessment assessment, AssessmentInput input) {
        List<Question> questions = new ArrayList<>();
        Set<String> ids = new HashSet<>();
        for (QuestionInput question : input.questions()) {
            questions.add(question(question, ids));
        }
        assessment.write(input.title().strip(), blankToNull(input.instructions()), input.language(),
                input.durationMinutes(), input.passScore(), questions);
    }

    private static Question question(QuestionInput input, Set<String> ids) {
        String id = identifier(input.id(), ids);
        List<OptionInput> given = input.options() == null ? List.of() : input.options();
        List<Question.Option> options = new ArrayList<>();
        String codeLanguage = null;
        String starterCode = null;
        if (input.type().automatic()) {
            long correct = given.stream().filter(OptionInput::correct).count();
            if (given.size() < 2) {
                throw invalid("Proposez au moins deux réponses");
            }
            if (input.type() == QuestionType.SINGLE_CHOICE && correct != 1) {
                throw invalid("Une question à choix unique a exactement une bonne réponse");
            }
            if (correct == 0) {
                throw invalid("Cochez au moins une bonne réponse");
            }
            Set<String> optionIds = new HashSet<>();
            given.forEach(o -> options.add(
                    new Question.Option(identifier(o.id(), optionIds), o.label().strip(), o.correct())));
        } else if (input.type() == QuestionType.CODE) {
            codeLanguage = blankToNull(input.codeLanguage());
            starterCode = input.starterCode() == null || input.starterCode().isBlank() ? null : input.starterCode();
        }
        return new Question(id, input.type(), input.prompt().strip(), input.points(), options, codeLanguage,
                starterCode);
    }

    /** L'identifiant gardé d'une version à l'autre, ou un nouveau. */
    private static String identifier(String given, Set<String> taken) {
        String id = given != null && given.matches("[A-Za-z0-9-]{1,40}") && !taken.contains(given)
                ? given
                : UUID.randomUUID().toString().substring(0, 8);
        taken.add(id);
        return id;
    }

    private static ApiException invalid(String detail) {
        return ApiException.badRequest("assessment.invalid_question", detail);
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }

    private static AssessmentSummary summary(Assessment assessment) {
        List<Question> questions = assessment.questions();
        return new AssessmentSummary(assessment.getId(), assessment.title(), assessment.language(),
                assessment.durationMinutes(), assessment.passScore(), questions.size(),
                questions.stream().mapToInt(Question::points).sum(),
                questions.stream().allMatch(q -> q.type().automatic()));
    }

    private static AssessmentView view(Assessment assessment) {
        return new AssessmentView(assessment.getId(), assessment.title(), assessment.instructions(),
                assessment.language(), assessment.durationMinutes(), assessment.passScore(), assessment.questions());
    }
}
