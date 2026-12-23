package ma.talenthub.evaluations.domain;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import ma.talenthub.evaluations.Recommendation;
import ma.talenthub.shared.privacy.DataSubject;
import ma.talenthub.shared.privacy.Erasure;
import ma.talenthub.shared.privacy.PersonalData;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * Les évaluations envoyées concernent le candidat : elles sont dans son export, sans l'identité de
 * l'évaluateur. À l'effacement, les brouillons disparaissent et les textes libres sont supprimés ; les
 * notes restent, anonymes, pour les statistiques.
 */
@Component
@Order(65)
class EvaluationData implements PersonalData {

    record Critere(String libelle, int poids, Integer note, String commentaire) {
    }

    record Avis(String etape, Recommendation avis, List<Critere> criteres, String commentaire, Instant envoyeLe) {
    }

    private final EvaluationRepository evaluations;

    EvaluationData(EvaluationRepository evaluations) {
        this.evaluations = evaluations;
    }

    @Override
    public String section() {
        return "evaluations";
    }

    @Override
    public Object export(DataSubject subject) {
        return submitted(subject).stream()
                .map(e -> new Avis(e.stageName(), e.recommendation(),
                        e.ratings().stream()
                                .map(r -> new Critere(r.label(), r.weight(), r.score(), r.note()))
                                .toList(),
                        e.comment(), e.submittedAt()))
                .toList();
    }

    @Override
    public Optional<Instant> lastActivity(DataSubject subject) {
        return submitted(subject).stream().map(Evaluation::submittedAt).max(Instant::compareTo);
    }

    @Override
    public void erase(DataSubject subject, Erasure reason) {
        for (Evaluation evaluation : evaluations.findByApplicationIdIn(subject.applicationIds())) {
            if (evaluation.submitted()) {
                evaluation.eraseText();
            } else {
                evaluations.delete(evaluation);
            }
        }
    }

    private List<Evaluation> submitted(DataSubject subject) {
        return evaluations.findByApplicationIdIn(subject.applicationIds()).stream()
                .filter(Evaluation::submitted)
                .toList();
    }
}
