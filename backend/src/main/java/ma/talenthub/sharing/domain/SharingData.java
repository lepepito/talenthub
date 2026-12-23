package ma.talenthub.sharing.domain;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import ma.talenthub.candidates.CandidateView;
import ma.talenthub.candidates.Candidates;
import ma.talenthub.identity.CompanyDirectory;
import ma.talenthub.shared.privacy.DataSubject;
import ma.talenthub.shared.privacy.Erasure;
import ma.talenthub.shared.privacy.PersonalData;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * Transmissions entre cabinet et client. Effacé avant l'identité (ordre élevé), dont les adresses
 * servent à retrouver les profils reçus pas encore ajoutés.
 */
@Component
@Order(90)
class SharingData implements PersonalData {

    record Transmission(String client, String etat, Instant demandeeLe, Instant reponseLe, Instant retireeLe,
            String presentation) {
    }

    record Reception(String cabinet, String etat, Instant recuLe, String presentation) {
    }

    private static final UUID NOBODY = new UUID(0, 0);

    private final ProfileShareRepository shares;
    private final ReceivedProfileRepository profiles;
    private final ShareService service;
    private final ReceivedProfileService received;
    private final Candidates candidates;
    private final CompanyDirectory companies;
    private final Clock clock;

    SharingData(ProfileShareRepository shares, ReceivedProfileRepository profiles, ShareService service,
            ReceivedProfileService received, Candidates candidates, CompanyDirectory companies, Clock clock) {
        this.shares = shares;
        this.profiles = profiles;
        this.service = service;
        this.received = received;
        this.candidates = candidates;
        this.companies = companies;
        this.clock = clock;
    }

    @Override
    public String section() {
        return "transmissions";
    }

    @Override
    public Object export(DataSubject subject) {
        List<Transmission> sent = shares.findByCandidateIdInOrderByCreatedAtDesc(subject.profileIds()).stream()
                .map(s -> new Transmission(companies.get(s.getClientId()).name(), s.getStatus().name(),
                        s.getCreatedAt(), s.getAnsweredAt(), s.getWithdrawnAt(), s.getPresentation()))
                .toList();
        List<Reception> from = about(subject).stream()
                .map(p -> new Reception(p.getAgencyName(), p.getStatus().name(), p.getCreatedAt(),
                        p.getPresentation()))
                .toList();
        return Map.of("vers_des_clients", sent, "recues_de_cabinets", from);
    }

    /**
     * Sur demande de la personne, les clients qui ont reçu son profil sont prévenus et effacent leur
     * copie. À l'échéance de la conservation du cabinet, chacun applique sa propre durée.
     */
    @Override
    public void erase(DataSubject subject, Erasure reason) {
        for (ProfileShare share : shares.findByCandidateIdInOrderByCreatedAtDesc(subject.profileIds())) {
            if (share.getStatus() == ProfileShare.Status.ACCEPTED && reason != Erasure.RETENTION) {
                service.revoke(share, false);
            } else if (share.getStatus() == ProfileShare.Status.REQUESTED) {
                share.cancel(clock.instant());
            }
            share.forget();
        }
        about(subject).stream()
                .filter(p -> p.getStatus() != ReceivedProfile.Status.WITHDRAWN)
                .forEach(received::erase);
    }

    private List<ReceivedProfile> about(DataSubject subject) {
        Set<String> emails = candidates.byIds(subject.profileIds()).values().stream()
                .map(CandidateView::email)
                .filter(Objects::nonNull)
                .map(email -> email.toLowerCase(Locale.ROOT))
                .collect(Collectors.toSet());
        return profiles.about(subject.profileIds(),
                subject.applicationIds().isEmpty() ? Set.of(NOBODY) : subject.applicationIds(),
                emails.isEmpty() ? Set.of("") : emails);
    }
}
