package ma.talenthub.matching.domain;

import java.time.Instant;
import java.util.List;
import ma.talenthub.shared.privacy.DataSubject;
import ma.talenthub.shared.privacy.Erasure;
import ma.talenthub.shared.privacy.PersonalData;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/** Détail des scores : il cite des passages du CV. Le score seul reste sur la candidature. */
@Component
@Order(40)
class MatchData implements PersonalData {

    record Evaluation(Instant calculeeLe, Integer score, List<Criterion> criteres, List<Correction> corrections) {
    }

    record Correction(String critere, double taux, String note, Instant le) {
    }

    private final MatchScoreRepository scores;

    MatchData(MatchScoreRepository scores) {
        this.scores = scores;
    }

    @Override
    public String section() {
        return "evaluations_automatiques";
    }

    @Override
    public Object export(DataSubject subject) {
        return scores.findByApplicationIdIn(subject.applicationIds()).stream()
                .map(s -> new Evaluation(s.getComputedAt(), s.getScore(), s.getCriteria(), s.getCorrections().entrySet().stream()
                        .map(e -> new Correction(e.getKey(), e.getValue().ratio(), e.getValue().note(),
                                e.getValue().at()))
                        .toList()))
                .toList();
    }

    @Override
    public void erase(DataSubject subject, Erasure reason) {
        scores.deleteAll(scores.findByApplicationIdIn(subject.applicationIds()));
    }
}
