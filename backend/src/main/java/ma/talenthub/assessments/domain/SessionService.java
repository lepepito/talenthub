package ma.talenthub.assessments.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import ma.talenthub.applications.Activity;
import ma.talenthub.applications.ApplicationRef;
import ma.talenthub.applications.ApplicationStatus;
import ma.talenthub.applications.Applications;
import ma.talenthub.assessments.AssessmentStatus;
import ma.talenthub.assessments.domain.AssessmentViews.GradeInput;
import ma.talenthub.assessments.domain.AssessmentViews.GradingInput;
import ma.talenthub.assessments.domain.AssessmentViews.SendInput;
import ma.talenthub.assessments.domain.AssessmentViews.SessionSummary;
import ma.talenthub.assessments.domain.AssessmentViews.SessionView;
import ma.talenthub.assessments.domain.AssessmentViews.ToGrade;
import ma.talenthub.candidates.CandidateView;
import ma.talenthub.candidates.Candidates;
import ma.talenthub.identity.UserDirectory;
import ma.talenthub.identity.UserView;
import ma.talenthub.offers.OfferCatalog;
import ma.talenthub.offers.OfferView;
import ma.talenthub.shared.audit.AuditTrail;
import ma.talenthub.shared.jobs.JobQueue;
import ma.talenthub.shared.security.CurrentUser;
import ma.talenthub.shared.web.ApiException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Envoi des tests, suivi et correction, côté équipe. */
@Service
@Transactional
public class SessionService {

    static final int DEFAULT_VALID_DAYS = 7;
    private static final Set<Integer> EXTRA_TIME = Set.of(0, 25, 50, 100);
    private static final List<AssessmentStatus> OPEN = List.of(AssessmentStatus.SENT, AssessmentStatus.STARTED);
    private static final List<AssessmentStatus> USED = List.of(AssessmentStatus.SENT, AssessmentStatus.STARTED,
            AssessmentStatus.SUBMITTED, AssessmentStatus.GRADED);

    private final AssessmentSessionRepository sessions;
    private final AssessmentLibrary library;
    private final Applications applications;
    private final Candidates candidates;
    private final OfferCatalog offers;
    private final UserDirectory users;
    private final AssessmentNotifier notifier;
    private final AssessmentLinks links;
    private final JobQueue jobs;
    private final AuditTrail audit;
    private final Clock clock;

    SessionService(AssessmentSessionRepository sessions, AssessmentLibrary library, Applications applications,
            Candidates candidates, OfferCatalog offers, UserDirectory users, AssessmentNotifier notifier,
            AssessmentLinks links, JobQueue jobs, AuditTrail audit, Clock clock) {
        this.sessions = sessions;
        this.library = library;
        this.applications = applications;
        this.candidates = candidates;
        this.offers = offers;
        this.users = users;
        this.notifier = notifier;
        this.links = links;
        this.jobs = jobs;
        this.audit = audit;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<SessionSummary> list(UUID applicationId, CurrentUser user) {
        applications.requireVisible(applicationId, user);
        List<AssessmentSession> list = sessions.findByApplicationIdOrderByCreatedAtDesc(applicationId);
        Map<UUID, UserView> senders = senders(list);
        Instant now = clock.instant();
        return list.stream().map(s -> summary(s, senders, now)).toList();
    }

    public SessionSummary send(UUID applicationId, SendInput input, CurrentUser user) {
        ApplicationRef application = applications.requireVisible(applicationId, user);
        if (application.status() != ApplicationStatus.ACTIVE) {
            throw ApiException.conflict("application.closed", "Cette candidature est close");
        }
        Assessment assessment = library.require(input.assessmentId());
        CandidateView candidate = candidates.get(application.candidateId());
        if (candidate.email() == null || candidate.anonymized()) {
            throw ApiException.conflict("candidate.no_email", "Ce candidat n'a pas d'adresse e-mail");
        }
        int extra = input.extraTimePercent() == null ? 0 : input.extraTimePercent();
        if (!EXTRA_TIME.contains(extra)) {
            throw ApiException.badRequest("assessment.extra_time", "Temps supplémentaire : 0, 25, 50 ou 100 %");
        }
        Instant now = clock.instant();
        // Un envoi resté sans suite ne doit pas en empêcher un nouveau.
        sessions.findByApplicationIdOrderByCreatedAtDesc(applicationId).stream()
                .filter(s -> s.statusAt(now) == AssessmentStatus.EXPIRED)
                .forEach(AssessmentSession::expire);
        sessions.flush();
        if (sessions.existsByApplicationIdAndAssessmentIdAndStatusIn(applicationId, assessment.getId(), OPEN)) {
            throw ApiException.conflict("assessment.already_sent", "Ce test est déjà en attente de ce candidat");
        }
        int days = input.validDays() == null ? DEFAULT_VALID_DAYS : input.validDays();
        AssessmentSession session = dispatch(assessment, application, null, extra, days, user.userId());
        return summary(session, senders(List.of(session)), now);
    }

    /** Envoi automatique à l'arrivée dans une étape : jamais deux fois le même test. */
    void sendForStage(UUID applicationId, UUID stageId, UUID assessmentId) {
        ApplicationRef application = applications.find(applicationId).orElse(null);
        if (application == null || application.status() != ApplicationStatus.ACTIVE
                || sessions.existsByApplicationIdAndAssessmentIdAndStatusIn(applicationId, assessmentId, USED)) {
            return;
        }
        CandidateView candidate = candidates.get(application.candidateId());
        if (candidate.email() == null || candidate.anonymized()) {
            return;
        }
        library.find(assessmentId).ifPresent(
                assessment -> dispatch(assessment, application, stageId, 0, DEFAULT_VALID_DAYS, null));
    }

    private AssessmentSession dispatch(Assessment assessment, ApplicationRef application, UUID stageId, int extra,
            int days, UUID sentBy) {
        Instant now = clock.instant().truncatedTo(ChronoUnit.MICROS);
        AssessmentSession session = sessions.saveAndFlush(new AssessmentSession(assessment, application.id(),
                stageId, application.locale(), extra, sentBy, now, now.plus(Duration.ofDays(days))));
        jobs.enqueue(AssessmentDeadlineJob.TYPE, Map.of("sessionId", session.getId().toString()),
                session.expiresAt().plusSeconds(1));
        notifier.invitation(session, application, links.url(session.getId()));
        applications.recordActivity(application.id(), Activity.ASSESSMENT_SENT, sentBy,
                Map.of("title", assessment.title()));
        audit.record("assessment.sent", "application", application.id(),
                Map.of("assessmentId", assessment.getId().toString()));
        return session;
    }

    public SessionView view(UUID id, CurrentUser user) {
        AssessmentSession session = require(id);
        ApplicationRef application = applications.requireVisible(session.applicationId(), user);
        return view(session, application);
    }

    public SessionView grade(UUID id, GradingInput input, CurrentUser user) {
        AssessmentSession session = require(id);
        ApplicationRef application = applications.requireVisible(session.applicationId(), user);
        if (session.status() != AssessmentStatus.SUBMITTED && session.status() != AssessmentStatus.GRADED) {
            throw ApiException.conflict("assessment.not_submitted", "Le test n'a pas encore été remis");
        }
        Map<String, Question> questions = session.questions().stream()
                .collect(Collectors.toMap(Question::id, Function.identity()));
        Map<String, Grade> grades = new LinkedHashMap<>();
        for (GradeInput grade : input.grades()) {
            Question question = questions.get(grade.questionId());
            if (question == null) {
                throw ApiException.badRequest("assessment.unknown_question", "Question inconnue");
            }
            if (grade.points().compareTo(BigDecimal.valueOf(question.points())) > 0) {
                throw ApiException.badRequest("assessment.too_many_points",
                        "La note dépasse les points de la question");
            }
            grades.put(question.id(), new Grade(grade.points().setScale(2, RoundingMode.HALF_UP),
                    blankToNull(grade.comment())));
        }
        boolean wasGraded = session.status() == AssessmentStatus.GRADED;
        session.grade(grades, blankToNull(input.comment()), user.userId(), clock.instant());
        sessions.flush();
        audit.record("assessment.graded", "application", application.id(),
                Map.of("assessmentId", session.assessmentId().toString()));
        if (session.status() == AssessmentStatus.GRADED) {
            if (!wasGraded) {
                applications.recordActivity(application.id(), Activity.ASSESSMENT_GRADED, user.userId(),
                        Map.of("title", session.content().title(), "score", String.valueOf(session.score())));
            }
            if (Boolean.TRUE.equals(session.passed())) {
                applications.advanceAfterTest(application.id(), session.assessmentId());
            }
        }
        return view(session, application);
    }

    public void cancel(UUID id, CurrentUser user) {
        AssessmentSession session = require(id);
        applications.requireVisible(session.applicationId(), user);
        if (!session.open()) {
            throw ApiException.conflict("assessment.not_open", "Ce test ne peut plus être annulé");
        }
        session.cancel();
        audit.record("assessment.cancelled", "application", session.applicationId(),
                Map.of("assessmentId", session.assessmentId().toString()));
    }

    /** Copies qui attendent un correcteur, les plus anciennes d'abord. */
    @Transactional(readOnly = true)
    public List<ToGrade> toGrade(CurrentUser user) {
        List<AssessmentSession> submitted = sessions.findByStatusOrderBySubmittedAt(AssessmentStatus.SUBMITTED);
        Map<UUID, ApplicationRef> found = applications
                .byIds(submitted.stream().map(AssessmentSession::applicationId).distinct().toList()).stream()
                .filter(a -> a.status() == ApplicationStatus.ACTIVE && applications.canSee(a.id(), user))
                .collect(Collectors.toMap(ApplicationRef::id, Function.identity()));
        Map<UUID, OfferView> offerViews = offers.byIds(found.values().stream().map(ApplicationRef::offerId).toList());
        Map<UUID, CandidateView> people = candidates
                .byIds(found.values().stream().map(ApplicationRef::candidateId).toList());
        return submitted.stream()
                .filter(s -> found.containsKey(s.applicationId()))
                .map(s -> {
                    ApplicationRef application = found.get(s.applicationId());
                    return new ToGrade(s.getId(), application.id(), application.offerId(),
                            offerViews.get(application.offerId()).title(), name(people.get(application.candidateId())),
                            s.content().title(), s.submittedAt());
                })
                .toList();
    }

    private AssessmentSession require(UUID id) {
        return sessions.findById(id)
                .orElseThrow(() -> ApiException.notFound("assessment.session_not_found", "Test introuvable"));
    }

    private SessionView view(AssessmentSession session, ApplicationRef application) {
        CandidateView candidate = candidates.get(application.candidateId());
        Map<UUID, UserView> people = users.byIds(
                Stream.of(session.sentBy(), session.gradedBy()).filter(Objects::nonNull).toList());
        boolean submitted = session.status() == AssessmentStatus.SUBMITTED
                || session.status() == AssessmentStatus.GRADED;
        UserView grader = session.gradedBy() == null ? null : people.get(session.gradedBy());
        return new SessionView(summary(session, people, clock.instant()), application.id(), application.offerId(),
                name(candidate), session.questions(), submitted ? session.answers() : Map.of(),
                submitted ? session.grades() : Map.of(), session.gradingComment(),
                grader == null ? null : grader.fullName(), session.gradedAt(), submitted);
    }

    private Map<UUID, UserView> senders(List<AssessmentSession> list) {
        return users.byIds(list.stream().map(AssessmentSession::sentBy).filter(Objects::nonNull).distinct().toList());
    }

    static SessionSummary summary(AssessmentSession session, Map<UUID, UserView> people, Instant now) {
        UserView sender = session.sentBy() == null ? null : people.get(session.sentBy());
        return new SessionSummary(session.getId(), session.assessmentId(), session.content().title(),
                session.statusAt(now), session.sentAt(), sender == null ? null : sender.fullName(),
                session.expiresAt(), session.startedAt(), session.submittedAt(), session.score(), session.passScore(),
                session.passed(), session.durationMinutes(), session.extraTimePercent());
    }

    private static String name(CandidateView candidate) {
        return candidate == null || candidate.anonymized() ? ""
                : (candidate.firstName() + " " + candidate.lastName()).strip();
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
