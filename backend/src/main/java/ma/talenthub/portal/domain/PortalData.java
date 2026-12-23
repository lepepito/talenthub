package ma.talenthub.portal.domain;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import ma.talenthub.shared.privacy.DataSubject;
import ma.talenthub.shared.privacy.Erasure;
import ma.talenthub.shared.privacy.PersonalData;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/** Connexions à l'espace candidat. */
@Component
@Order(40)
class PortalData implements PersonalData {

    record Access(Instant le, String type) {
    }

    private final CandidateAccessRepository accesses;

    PortalData(CandidateAccessRepository accesses) {
        this.accesses = accesses;
    }

    @Override
    public String section() {
        return "espace_candidat";
    }

    @Override
    public Object export(DataSubject subject) {
        return of(subject).stream()
                .map(a -> new Access(a.getCreatedAt(), a.kind() == CandidateAccess.Kind.LINK
                        ? "lien de connexion demandé" : "connexion"))
                .toList();
    }

    /** Se connecter est une activité du candidat : la conservation repart de là. */
    @Override
    public Optional<Instant> lastActivity(DataSubject subject) {
        return of(subject).stream()
                .filter(a -> a.kind() == CandidateAccess.Kind.SESSION)
                .map(CandidateAccess::getCreatedAt)
                .max(Comparator.naturalOrder());
    }

    @Override
    public void erase(DataSubject subject, Erasure reason) {
        accesses.deleteAll(of(subject));
    }

    private List<CandidateAccess> of(DataSubject subject) {
        return accesses.findByCandidateIdIn(subject.profileIds());
    }
}
