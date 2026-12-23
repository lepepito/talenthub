package ma.talenthub.hiring.domain;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import ma.talenthub.hiring.DecisionOutcome;
import ma.talenthub.hiring.LetterStatus;
import ma.talenthub.hiring.VoteChoice;
import ma.talenthub.shared.jobs.JobQueue;
import ma.talenthub.shared.privacy.DataFile;
import ma.talenthub.shared.privacy.DataSubject;
import ma.talenthub.shared.privacy.Erasure;
import ma.talenthub.shared.privacy.PersonalData;
import ma.talenthub.shared.storage.FileStorage;
import ma.talenthub.shared.storage.StorageDeletionJob;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * Les décisions et les lettres d'offre concernent le candidat : elles sont dans son export, sans le
 * nom des personnes qui ont donné leur avis. À l'effacement, les textes et les fichiers disparaissent ;
 * les dates et les issues restent pour les statistiques.
 */
@Component
@Order(68)
class HiringData implements PersonalData {

    record Avis(VoteChoice avis, String commentaire) {
    }

    record Decision(Instant ouverteLe, String question, DecisionOutcome issue, String conclusion, Instant concluLe,
            List<Avis> avis) {
    }

    record Lettre(LetterStatus etat, LocalDate reponseAttendueLe, String texte, Instant envoyeeLe, Instant signeeLe,
            String signataire, Instant refuseeLe, String motifDuRefus) {
    }

    record Embauche(List<Decision> decisions, List<Lettre> lettres) {
    }

    private final HiringDecisionRepository decisions;
    private final DecisionVoteRepository votes;
    private final OfferLetterRepository letters;
    private final FileStorage storage;
    private final JobQueue jobs;

    HiringData(HiringDecisionRepository decisions, DecisionVoteRepository votes, OfferLetterRepository letters,
            FileStorage storage, JobQueue jobs) {
        this.decisions = decisions;
        this.votes = votes;
        this.letters = letters;
        this.storage = storage;
        this.jobs = jobs;
    }

    @Override
    public String section() {
        return "embauche";
    }

    @Override
    public Object export(DataSubject subject) {
        List<HiringDecision> list = decisions.findByApplicationIdInOrderByCreatedAt(subject.applicationIds());
        Map<java.util.UUID, List<DecisionVote>> opinions = votes
                .findByDecisionIdIn(list.stream().map(HiringDecision::getId).toList()).stream()
                .filter(v -> v.getChoice() != null)
                .collect(Collectors.groupingBy(DecisionVote::getDecisionId));
        return new Embauche(
                list.stream()
                        .map(d -> new Decision(d.getCreatedAt(), d.getQuestion(), d.getOutcome(), d.getConclusion(),
                                d.getDecidedAt(), opinions.getOrDefault(d.getId(), List.of()).stream()
                                        .map(v -> new Avis(v.getChoice(), v.getComment()))
                                        .toList()))
                        .toList(),
                // Un brouillon jamais envoyé reste un document de travail de l'équipe.
                sent(subject).stream()
                        .map(l -> new Lettre(l.getStatus(), l.getRespondBy(), l.getContent(), l.getSentAt(),
                                l.getSignedAt(), l.getSignerName(), l.getDeclinedAt(), l.getDeclineReason()))
                        .toList());
    }

    /** Le document envoyé et, s'il y en a une, la copie signée. */
    @Override
    public List<DataFile> files(DataSubject subject) {
        List<DataFile> files = new ArrayList<>();
        for (OfferLetter letter : sent(subject)) {
            String key = letter.getSignedKey() != null ? letter.getSignedKey() : letter.getDocumentKey();
            if (key != null) {
                String name = letter.getSignedKey() != null ? "lettre-signee" : "lettre";
                files.add(new DataFile("embauche/" + name + "-" + (files.size() + 1) + ".pdf", storage.get(key)));
            }
        }
        return files;
    }

    @Override
    public Optional<Instant> lastActivity(DataSubject subject) {
        return Stream.concat(
                decisions.findByApplicationIdInOrderByCreatedAt(subject.applicationIds()).stream()
                        .map(d -> d.getDecidedAt() != null ? d.getDecidedAt() : d.getCreatedAt()),
                sent(subject).stream()
                        .flatMap(l -> Stream.of(l.getSentAt(), l.getSignedAt(), l.getDeclinedAt())))
                .filter(Objects::nonNull)
                .max(Instant::compareTo);
    }

    @Override
    public void erase(DataSubject subject, Erasure reason) {
        List<HiringDecision> list = decisions.findByApplicationIdInOrderByCreatedAt(subject.applicationIds());
        list.forEach(HiringDecision::forget);
        votes.findByDecisionIdIn(list.stream().map(HiringDecision::getId).toList())
                .forEach(DecisionVote::forgetComment);
        List<OfferLetter> all = letters.findByApplicationIdInOrderByCreatedAt(subject.applicationIds());
        List<String> keys = all.stream()
                .flatMap(l -> Stream.of(l.getDocumentKey(), l.getSignedKey()))
                .filter(Objects::nonNull)
                .toList();
        if (!keys.isEmpty()) {
            jobs.enqueue(StorageDeletionJob.TYPE, Map.of("keys", keys));
        }
        all.forEach(OfferLetter::forget);
    }

    private List<OfferLetter> sent(DataSubject subject) {
        return letters.findByApplicationIdInOrderByCreatedAt(subject.applicationIds()).stream()
                .filter(l -> l.getSentAt() != null)
                .toList();
    }
}
