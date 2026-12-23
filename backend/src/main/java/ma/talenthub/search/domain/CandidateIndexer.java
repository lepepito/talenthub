package ma.talenthub.search.domain;

import java.time.Clock;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import ma.talenthub.applications.Applications;
import ma.talenthub.applications.Availability;
import ma.talenthub.applications.Candidacy;
import ma.talenthub.candidates.CandidateView;
import ma.talenthub.candidates.Candidates;
import ma.talenthub.candidates.DocumentView;
import ma.talenthub.parsing.Cities;
import ma.talenthub.parsing.CvAnalyses;
import ma.talenthub.parsing.CvAnalysisView;
import ma.talenthub.parsing.CvProfile;
import ma.talenthub.talent.TalentDirectory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Rassemble ce que les modules savent d'un candidat et le porte à l'index. */
@Service
public class CandidateIndexer {

    private final Candidates candidates;
    private final Applications applications;
    private final CvAnalyses analyses;
    private final TalentDirectory talent;
    private final CandidateIndex index;
    private final Clock clock;

    CandidateIndexer(Candidates candidates, Applications applications, CvAnalyses analyses, TalentDirectory talent,
            CandidateIndex index, Clock clock) {
        this.candidates = candidates;
        this.applications = applications;
        this.analyses = analyses;
        this.talent = talent;
        this.index = index;
        this.clock = clock;
    }

    /** Met à jour la fiche indexée, ou la retire si ce profil ne désigne plus personne. */
    @Transactional(readOnly = true)
    public void refresh(UUID candidateId) {
        long version = clock.millis();
        if (candidates.isSearchable(candidateId)) {
            index.put(build(candidates.get(candidateId)), version);
        } else {
            index.delete(candidateId, version);
        }
    }

    /**
     * Indexe un lot de candidats.
     *
     * @return le dernier identifiant traité, ou {@code null} quand il n'en reste plus
     */
    @Transactional(readOnly = true)
    public UUID refreshBatch(UUID after, int size) {
        long version = clock.millis();
        List<UUID> ids = candidates.searchableAfter(after, size);
        Map<UUID, CandidateView> views = candidates.byIds(ids);
        index.putAll(ids.stream().map(views::get).filter(Objects::nonNull).map(this::build).toList(), version);
        return ids.size() < size ? null : ids.getLast();
    }

    private IndexedCandidate build(CandidateView candidate) {
        List<Candidacy> history = applications.history(candidate.id());
        List<UUID> documentIds = candidates.documents(candidate.id()).stream().map(DocumentView::id).toList();
        Map<UUID, CvAnalysisView> read = analyses.byDocuments(documentIds);
        List<CvAnalysisView> done = read.values().stream()
                .filter(a -> a.status() == CvAnalysisView.Status.DONE && a.profile() != null)
                .toList();
        CvProfile profile = current(history, read, done);
        Candidacy latest = history.isEmpty() ? null : history.getFirst();
        String city = candidate.city() != null ? candidate.city() : profile.city();
        TalentDirectory.Labels labels = talent.labels(List.of(candidate.id()))
                .getOrDefault(candidate.id(), TalentDirectory.Labels.NONE);
        return new IndexedCandidate(
                candidate.id(),
                (candidate.firstName() + " " + candidate.lastName()).strip(),
                candidate.email(),
                profile.headline(),
                city == null ? null : Cities.canonical(city),
                profile.skills().stream().map(CvProfile.SkillMention::name).distinct().toList(),
                profile.languages().stream().map(CvProfile.LanguageSkill::code).distinct().toList(),
                profile.educationLevel() == null ? null : profile.educationLevel().name(),
                profile.experienceMonths(),
                history.stream().map(Candidacy::availability).filter(Objects::nonNull).findFirst()
                        .map(Availability::name).orElse(null),
                latest == null ? null : latest.id(),
                latest == null ? null : latest.offerId(),
                history.size(),
                latest == null ? candidate.createdAt() : latest.appliedAt(),
                join(done.stream().map(CvAnalysisView::text)),
                join(history.stream().flatMap(c -> Stream.concat(Stream.ofNullable(c.coverLetter()),
                        c.answers().stream()))),
                labels.tags(),
                labels.pools().stream().map(UUID::toString).toList());
    }

    /** Le profil du CV de la dernière candidature, sinon de la dernière analyse réussie. */
    private static CvProfile current(List<Candidacy> history, Map<UUID, CvAnalysisView> read,
            Collection<CvAnalysisView> done) {
        for (Candidacy candidacy : history) {
            CvAnalysisView analysis = candidacy.documentId() == null ? null : read.get(candidacy.documentId());
            if (analysis != null && done.contains(analysis)) {
                return analysis.profile();
            }
        }
        return done.stream()
                .max(Comparator.comparing(CvAnalysisView::analyzedAt))
                .map(CvAnalysisView::profile)
                .orElse(CvProfile.empty());
    }

    private static String join(Stream<String> parts) {
        String joined = parts.filter(p -> p != null && !p.isBlank()).collect(Collectors.joining("\n\n"));
        return joined.isEmpty() ? null : joined;
    }

    /** Identifiants des candidats dont ces candidatures changent la fiche. */
    List<UUID> candidatesOf(Collection<UUID> applicationIds) {
        List<UUID> found = new ArrayList<>();
        applicationIds.forEach(id -> applications.find(id).ifPresent(a -> found.add(a.candidateId())));
        return found;
    }
}
