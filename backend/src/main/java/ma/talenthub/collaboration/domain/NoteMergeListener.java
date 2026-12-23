package ma.talenthub.collaboration.domain;

import ma.talenthub.applications.ApplicationsMerged;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/** Les notes d'une candidature fermée par la fusion rejoignent la candidature gardée. */
@Component
class NoteMergeListener {

    private final NoteRepository notes;

    NoteMergeListener(NoteRepository notes) {
        this.notes = notes;
    }

    @EventListener
    void on(ApplicationsMerged event) {
        notes.findByApplicationIdOrderByCreatedAtDesc(event.mergedApplicationId())
                .forEach(n -> n.moveTo(event.keptApplicationId()));
    }
}
