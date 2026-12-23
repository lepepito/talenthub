package ma.talenthub.parsing.domain;

import java.time.Clock;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import ma.talenthub.candidates.Candidates;
import ma.talenthub.candidates.DocumentContent;
import ma.talenthub.parsing.CvAnalyses;
import ma.talenthub.parsing.CvAnalysisView;
import ma.talenthub.parsing.CvAnalyzed;
import ma.talenthub.parsing.CvProfile;
import ma.talenthub.parsing.Referential;
import ma.talenthub.parsing.TextFolding;
import ma.talenthub.shared.jobs.JobQueue;
import ma.talenthub.shared.upload.DocumentType;
import ma.talenthub.shared.web.ApiException;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cycle de vie des analyses : mise en file, lecture du fichier par le worker, correction par un
 * recruteur. La lecture elle-même se fait hors transaction, elle peut durer plusieurs secondes.
 */
@Service
@Transactional
public class CvAnalysisService implements CvAnalyses {

    static final String PARSE_JOB = "cv.parse";
    private static final int MIN_LETTERS = 40;

    private final CvAnalysisRepository analyses;
    private final Candidates candidates;
    private final Referential referential;
    private final JobQueue jobs;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    CvAnalysisService(CvAnalysisRepository analyses, Candidates candidates, Referential referential, JobQueue jobs,
            ApplicationEventPublisher events, Clock clock) {
        this.analyses = analyses;
        this.candidates = candidates;
        this.referential = referential;
        this.jobs = jobs;
        this.events = events;
        this.clock = clock;
    }

    @Override
    public void request(UUID documentId) {
        if (analyses.findByDocumentId(documentId).isEmpty()) {
            analyses.save(new CvAnalysis(documentId));
            enqueue(documentId);
        }
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<CvAnalysisView> find(UUID documentId) {
        return analyses.findByDocumentId(documentId).map(CvAnalysis::toView);
    }

    @Override
    @Transactional(readOnly = true)
    public Map<UUID, CvAnalysisView> byDocuments(Collection<UUID> documentIds) {
        return analyses.findByDocumentIdIn(documentIds).stream()
                .map(CvAnalysis::toView)
                .collect(Collectors.toMap(CvAnalysisView::documentId, Function.identity()));
    }

    @Override
    public void retry(UUID documentId) {
        CvAnalysis analysis = analyses.findByDocumentId(documentId).orElse(null);
        if (analysis == null) {
            request(documentId);
            return;
        }
        analysis.restart();
        enqueue(documentId);
    }

    @Override
    public CvAnalysisView correct(UUID documentId, Correction correction) {
        CvAnalysis analysis = analyses.findByDocumentId(documentId)
                .orElseThrow(() -> ApiException.notFound("cv.analysis_not_found", "Ce CV n'a pas encore été analysé"));
        if (analysis.isPending()) {
            throw ApiException.conflict("cv.analysis_pending", "L'analyse est en cours : réessayez dans un instant");
        }
        analysis.correct(apply(analysis.getProfile(), correction), clock.instant());
        analyses.flush();
        events.publishEvent(new CvAnalyzed(documentId, true));
        return analysis.toView();
    }

    private CvProfile apply(CvProfile current, Correction correction) {
        Integer experience = correction.experienceMonths() != null
                ? correction.experienceMonths() : current.experienceMonths();
        List<CvProfile.SkillMention> skills = correction.skills() == null
                ? current.skills() : skills(current.skills(), correction.skills());
        return new CvProfile(current.firstName(), current.lastName(), current.email(), current.phone(),
                correction.city() != null ? correction.city().strip() : current.city(), current.headline(),
                experience, current.internshipMonths(),
                correction.educationLevel() != null ? correction.educationLevel() : current.educationLevel(),
                current.experiences(), current.education(), skills,
                correction.languages() != null ? correction.languages() : current.languages());
    }

    /** Les noms saisis sont rapprochés du référentiel ; une mention déjà trouvée garde sa position. */
    private List<CvProfile.SkillMention> skills(List<CvProfile.SkillMention> current, List<String> names) {
        Map<String, CvProfile.SkillMention> known = current.stream()
                .collect(Collectors.toMap(CvProfile.SkillMention::id, Function.identity(), (a, b) -> a));
        Map<String, CvProfile.SkillMention> result = new LinkedHashMap<>();
        for (String name : names) {
            if (name == null || name.isBlank()) {
                continue;
            }
            var skill = referential.skill(name);
            String id = skill.map(Referential.Skill::id).orElseGet(() -> "custom:" + TextFolding.key(name));
            result.putIfAbsent(id, known.getOrDefault(id, new CvProfile.SkillMention(id,
                    skill.map(Referential.Skill::name).orElseGet(name::strip), name.strip(), -1, -1, false)));
        }
        return new ArrayList<>(result.values());
    }

    private void enqueue(UUID documentId) {
        jobs.enqueue(PARSE_JOB, Map.of("documentId", documentId.toString()));
    }

    /** Fichier à analyser, ou rien si l'analyse n'attend plus (tâche rejouée, document supprimé). */
    Optional<Source> pending(UUID documentId) {
        return analyses.findByDocumentId(documentId)
                .filter(CvAnalysis::isPending)
                .map(a -> candidates.document(documentId))
                .map(content -> new Source(typeOf(content), content.content()));
    }

    record Source(DocumentType type, byte[] content) {
    }

    private static DocumentType typeOf(DocumentContent content) {
        return DocumentType.detect(content.content())
                .orElseThrow(() -> new IllegalStateException("Type de fichier non reconnu : " + content.filename()));
    }

    /** Enregistre ce qui a été lu. Un texte vide ou presque est un échec à traiter à la main. */
    void complete(UUID documentId, TextExtractor.Extracted extracted, CvParser parser) {
        CvAnalysis analysis = analyses.findByDocumentId(documentId).filter(CvAnalysis::isPending).orElse(null);
        if (analysis == null) {
            return;
        }
        String text = extracted.text();
        if (text.codePoints().filter(Character::isLetter).count() < MIN_LETTERS) {
            analysis.fail("Aucun texte lisible dans ce fichier : saisissez les informations à la main", text,
                    extracted.method(), clock.instant());
            return;
        }
        CvProfile profile = parser.parse(text, YearMonth.now(clock));
        analysis.complete(text, extracted.method(), language(text), profile, CvParser.VERSION, clock.instant());
        candidates.completeFromCv(documentId, profile.phone(), profile.city());
        analyses.flush();
        events.publishEvent(new CvAnalyzed(documentId, false));
    }

    void abandon(UUID documentId, String error) {
        analyses.findByDocumentId(documentId)
                .filter(CvAnalysis::isPending)
                .ifPresent(a -> a.fail(error, null, null, clock.instant()));
    }

    /** Langue dominante, repérée aux mots outils : {@code ar}, {@code fr} ou {@code en}. */
    static String language(String text) {
        long arabic = text.codePoints().filter(c -> c >= 0x0600 && c <= 0x06FF).count();
        long letters = text.codePoints().filter(Character::isLetter).count();
        if (arabic * 3 > letters) {
            return "ar";
        }
        String folded = " " + TextFolding.fold(text).replaceAll("[^\\p{L}]+", " ") + " ";
        int french = count(folded, "de", "des", "et", "le", "la", "les", "en", "pour", "une", "du", "avec");
        int english = count(folded, "the", "and", "of", "with", "for", "in", "at", "to", "a", "an", "on");
        return english > french ? "en" : "fr";
    }

    private static int count(String folded, String... words) {
        int total = 0;
        for (String word : words) {
            String needle = " " + word + " ";
            for (int i = folded.indexOf(needle); i >= 0; i = folded.indexOf(needle, i + needle.length() - 1)) {
                total++;
            }
        }
        return total;
    }
}
