package ma.talenthub.compliance.domain;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import ma.talenthub.candidates.CandidateView;
import ma.talenthub.candidates.Candidates;
import ma.talenthub.compliance.DataRights;
import ma.talenthub.identity.CompanyDirectory;
import ma.talenthub.identity.CompanyView;
import ma.talenthub.messaging.Messaging;
import ma.talenthub.shared.UrlProperties;
import ma.talenthub.shared.audit.AuditTrail;
import ma.talenthub.shared.privacy.DataFile;
import ma.talenthub.shared.privacy.DataSubject;
import ma.talenthub.shared.privacy.Erasure;
import ma.talenthub.shared.privacy.PersonalData;
import ma.talenthub.shared.tenant.TenantContext;
import ma.talenthub.shared.tenant.TenantScope;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

/**
 * Droits des candidats et durée de conservation (E2). Les données sont détenues par les modules, qui
 * les exportent et les effacent eux-mêmes ({@link PersonalData}).
 */
@Service
public class PrivacyService implements DataRights {

    private static final Logger log = LoggerFactory.getLogger(PrivacyService.class);
    private static final int ERASE_ATTEMPTS = 3;

    public record Export(String fileName, byte[] content) {
    }

    /** Personne dont la conservation arrive à son terme le {@code expiresOn}. */
    public record Expiring(UUID candidateId, String firstName, String lastName, LocalDate lastActivity,
            LocalDate expiresOn) {
    }

    private final List<PersonalData> holders;
    private final Candidates candidates;
    private final CompanyDirectory companies;
    private final Messaging messaging;
    private final DataLinks links;
    private final AuditTrail audit;
    private final TenantScope tenantScope;
    private final UrlProperties urls;
    private final JsonMapper json;
    private final Clock clock;

    /** La liste des détenteurs arrive triée par {@code @Order} : voir {@link PersonalData}. */
    PrivacyService(List<PersonalData> holders, Candidates candidates, CompanyDirectory companies, Messaging messaging,
            DataLinks links, AuditTrail audit, TenantScope tenantScope, UrlProperties urls, JsonMapper json,
            Clock clock) {
        this.holders = holders;
        this.candidates = candidates;
        this.companies = companies;
        this.messaging = messaging;
        this.links = links;
        this.audit = audit;
        this.tenantScope = tenantScope;
        this.urls = urls;
        this.json = json;
        this.clock = clock;
    }

    /** Archive ZIP : « donnees.json » et les documents déposés. */
    @Transactional(readOnly = true)
    public Export export(UUID candidateId) {
        DataSubject subject = subject(candidateId);
        CompanyView company = companies.get(TenantContext.require());
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("entreprise", company.name());
        data.put("exporte_le", clock.instant());
        List<DataFile> files = new ArrayList<>();
        for (PersonalData holder : holders) {
            data.put(holder.section(), holder.export(subject));
            files.addAll(holder.files(subject));
        }
        var bytes = new ByteArrayOutputStream();
        try (var zip = new ZipOutputStream(bytes, StandardCharsets.UTF_8)) {
            add(zip, "donnees.json", json.writerWithDefaultPrettyPrinter().writeValueAsBytes(data));
            for (DataFile file : files) {
                add(zip, file.name(), file.content());
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        LocalDate today = LocalDate.ofInstant(clock.instant(), ZoneId.of(company.timezone()));
        return new Export("donnees-" + company.slug() + "-" + today + ".zip", bytes.toByteArray());
    }

    /**
     * Efface la personne partout, dans sa propre transaction. Sans effet si c'est déjà fait. Une tâche de
     * fond peut écrire sur une des lignes au même moment : l'effacement recommence alors à jour.
     */
    @Override
    public void erase(UUID candidateId, Erasure reason) {
        UUID tenant = TenantContext.require();
        for (int attempt = 1;; attempt++) {
            try {
                tenantScope.run(tenant, () -> eraseNow(candidateId, reason));
                return;
            } catch (ConcurrencyFailureException e) {
                if (attempt == ERASE_ATTEMPTS) {
                    throw e;
                }
                log.info("Effacement du candidat {} repris après une écriture concurrente", candidateId);
            }
        }
    }

    private void eraseNow(UUID candidateId, Erasure reason) {
        if (candidates.get(candidateId).anonymized()) {
            return;
        }
        DataSubject subject = subject(candidateId);
        for (PersonalData holder : holders.reversed()) {
            holder.erase(subject, reason);
        }
        audit.record("candidate.anonymized", "candidate", subject.candidateId(), Map.of("reason", reason.name()));
    }

    @Override
    @Transactional
    public void sendLink(UUID candidateId, Request request, String locale) {
        CandidateView candidate = candidates.get(candidateId);
        if (candidate.email() == null || candidate.anonymized()) {
            return;
        }
        CompanyView company = companies.get(TenantContext.require());
        String base = company.careerDomain() != null ? "https://" + company.careerDomain() : urls.careers();
        String url = base + "/mes-donnees/" + links.create(company.id(), candidate.id(), request);
        String name = (candidate.firstName() + " " + candidate.lastName()).strip();
        messaging.sendConfidential(request == Request.EXPORT ? Messaging.DATA_EXPORT : Messaging.DATA_ERASURE,
                new Messaging.Envelope(candidate.email(), name, locale, null, candidate.id(),
                        Map.of("candidate.firstName", candidate.firstName(), "dataUrl", url), null),
                Set.of("dataUrl"));
        audit.record("candidate.data_requested", "candidate", candidate.id(), Map.of("request", request.name()));
    }

    /**
     * Personnes dont la conservation se termine avant {@code until}. La durée de l'entreprise court à
     * partir de la dernière activité, tous modules confondus.
     */
    @Transactional(readOnly = true)
    public List<Expiring> expiring(Instant until) {
        CompanyView company = companies.get(TenantContext.require());
        ZoneId zone = ZoneId.of(company.timezone());
        int months = company.retentionMonths();
        // Premier tri sur la fiche seule, puis on vérifie l'activité connue des autres modules.
        Instant cutoff = until.atZone(zone).minusMonths(months).toInstant();
        List<Expiring> result = new ArrayList<>();
        for (UUID id : candidates.inactiveSince(cutoff)) {
            DataSubject subject = subject(id);
            Instant last = holders.stream()
                    .map(h -> h.lastActivity(subject))
                    .flatMap(Optional::stream)
                    .filter(Objects::nonNull)
                    .max(Comparator.naturalOrder())
                    .orElse(Instant.EPOCH);
            Instant expires = last.atZone(zone).plusMonths(months).toInstant();
            if (expires.isBefore(until)) {
                CandidateView candidate = candidates.get(id);
                result.add(new Expiring(id, candidate.firstName(), candidate.lastName(),
                        LocalDate.ofInstant(last, zone), LocalDate.ofInstant(expires, zone)));
            }
        }
        result.sort(Comparator.comparing(Expiring::expiresOn));
        return result;
    }

    /**
     * Efface les personnes dont la durée de conservation est écoulée à {@code now}, chacune dans sa
     * transaction : un échec n'arrête pas les autres, et la purge suivante reprend.
     *
     * @return le nombre de personnes effacées
     */
    public int purge(Instant now) {
        UUID tenant = TenantContext.require();
        List<UUID> due = tenantScope.execute(tenant, () -> expiring(now).stream().map(Expiring::candidateId).toList());
        int erased = 0;
        for (UUID id : due) {
            try {
                erase(id, Erasure.RETENTION);
                erased++;
            } catch (RuntimeException e) {
                log.error("Effacement à échéance impossible pour le candidat {}", id, e);
            }
        }
        return erased;
    }

    private DataSubject subject(UUID candidateId) {
        DataSubject subject = DataSubject.of(candidateId);
        for (PersonalData holder : holders) {
            subject = holder.complete(subject);
        }
        return subject;
    }

    private static void add(ZipOutputStream zip, String name, byte[] content) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(content);
        zip.closeEntry();
    }
}
