package ma.talenthub.compliance.domain;

import java.time.Clock;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import ma.talenthub.compliance.ConsentPurpose;
import ma.talenthub.compliance.ConsentView;
import ma.talenthub.shared.privacy.DataSubject;
import ma.talenthub.shared.privacy.Erasure;
import ma.talenthub.shared.privacy.PersonalData;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/** Consentements donnés par une personne : la preuve du traitement. */
@Component
@Order(70)
class ConsentData implements PersonalData {

    record Consentement(String finalite, String versionDuTexte, String langue, Instant donneLe, Instant retireLe,
            String adresseReseau) {
    }

    private final ConsentRepository consents;
    private final Clock clock;

    ConsentData(ConsentRepository consents, Clock clock) {
        this.consents = consents;
        this.clock = clock;
    }

    @Override
    public String section() {
        return "consentements";
    }

    @Override
    public Object export(DataSubject subject) {
        return of(subject).stream()
                .map(c -> {
                    var view = c.toView();
                    return new Consentement(view.purpose().name(), view.textVersion(), view.locale(),
                            view.grantedAt(), view.withdrawnAt(), c.ip());
                })
                .toList();
    }

    /**
     * Un accord pour le vivier fait repartir la durée de conservation : c'est pour garder le profil plus
     * longtemps qu'on le demande. Un accord retiré ne compte plus.
     */
    @Override
    public Optional<Instant> lastActivity(DataSubject subject) {
        return of(subject).stream()
                .map(Consent::toView)
                .filter(c -> c.purpose() == ConsentPurpose.TALENT_POOL && c.withdrawnAt() == null)
                .map(ConsentView::grantedAt)
                .max(Comparator.naturalOrder());
    }

    @Override
    public void erase(DataSubject subject, Erasure reason) {
        of(subject).forEach(c -> c.eraseProof(clock.instant()));
    }

    private List<Consent> of(DataSubject subject) {
        return subject.profileIds().stream()
                .flatMap(id -> consents.findByCandidateIdOrderByGrantedAtDesc(id).stream())
                .toList();
    }
}
