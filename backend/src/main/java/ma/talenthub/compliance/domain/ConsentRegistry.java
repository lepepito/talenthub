package ma.talenthub.compliance.domain;

import java.time.Clock;
import java.util.List;
import java.util.UUID;
import ma.talenthub.compliance.ConsentPurpose;
import ma.talenthub.compliance.ConsentView;
import ma.talenthub.compliance.Consents;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

@Service
@Transactional
class ConsentRegistry implements Consents {

    private final ConsentRepository consents;
    private final Clock clock;

    ConsentRegistry(ConsentRepository consents, Clock clock) {
        this.consents = consents;
        this.clock = clock;
    }

    @Override
    public void grant(UUID candidateId, UUID applicationId, ConsentPurpose purpose, String locale) {
        // La preuve du consentement garde l'adresse d'où il a été donné.
        String ip = RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes
                ? attributes.getRequest().getRemoteAddr()
                : null;
        consents.save(new Consent(candidateId, applicationId, purpose, TEXT_VERSION, locale, ip, clock.instant()));
    }

    @Override
    @Transactional(readOnly = true)
    public List<ConsentView> of(UUID candidateId) {
        return consents.findByCandidateIdOrderByGrantedAtDesc(candidateId).stream().map(Consent::toView).toList();
    }

    @Override
    public void reassign(UUID fromCandidateId, UUID toCandidateId) {
        consents.findByCandidateIdOrderByGrantedAtDesc(fromCandidateId).forEach(c -> c.moveTo(toCandidateId));
    }
}
