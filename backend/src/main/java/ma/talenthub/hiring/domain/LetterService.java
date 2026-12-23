package ma.talenthub.hiring.domain;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.text.NumberFormat;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import ma.talenthub.applications.Activity;
import ma.talenthub.applications.ApplicationRef;
import ma.talenthub.applications.ApplicationStatus;
import ma.talenthub.applications.Applications;
import ma.talenthub.candidates.CandidateView;
import ma.talenthub.candidates.Candidates;
import ma.talenthub.hiring.LetterStatus;
import ma.talenthub.hiring.domain.Hiring.LetterInput;
import ma.talenthub.hiring.domain.Hiring.LetterTerms;
import ma.talenthub.hiring.domain.Hiring.LetterView;
import ma.talenthub.identity.CompanyDirectory;
import ma.talenthub.identity.CompanyView;
import ma.talenthub.identity.UserDirectory;
import ma.talenthub.identity.UserView;
import ma.talenthub.offers.ContractType;
import ma.talenthub.offers.OfferCatalog;
import ma.talenthub.offers.OfferView;
import ma.talenthub.offers.SalaryPeriod;
import ma.talenthub.shared.Ids;
import ma.talenthub.shared.audit.AuditTrail;
import ma.talenthub.shared.security.CurrentUser;
import ma.talenthub.shared.storage.FileStorage;
import ma.talenthub.shared.tenant.TenantContext;
import ma.talenthub.shared.text.Placeholders;
import ma.talenthub.shared.web.ApiException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** La lettre d'offre côté entreprise : préparer, envoyer pour signature, suivre. */
@Service
@Transactional
public class LetterService {

    private static final List<LetterStatus> IN_PROGRESS = List.of(LetterStatus.DRAFT, LetterStatus.SENT);

    private static final Map<String, Map<ContractType, String>> CONTRACTS = Map.of(
            "fr", Map.of(ContractType.CDI, "contrat à durée indéterminée (CDI)", ContractType.CDD,
                    "contrat à durée déterminée (CDD)", ContractType.INTERNSHIP, "stage",
                    ContractType.APPRENTICESHIP, "apprentissage", ContractType.ANAPEC, "contrat ANAPEC",
                    ContractType.FREELANCE, "prestation indépendante"),
            "en", Map.of(ContractType.CDI, "permanent contract", ContractType.CDD, "fixed-term contract",
                    ContractType.INTERNSHIP, "internship", ContractType.APPRENTICESHIP, "apprenticeship",
                    ContractType.ANAPEC, "ANAPEC contract", ContractType.FREELANCE, "freelance services"),
            "ar", Map.of(ContractType.CDI, "عقد غير محدد المدة", ContractType.CDD, "عقد محدد المدة",
                    ContractType.INTERNSHIP, "تدريب", ContractType.APPRENTICESHIP, "تكوين بالتدرج",
                    ContractType.ANAPEC, "عقد أنابيك", ContractType.FREELANCE, "عمل حر"));

    private final OfferLetterRepository letters;
    private final LetterTemplateService templates;
    private final Applications applications;
    private final Candidates candidates;
    private final OfferCatalog offers;
    private final CompanyDirectory companies;
    private final UserDirectory users;
    private final FileStorage storage;
    private final LetterPdf pdfs;
    private final SignatureLinks links;
    private final HiringNotifier notifier;
    private final AuditTrail audit;
    private final Clock clock;

    LetterService(OfferLetterRepository letters, LetterTemplateService templates, Applications applications,
            Candidates candidates, OfferCatalog offers, CompanyDirectory companies, UserDirectory users,
            FileStorage storage, LetterPdf pdfs, SignatureLinks links, HiringNotifier notifier, AuditTrail audit,
            Clock clock) {
        this.letters = letters;
        this.templates = templates;
        this.applications = applications;
        this.candidates = candidates;
        this.offers = offers;
        this.companies = companies;
        this.users = users;
        this.storage = storage;
        this.pdfs = pdfs;
        this.links = links;
        this.notifier = notifier;
        this.audit = audit;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<LetterView> list(UUID applicationId, CurrentUser user) {
        applications.requireVisible(applicationId, user);
        List<OfferLetter> list = letters.findByApplicationIdOrderByCreatedAtDesc(applicationId);
        Map<UUID, UserView> authors = users.byIds(list.stream().map(OfferLetter::getCreatedBy).toList());
        return list.stream().map(letter -> view(letter, authors)).toList();
    }

    /** Le texte du modèle rempli avec les conditions saisies, à relire avant d'enregistrer. */
    @Transactional(readOnly = true)
    public String preview(UUID applicationId, LetterTerms terms, CurrentUser user) {
        ApplicationRef application = applications.requireVisible(applicationId, user);
        CandidateView candidate = candidates.get(application.candidateId());
        OfferView offer = offers.get(application.offerId());
        CompanyView company = companies.get(TenantContext.require());
        String language = terms.locale();
        Locale format = HiringNotifier.formatting(language);
        DateTimeFormatter date = DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).withLocale(format);

        Map<String, String> values = new HashMap<>();
        values.put("candidate.firstName", candidate.firstName());
        values.put("candidate.lastName", candidate.lastName());
        values.put("offer.title", HiringNotifier.title(offer, language));
        values.put("company.name", company.name());
        values.put("contract", CONTRACTS.get(language).get(offer.contractType()));
        values.put("startDate", date.format(terms.startDate()));
        values.put("salary", salary(terms, format, language));
        values.put("trialPeriod", strip(terms.trialPeriod()));
        values.put("location", strip(terms.location()));
        values.put("respondBy", date.format(terms.respondBy()));
        values.put("signatory.name", terms.signatoryName().strip());
        values.put("signatory.role", strip(terms.signatoryRole()));
        values.put("today", date.format(today()));
        return Placeholders.render(templates.body(terms.templateId(), language), values)
                .replaceAll("\n{3,}", "\n\n").strip();
    }

    public LetterView create(UUID applicationId, LetterInput input, CurrentUser user) {
        ApplicationRef application = applications.requireVisible(applicationId, user);
        if (application.status() != ApplicationStatus.ACTIVE && application.status() != ApplicationStatus.HIRED) {
            throw ApiException.conflict("letter.application_closed", "La candidature n'est plus en cours");
        }
        checkDeadline(input.respondBy());
        // Une proposition restée sans réponse à son échéance laisse la place à la suivante.
        letters.findByApplicationIdOrderByCreatedAtDesc(applicationId).stream()
                .filter(l -> l.shownStatus(today()) == LetterStatus.EXPIRED)
                .forEach(OfferLetter::cancel);
        letters.flush();
        if (letters.existsByApplicationIdAndStatusIn(applicationId, IN_PROGRESS)) {
            throw ApiException.conflict("letter.in_progress", "Une lettre est déjà en cours pour cette candidature");
        }
        OfferLetter letter = letters.saveAndFlush(new OfferLetter(applicationId, input.locale(),
                input.content().strip(), input.respondBy(), user.userId()));
        audit.record("letter.created", "application", applicationId);
        return view(letter);
    }

    public LetterView update(UUID letterId, LetterInput input, CurrentUser user) {
        OfferLetter letter = requireDraft(letterId, user);
        checkDeadline(input.respondBy());
        letter.edit(input.content().strip(), input.respondBy());
        letters.flush();
        return view(letter);
    }

    public LetterView send(UUID letterId, CurrentUser user) {
        OfferLetter letter = requireDraft(letterId, user);
        ApplicationRef application = applications.requireVisible(letter.getApplicationId(), user);
        checkDeadline(letter.getRespondBy());
        CandidateView candidate = candidates.get(application.candidateId());
        if (candidate.email() == null) {
            throw ApiException.conflict("letter.no_email", "Le candidat n'a pas d'adresse e-mail");
        }
        byte[] document = render(letter, false);
        String key = FileStorage.keyFor("letters", Ids.next());
        storage.put(key, document);
        letter.send(key, sha256(document), clock.instant());
        notifier.letterSent(application, links.url(letter.getId()), letter.getRespondBy(), letter.getLocale(),
                user.userId());
        applications.recordActivity(application.id(), Activity.LETTER_SENT, user.userId(), Map.of());
        audit.record("letter.sent", "application", application.id());
        return view(letter);
    }

    /** Retire une proposition envoyée ; un brouillon, que personne n'a reçu, est simplement supprimé. */
    public void cancel(UUID letterId, CurrentUser user) {
        OfferLetter letter = require(letterId, user);
        if (!IN_PROGRESS.contains(letter.getStatus())) {
            throw ApiException.conflict("letter.answered", "Le candidat a déjà répondu");
        }
        if (letter.getStatus() == LetterStatus.DRAFT) {
            letters.delete(letter);
        } else {
            letter.cancel();
        }
        audit.record("letter.cancelled", "application", letter.getApplicationId());
    }

    /** La copie signée, sinon le document envoyé, sinon un aperçu du brouillon. */
    @Transactional(readOnly = true)
    public byte[] document(UUID letterId, CurrentUser user) {
        OfferLetter letter = require(letterId, user);
        if (letter.getSignedKey() != null) {
            return storage.get(letter.getSignedKey());
        }
        if (letter.getDocumentKey() != null) {
            return storage.get(letter.getDocumentKey());
        }
        return render(letter, true);
    }

    private byte[] render(OfferLetter letter, boolean draft) {
        CompanyView company = companies.get(TenantContext.require());
        return pdfs.letter(letter.getContent(), letter.getLocale(), company.name(), company.brandColor(), draft);
    }

    private LocalDate today() {
        return LocalDate.ofInstant(clock.instant(), ZoneId.of(companies.get(TenantContext.require()).timezone()));
    }

    private static String sha256(byte[] content) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private OfferLetter require(UUID letterId, CurrentUser user) {
        OfferLetter letter = letters.findById(letterId)
                .orElseThrow(() -> ApiException.notFound("letter.not_found", "Lettre introuvable"));
        applications.requireVisible(letter.getApplicationId(), user);
        return letter;
    }

    private OfferLetter requireDraft(UUID letterId, CurrentUser user) {
        OfferLetter letter = require(letterId, user);
        if (letter.getStatus() != LetterStatus.DRAFT) {
            throw ApiException.conflict("letter.not_draft", "La lettre est déjà envoyée");
        }
        return letter;
    }

    private void checkDeadline(LocalDate respondBy) {
        if (respondBy.isBefore(today())) {
            throw ApiException.badRequest("letter.deadline_passed", "La date limite de réponse est passée");
        }
    }

    private LetterView view(OfferLetter letter) {
        return view(letter, users.byIds(Set.of(letter.getCreatedBy())));
    }

    private LetterView view(OfferLetter letter, Map<UUID, UserView> authors) {
        UserView author = authors.get(letter.getCreatedBy());
        return new LetterView(letter.getId(), letter.getApplicationId(), letter.getLocale(),
                letter.shownStatus(today()), letter.getContent(), letter.getRespondBy(),
                author == null ? null : author.fullName(), letter.getCreatedAt(), letter.getSentAt(),
                letter.getViewedAt(), letter.getSignedAt(), letter.getDeclinedAt(), letter.getDeclineReason(),
                letter.getSignerName());
    }

    private static String salary(LetterTerms terms, Locale format, String language) {
        String amount = NumberFormat.getIntegerInstance(format).format(terms.salary()) + " " + terms.currency();
        boolean monthly = terms.period() == SalaryPeriod.MONTH;
        return amount + " " + switch (language) {
            case "ar" -> monthly ? "شهريا" : "سنويا";
            case "en" -> monthly ? "per month" : "per year";
            default -> monthly ? "par mois" : "par an";
        };
    }

    private static String strip(String value) {
        return value == null ? "" : value.strip();
    }
}
