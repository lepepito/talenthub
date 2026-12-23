package ma.talenthub.compliance.domain;

import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import ma.talenthub.compliance.ConsentPurpose;
import ma.talenthub.compliance.ConsentView;
import ma.talenthub.compliance.Consents;
import ma.talenthub.shared.audit.AuditTrail;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

@Service
@Transactional
class ConsentRegistry implements Consents {

    private final ConsentRepository consents;
    private final AuditTrail audit;
    private final Clock clock;

    ConsentRegistry(ConsentRepository consents, AuditTrail audit, Clock clock) {
        this.consents = consents;
        this.audit = audit;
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
    public void withdraw(UUID candidateId, ConsentPurpose purpose) {
        List<Consent> active = consents.findByCandidateIdOrderByGrantedAtDesc(candidateId).stream()
                .filter(c -> c.purpose() == purpose && c.active())
                .toList();
        if (!active.isEmpty()) {
            active.forEach(c -> c.withdraw(clock.instant()));
            audit.record("consent.withdrawn", "candidate", candidateId, Map.of("purpose", purpose.name()));
        }
    }

    @Override
    public void reassign(UUID fromCandidateId, UUID toCandidateId) {
        consents.findByCandidateIdOrderByGrantedAtDesc(fromCandidateId).forEach(c -> c.moveTo(toCandidateId));
    }
}
