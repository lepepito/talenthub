package ma.talenthub.hiring.domain;

import java.util.List;
import ma.talenthub.applications.ApplicationClosed;
import ma.talenthub.applications.ApplicationsMerged;
import ma.talenthub.hiring.DecisionStatus;
import ma.talenthub.hiring.LetterStatus;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/** Une candidature refusée, retirée ou réunie à une autre : ce qui était en cours suit ou s'arrête. */
@Component
class HiringLifecycleListener {

    private static final List<LetterStatus> IN_PROGRESS = List.of(LetterStatus.DRAFT, LetterStatus.SENT);

    private final HiringDecisionRepository decisions;
    private final OfferLetterRepository letters;

    HiringLifecycleListener(HiringDecisionRepository decisions, OfferLetterRepository letters) {
        this.decisions = decisions;
        this.letters = letters;
    }

    /** La proposition est retirée : le lien du candidat ne permet plus de signer. */
    @EventListener
    void on(ApplicationClosed event) {
        decisions.findByApplicationIdInOrderByCreatedAt(List.of(event.applicationId())).stream()
                .filter(d -> d.getStatus() == DecisionStatus.OPEN)
                .forEach(HiringDecision::cancel);
        letters.findByApplicationIdOrderByCreatedAtDesc(event.applicationId()).stream()
                .filter(l -> IN_PROGRESS.contains(l.getStatus()))
                .forEach(OfferLetter::cancel);
    }

    @EventListener
    void on(ApplicationsMerged event) {
        // Une seule décision ouverte et une seule lettre en cours par candidature : celle gardée prime.
        boolean openDecision = decisions.existsByApplicationIdAndStatus(event.keptApplicationId(),
                DecisionStatus.OPEN);
        for (HiringDecision decision : decisions
                .findByApplicationIdInOrderByCreatedAt(List.of(event.mergedApplicationId()))) {
            if (openDecision && decision.getStatus() == DecisionStatus.OPEN) {
                decision.cancel();
            }
            decision.moveTo(event.keptApplicationId());
        }
        boolean letterInProgress = letters.existsByApplicationIdAndStatusIn(event.keptApplicationId(), IN_PROGRESS);
        for (OfferLetter letter : letters.findByApplicationIdOrderByCreatedAtDesc(event.mergedApplicationId())) {
            if (letterInProgress && IN_PROGRESS.contains(letter.getStatus())) {
                letter.cancel();
            }
            letter.moveTo(event.keptApplicationId());
        }
    }
}
