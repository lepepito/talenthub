package ma.talenthub.portal.domain;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.Optional;
import java.util.UUID;
import ma.talenthub.applications.Applications;
import ma.talenthub.applications.CandidateApplication;
import ma.talenthub.applications.CandidateSessions;
import ma.talenthub.candidates.CandidateContact;
import ma.talenthub.candidates.CandidateView;
import ma.talenthub.candidates.Candidates;
import ma.talenthub.candidates.DocumentContent;
import ma.talenthub.candidates.DocumentKind;
import ma.talenthub.candidates.DocumentView;
import ma.talenthub.compliance.ConsentPurpose;
import ma.talenthub.compliance.Consents;
import ma.talenthub.compliance.DataRights;
import ma.talenthub.identity.CompanyDirectory;
import ma.talenthub.identity.CompanyView;
import ma.talenthub.messaging.Messaging;
import ma.talenthub.shared.UrlProperties;
import ma.talenthub.shared.audit.AuditTrail;
import ma.talenthub.shared.tenant.TenantContext;
import ma.talenthub.shared.upload.Uploads;
import ma.talenthub.shared.web.ApiException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Connexion et profil du candidat. Toutes les méthodes s'exécutent dans l'entreprise du site
 * carrière : un jeton n'a de valeur que chez elle.
 */
@Service
@Transactional
public class PortalService implements CandidateSessions {

    /** Assez court pour qu'un e-mail retrouvé plus tard ne donne plus accès. */
    static final Duration LINK_VALIDITY = Duration.ofMinutes(30);
    static final Duration SESSION_VALIDITY = Duration.ofDays(7);

    public record Session(String token, Instant expiresAt) {
    }

    public record SavedCv(UUID id, String filename, long size, Instant uploadedAt) {
    }

    public record Profile(String firstName, String lastName, String email, String phone, String city, String locale,
            SavedCv cv, boolean talentPool, int retentionMonths) {
    }

    private static final SecureRandom RANDOM = new SecureRandom();

    private final CandidateAccessRepository accesses;
    private final Candidates candidates;
    private final Applications applications;
    private final CompanyDirectory companies;
    private final Consents consents;
    private final DataRights dataRights;
    private final Messaging messaging;
    private final AuditTrail audit;
    private final UrlProperties urls;
    private final Clock clock;

    PortalService(CandidateAccessRepository accesses, Candidates candidates, Applications applications,
            CompanyDirectory companies, Consents consents, DataRights dataRights, Messaging messaging,
            AuditTrail audit, UrlProperties urls, Clock clock) {
        this.accesses = accesses;
        this.candidates = candidates;
        this.applications = applications;
        this.companies = companies;
        this.consents = consents;
        this.dataRights = dataRights;
        this.messaging = messaging;
        this.audit = audit;
        this.urls = urls;
        this.clock = clock;
    }

    /**
     * Envoie un lien de connexion à la personne qui a déjà postulé avec cette adresse. Ne dit rien
     * sinon : la réponse est la même, pour ne pas révéler qui est candidat.
     */
    public void sendLink(String email, String locale) {
        CandidateView candidate = candidates.findByEmail(email)
                .filter(c -> !c.anonymized())
                .filter(c -> !applications.history(c.id()).isEmpty())
                .orElse(null);
        if (candidate == null) {
            return;
        }
        Instant now = clock.instant();
        accesses.deleteAll(accesses.findByCandidateIdAndExpiresAtBefore(candidate.id(), now));
        String token = newToken();
        accesses.save(new CandidateAccess(candidate.id(), CandidateAccess.Kind.LINK, hash(token),
                now.plus(LINK_VALIDITY)));
        CompanyView company = companies.get(TenantContext.require());
        String language = locale == null ? candidate.locale() : locale;
        String name = (candidate.firstName() + " " + candidate.lastName()).strip();
        // La page s'ouvre dans la langue de l'e-mail.
        String page = siteUrl(company) + "/espace/connexion/" + token
                + (language.equals(company.defaultLocale()) ? "" : "?lang=" + language);
        // Le lien ouvre l'espace du candidat : l'équipe ne doit pas pouvoir le relire.
        messaging.sendConfidential(Messaging.PORTAL_LOGIN, new Messaging.Envelope(candidate.email(), name, language,
                null, candidate.id(), Map.of("candidate.firstName", candidate.firstName(), "loginUrl", page), null),
                Set.of("loginUrl"));
    }

    /** Échange le lien reçu contre une session ; le lien ne resservira pas. */
    public Session open(String linkToken) {
        Instant now = clock.instant();
        CandidateAccess link = accesses.findByTokenHashAndKind(hash(linkToken), CandidateAccess.Kind.LINK)
                .filter(a -> a.isValid(now))
                .filter(a -> !candidates.get(a.candidateId()).anonymized())
                .orElseThrow(() -> ApiException.notFound("portal.link_expired", "Ce lien n'est plus valable"));
        link.use(now);
        String token = newToken();
        Instant expiresAt = now.plus(SESSION_VALIDITY);
        accesses.save(new CandidateAccess(link.candidateId(), CandidateAccess.Kind.SESSION, hash(token), expiresAt));
        audit.record("candidate.signed_in", "candidate", link.candidateId());
        return new Session(token, expiresAt);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<UUID> candidateOf(String sessionToken) {
        if (sessionToken == null || sessionToken.isBlank()) {
            return Optional.empty();
        }
        Instant now = clock.instant();
        return accesses.findByTokenHashAndKind(hash(sessionToken), CandidateAccess.Kind.SESSION)
                .filter(a -> a.isValid(now))
                .map(CandidateAccess::candidateId)
                .filter(id -> !candidates.get(id).anonymized());
    }

    /** Déconnexion : la session ne vaut plus rien, même copiée ailleurs. */
    public void close(String sessionToken) {
        accesses.findByTokenHashAndKind(hash(sessionToken), CandidateAccess.Kind.SESSION)
                .ifPresent(accesses::delete);
    }

    @Transactional(readOnly = true)
    public Profile profile(String sessionToken) {
        UUID id = require(sessionToken);
        CandidateView candidate = candidates.get(id);
        SavedCv cv = candidates.documents(id).stream()
                .filter(d -> d.kind() == DocumentKind.CV)
                .findFirst()
                .map(d -> new SavedCv(d.id(), d.filename(), d.size(), d.uploadedAt()))
                .orElse(null);
        boolean talentPool = consents.of(id).stream()
                .anyMatch(c -> c.purpose() == ConsentPurpose.TALENT_POOL && c.withdrawnAt() == null);
        return new Profile(candidate.firstName(), candidate.lastName(), candidate.email(), candidate.phone(),
                candidate.city(), candidate.locale(), cv, talentPool,
                companies.get(TenantContext.require()).retentionMonths());
    }

    public void update(String sessionToken, String firstName, String lastName, String phone, String city,
            String locale) {
        UUID id = require(sessionToken);
        candidates.updateOwnProfile(id, new CandidateContact(firstName, lastName, null, phone, city, locale));
        audit.record("candidate.profile_updated", "candidate", id);
    }

    /** Nouvelle version du CV, proposée pour les prochaines candidatures. */
    public void addCv(String sessionToken, Uploads.Upload cv) {
        UUID id = require(sessionToken);
        candidates.addDocument(id, DocumentKind.CV, cv);
        audit.record("candidate.cv_uploaded", "candidate", id);
    }

    @Transactional(readOnly = true)
    public DocumentContent cv(String sessionToken) {
        UUID id = require(sessionToken);
        DocumentView latest = candidates.documents(id).stream()
                .filter(d -> d.kind() == DocumentKind.CV)
                .findFirst()
                .orElseThrow(() -> ApiException.notFound("document.not_found", "Document introuvable"));
        return candidates.document(latest.id());
    }

    public List<CandidateApplication> applications(String sessionToken, String locale) {
        return applications.forCandidate(require(sessionToken), locale);
    }

    /** Comme depuis le lien de suivi, la copie et la suppression se confirment par e-mail. */
    public void requestData(String sessionToken, DataRights.Request request, String locale) {
        dataRights.sendLink(require(sessionToken), request, locale);
    }

    public void joinTalentPool(String sessionToken, String locale) {
        UUID id = require(sessionToken);
        boolean consented = consents.of(id).stream()
                .anyMatch(c -> c.purpose() == ConsentPurpose.TALENT_POOL && c.withdrawnAt() == null);
        if (!consented) {
            consents.grant(id, null, ConsentPurpose.TALENT_POOL, locale);
            audit.record("consent.granted", "candidate", id, Map.of("purpose", "TALENT_POOL"));
        }
    }

    public void leaveTalentPool(String sessionToken) {
        consents.withdraw(require(sessionToken), ConsentPurpose.TALENT_POOL);
    }

    /** Candidat de cette session ; sinon la personne doit se reconnecter. */
    @Transactional(readOnly = true)
    public UUID require(String sessionToken) {
        return candidateOf(sessionToken).orElseThrow(
                () -> ApiException.unauthorized("portal.session_expired", "Reconnectez-vous à votre espace"));
    }

    private String siteUrl(CompanyView company) {
        return company.careerDomain() != null ? "https://" + company.careerDomain()
                : urls.careers() + "/" + company.slug();
    }

    private static String newToken() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    /** Une empreinte suffit : le jeton est aléatoire, il ne se devine ni ne se retrouve. */
    private static String hash(String token) {
        try {
            return HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
