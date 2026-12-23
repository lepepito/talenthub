package ma.talenthub.hiring.domain;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.time.temporal.ChronoUnit;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import ma.talenthub.applications.Activity;
import ma.talenthub.applications.ApplicationRef;
import ma.talenthub.applications.Applications;
import ma.talenthub.candidates.CandidateView;
import ma.talenthub.candidates.Candidates;
import ma.talenthub.hiring.LetterStatus;
import ma.talenthub.hiring.domain.Hiring.DeclineInput;
import ma.talenthub.hiring.domain.Hiring.SignInput;
import ma.talenthub.hiring.domain.Hiring.SigningView;
import ma.talenthub.identity.CompanyDirectory;
import ma.talenthub.identity.CompanyView;
import ma.talenthub.offers.OfferCatalog;
import ma.talenthub.shared.Ids;
import ma.talenthub.shared.audit.AuditTrail;
import ma.talenthub.shared.storage.FileStorage;
import ma.talenthub.shared.tenant.TenantContext;
import ma.talenthub.shared.web.ApiException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * La lettre côté candidat, par son lien personnel : lecture, puis signature ou refus confirmés par un
 * code à usage unique envoyé à son adresse. C'est une signature électronique simple (pas une
 * signature qualifiée au sens de la loi 53-05).
 */
@Service
@Transactional
public class SigningService {

    private static final Duration CODE_VALIDITY = Duration.ofMinutes(15);

    /** Le fichier proposé au candidat, avec le nom sous lequel l'enregistrer. */
    public record Document(String filename, byte[] content) {
    }

    private final OfferLetterRepository letters;
    private final Applications applications;
    private final Candidates candidates;
    private final OfferCatalog offers;
    private final CompanyDirectory companies;
    private final FileStorage storage;
    private final LetterPdf pdfs;
    private final SignatureLinks links;
    private final HiringNotifier notifier;
    private final AuditTrail audit;
    private final Clock clock;
    private final SecureRandom random = new SecureRandom();

    SigningService(OfferLetterRepository letters, Applications applications, Candidates candidates,
            OfferCatalog offers, CompanyDirectory companies, FileStorage storage, LetterPdf pdfs,
            SignatureLinks links, HiringNotifier notifier, AuditTrail audit, Clock clock) {
        this.letters = letters;
        this.applications = applications;
        this.candidates = candidates;
        this.offers = offers;
        this.companies = companies;
        this.storage = storage;
        this.pdfs = pdfs;
        this.links = links;
        this.notifier = notifier;
        this.audit = audit;
        this.clock = clock;
    }

    public SigningView view(UUID letterId) {
        OfferLetter letter = require(letterId);
        LocalDate today = today(company());
        if (letter.isAwaiting(today)) {
            letter.viewed(clock.instant());
        }
        ApplicationRef application = application(letter);
        CandidateView candidate = candidates.get(application.candidateId());
        CompanyView company = company();
        LetterStatus status = letter.shownStatus(today);
        boolean readable = status != LetterStatus.CANCELLED && !letter.getContent().isEmpty();
        return new SigningView(company.name(), company.slug(), company.brandColor(), letter.getLocale(),
                candidate.firstName(), HiringNotifier.title(offers.get(application.offerId()), letter.getLocale()),
                readable ? letter.getContent() : null, letter.getRespondBy(), status, letter.getSignedAt(),
                letter.getDeclinedAt(), masked(candidate.email()));
    }

    @Transactional(readOnly = true)
    public Document document(UUID letterId) {
        OfferLetter letter = require(letterId);
        String key = letter.getSignedKey() != null ? letter.getSignedKey() : letter.getDocumentKey();
        if (letter.getStatus() == LetterStatus.CANCELLED || key == null) {
            throw notFound();
        }
        String filename = letter.getSignedKey() != null ? "lettre-signee.pdf" : "lettre-d-offre.pdf";
        return new Document(filename, storage.get(key));
    }

    public void sendCode(UUID letterId) {
        OfferLetter letter = requireAwaiting(letterId);
        String code = String.format(Locale.ROOT, "%06d", random.nextInt(1_000_000));
        letter.newCode(hash(letterId, code), CODE_VALIDITY, clock.instant());
        notifier.signatureCode(application(letter), code, letter.getLocale());
    }

    /**
     * @return faux si le code est faux ou périmé. L'appelant le signale après la transaction, pour que
     *         l'essai raté reste compté.
     */
    public boolean sign(UUID letterId, SignInput input, String ip, String agent) {
        OfferLetter letter = requireAwaiting(letterId);
        Instant now = clock.instant();
        if (!letter.useCode(hash(letterId, input.code()), now)) {
            return false;
        }
        ApplicationRef application = application(letter);
        CandidateView candidate = candidates.get(application.candidateId());
        CompanyView company = company();
        String name = input.fullName().strip();
        String browser = agent == null ? "" : agent.substring(0, Math.min(agent.length(), 300));
        var proof = new LetterPdf.Signature(name, candidate.email(), moment(now, company, letter.getLocale()), ip,
                browser, letter.getDocumentSha256(), letter.getId().toString());
        String key = FileStorage.keyFor("letters", Ids.next());
        storage.put(key, pdfs.signed(storage.get(letter.getDocumentKey()), letter.getLocale(), company.name(),
                company.brandColor(), proof));
        letter.sign(name, ip, browser, key, now);
        applications.markHired(application.id());
        applications.recordActivity(application.id(), Activity.LETTER_SIGNED, null, Map.of());
        audit.record("letter.signed", "application", application.id());
        notifier.signedCopy(application, links.url(letterId), letter.getLocale());
        notifier.letterAnswered(application, letter.getCreatedBy(), true);
        return true;
    }

    /** @return faux si le code est faux ou périmé, comme pour la signature */
    public boolean decline(UUID letterId, DeclineInput input) {
        OfferLetter letter = requireAwaiting(letterId);
        Instant now = clock.instant();
        if (!letter.useCode(hash(letterId, input.code()), now)) {
            return false;
        }
        ApplicationRef application = application(letter);
        letter.decline(DecisionService.blankToNull(input.reason()), now);
        applications.recordActivity(application.id(), Activity.LETTER_DECLINED, null, Map.of());
        audit.record("letter.declined", "application", application.id());
        notifier.letterAnswered(application, letter.getCreatedBy(), false);
        return true;
    }

    private OfferLetter require(UUID letterId) {
        return letters.findById(letterId)
                .filter(l -> l.getStatus() != LetterStatus.DRAFT)
                .orElseThrow(SigningService::notFound);
    }

    private OfferLetter requireAwaiting(UUID letterId) {
        OfferLetter letter = require(letterId);
        if (!letter.isAwaiting(today(company()))) {
            throw ApiException.conflict("signature.closed", "Cette proposition n'attend plus de réponse");
        }
        return letter;
    }

    private ApplicationRef application(OfferLetter letter) {
        List<ApplicationRef> found = applications.byIds(List.of(letter.getApplicationId()));
        if (found.isEmpty()) {
            throw notFound();
        }
        return found.getFirst();
    }

    private CompanyView company() {
        return companies.get(TenantContext.require());
    }

    private LocalDate today(CompanyView company) {
        return LocalDate.ofInstant(clock.instant(), ZoneId.of(company.timezone()));
    }

    /** « 23 décembre 2026 à 10:15:02 (Africa/Casablanca), 2026-12-23T10:15:02Z » : l'heure locale et l'exacte. */
    private static String moment(Instant at, CompanyView company, String locale) {
        String local = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.LONG, FormatStyle.MEDIUM)
                .withLocale(HiringNotifier.formatting(locale))
                .withZone(ZoneId.of(company.timezone()))
                .format(at);
        return local + " (" + company.timezone() + "), " + at.truncatedTo(ChronoUnit.SECONDS);
    }

    static String masked(String email) {
        if (email == null || email.indexOf('@') < 1) {
            return null;
        }
        return email.charAt(0) + "•••" + email.substring(email.indexOf('@'));
    }

    private static String hash(UUID letterId, String code) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest((letterId + ":" + code).getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static ApiException notFound() {
        return ApiException.notFound("signature.not_found", "Lien invalide ou proposition retirée");
    }
}
