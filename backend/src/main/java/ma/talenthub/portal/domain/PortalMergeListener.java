package ma.talenthub.portal.domain;

import java.util.List;
import ma.talenthub.candidates.CandidatesMerged;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/** Un profil réuni à un autre perd ses sessions : la personne se reconnecte avec son adresse. */
@Component
class PortalMergeListener {

    private final CandidateAccessRepository accesses;

    PortalMergeListener(CandidateAccessRepository accesses) {
        this.accesses = accesses;
    }

    @EventListener
    void on(CandidatesMerged event) {
        accesses.deleteAll(accesses.findByCandidateIdIn(List.of(event.absorbedId())));
    }
}
