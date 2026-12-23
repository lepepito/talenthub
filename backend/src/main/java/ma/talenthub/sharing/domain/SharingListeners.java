package ma.talenthub.sharing.domain;

import java.time.Clock;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import ma.talenthub.candidates.CandidatesMerged;
import ma.talenthub.compliance.ConsentPurpose;
import ma.talenthub.compliance.ConsentWithdrawn;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

@Component
class SharingListeners {

    private final ProfileShareRepository shares;
    private final ReceivedProfileRepository profiles;
    private final ShareService service;
    private final Clock clock;

    SharingListeners(ProfileShareRepository shares, ReceivedProfileRepository profiles, ShareService service,
            Clock clock) {
        this.shares = shares;
        this.profiles = profiles;
        this.service = service;
        this.clock = clock;
    }

    /** Un accord repris ailleurs (registre des consentements) reprend aussi les transmissions. */
    @EventListener
    void on(ConsentWithdrawn event) {
        if (event.purpose() == ConsentPurpose.AGENCY_SHARING) {
            shares.findByCandidateIdOrderByCreatedAtDesc(event.candidateId()).stream()
                    .filter(share -> share.getStatus() == ProfileShare.Status.ACCEPTED)
                    .forEach(share -> service.revoke(share, false));
        }
    }

    /** Fusion de profils : les demandes et les profils reçus rejoignent la fiche gardée. */
    @EventListener
    void on(CandidatesMerged event) {
        Set<UUID> asked = shares.findByCandidateIdOrderByCreatedAtDesc(event.keptId()).stream()
                .filter(share -> share.getStatus() == ProfileShare.Status.REQUESTED)
                .map(ProfileShare::getClientId)
                .collect(Collectors.toSet());
        List<ProfileShare> absorbed = shares.findByCandidateIdOrderByCreatedAtDesc(event.absorbedId());
        absorbed.stream()
                .filter(share -> share.getStatus() == ProfileShare.Status.REQUESTED
                        && asked.contains(share.getClientId()))
                .forEach(share -> share.cancel(clock.instant()));
        shares.flush();
        absorbed.forEach(share -> share.moveTo(event.keptId()));
        profiles.findByCandidateId(event.absorbedId()).forEach(profile -> profile.moveTo(event.keptId()));
    }
}
