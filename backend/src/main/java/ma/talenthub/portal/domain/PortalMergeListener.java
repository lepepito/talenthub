package ma.talenthub.portal.domain;

import java.util.List;
import ma.talenthub.candidates.CandidatesMerged;
import ma.talenthub.candidates.CandidatesSplit;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/** Un profil réuni à un autre, ou séparé de lui, perd ses sessions : la personne se reconnecte. */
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

    /** Une session ouverte avec l'adresse de l'un ne doit pas rester ouverte sur la fiche de l'autre. */
    @EventListener
    void on(CandidatesSplit event) {
        accesses.deleteAll(accesses.findByCandidateIdIn(List.of(event.keptId(), event.restoredId())));
    }
}
