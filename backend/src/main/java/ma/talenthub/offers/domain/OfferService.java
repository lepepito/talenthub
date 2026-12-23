package ma.talenthub.offers.domain;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import ma.talenthub.identity.AgencyClientDeleting;
import ma.talenthub.identity.AgencyClients;
import ma.talenthub.identity.CompanyDirectory;
import ma.talenthub.identity.UserDirectory;
import ma.talenthub.offers.OfferCatalog;
import ma.talenthub.offers.OfferCreated;
import ma.talenthub.offers.OfferCriteriaChanged;
import ma.talenthub.offers.OfferDeleting;
import ma.talenthub.offers.OfferStatus;
import ma.talenthub.offers.OfferView;
import ma.talenthub.offers.QuestionType;
import ma.talenthub.offers.SalaryPeriod;
import ma.talenthub.offers.ScreeningQuestion;
import ma.talenthub.offers.Skill;
import ma.talenthub.offers.Translation;
import ma.talenthub.offers.EducationLevel;
import ma.talenthub.offers.WorkMode;
import ma.talenthub.shared.Ids;
import ma.talenthub.shared.Slugs;
import ma.talenthub.shared.audit.AuditTrail;
import ma.talenthub.shared.quota.Metric;
import ma.talenthub.shared.quota.Quotas;
import ma.talenthub.shared.security.CurrentUser;
import ma.talenthub.shared.security.Role;
import ma.talenthub.shared.tenant.TenantContext;
import ma.talenthub.shared.web.ApiException;
import ma.talenthub.shared.web.PageResponse;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class OfferService implements OfferCatalog {

    private final OfferRepository offers;
    private final CompanyDirectory companies;
    private final UserDirectory users;
    private final AuditTrail audit;
    private final ApplicationEventPublisher events;
    private final Quotas quotas;
    private final ApprovalService approvals;
    private final AgencyClients agencyClients;
    private final Clock clock;

    OfferService(OfferRepository offers, CompanyDirectory companies, UserDirectory users, AuditTrail audit,
            ApplicationEventPublisher events, Quotas quotas, ApprovalService approvals, AgencyClients agencyClients,
            Clock clock) {
        this.offers = offers;
        this.companies = companies;
        this.users = users;
        this.audit = audit;
        this.events = events;
        this.quotas = quotas;
        this.approvals = approvals;
        this.agencyClients = agencyClients;
        this.clock = clock;
    }

    /** Un responsable de recrutement ne voit que les offres qui lui sont confiées. */
    @Transactional(readOnly = true)
    public PageResponse<OfferView> page(OfferStatus status, String query, UUID clientId, int page, int size,
            CurrentUser user) {
        String pattern = query == null || query.isBlank() ? "" : "%" + query.strip().toLowerCase(Locale.ROOT) + "%";
        return PageResponse.of(offers.search(status, managerFilter(user), clientId, pattern,
                PageResponse.request(page, size, Sort.by(Sort.Direction.DESC, "createdAt"))), Offer::toView);
    }

    @Transactional(readOnly = true)
    public OfferView view(UUID id, CurrentUser user) {
        Offer offer = require(id);
        UUID manager = managerFilter(user);
        if (manager != null && !manager.equals(offer.getManagerId())) {
            throw notFound();
        }
        return offer.toView();
    }

    @Override
    @Transactional(readOnly = true)
    public OfferView get(UUID id) {
        return require(id).toView();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<OfferView> findOpen(String slug) {
        LocalDate today = today();
        return offers.findBySlug(slug).filter(o -> isOpen(o, today)).map(Offer::toView);
    }

    @Override
    @Transactional(readOnly = true)
    public Map<UUID, OfferView> byIds(Collection<UUID> ids) {
        return offers.findAllById(ids).stream().map(Offer::toView)
                .collect(Collectors.toMap(OfferView::id, Function.identity()));
    }

    /** Offres visibles sur le site carrière, les plus récentes d'abord. */
    @Cacheable(cacheNames = OpenOffersCache.NAME, key = OpenOffersCache.KEY)
    @Transactional(readOnly = true)
    public List<OfferView> openOffers() {
        LocalDate today = today();
        return offers.findByStatusOrderByPublishedAtDesc(OfferStatus.PUBLISHED).stream()
                .filter(o -> isOpen(o, today))
                .map(Offer::toView)
                .toList();
    }

    public OfferView create(OfferData input, CurrentUser user) {
        OfferData data = normalize(input, input.recruiterId() == null ? user.userId() : input.recruiterId());
        Offer offer = new Offer(uniqueSlug(data.title()));
        offer.write(data, clock.instant());
        offers.saveAndFlush(offer);
        audit.record("offer.created", "offer", offer.getId());
        events.publishEvent(new OfferCreated(offer.getId(), null));
        return offer.toView();
    }

    public OfferView update(UUID id, OfferData input) {
        Offer offer = require(id);
        if (offer.getStatus() == OfferStatus.ARCHIVED) {
            throw ApiException.conflict("offer.archived", "Une offre archivée n'est plus modifiable");
        }
        if (input.version() != null && input.version() != offer.revision()) {
            throw ApiException.conflict("data.stale", "L'offre a été modifiée entre-temps, rechargez la page");
        }
        OfferView before = offer.toView();
        OfferData data = normalize(input, input.recruiterId() == null ? before.recruiterId() : input.recruiterId());
        offer.write(data, clock.instant());
        if (offer.getStatus() == OfferStatus.PUBLISHED) {
            requirePublishable(offer.toView());
        }
        approvals.offerEdited(before, offer.toView());
        offers.flush();
        audit.record("offer.updated", "offer", id);
        openOffersChanged();
        if (criteriaDiffer(before, offer.toView())) {
            events.publishEvent(new OfferCriteriaChanged(id));
        }
        return offer.toView();
    }

    /** Ce que le score des candidatures regarde. */
    private static boolean criteriaDiffer(OfferView a, OfferView b) {
        return !Objects.equals(a.title(), b.title()) || !Objects.equals(a.city(), b.city())
                || a.workMode() != b.workMode() || !Objects.equals(a.salaryMax(), b.salaryMax())
                || a.minExperienceYears() != b.minExperienceYears() || a.educationLevel() != b.educationLevel()
                || !Objects.equals(a.skills(), b.skills()) || !Objects.equals(a.languages(), b.languages());
    }

    public OfferView publish(UUID id) {
        Offer offer = require(id);
        if (offer.getStatus() == OfferStatus.PUBLISHED) {
            return offer.toView();
        }
        if (offer.getStatus() == OfferStatus.ARCHIVED) {
            throw ApiException.conflict("offer.archived", "Une offre archivée n'est plus modifiable");
        }
        requirePublishable(offer.toView());
        approvals.requireApproval(offer.toView());
        quotas.requireRoom(Metric.OFFERS);
        offer.publish(clock.instant());
        offers.flush();
        audit.record("offer.published", "offer", id);
        openOffersChanged();
        return offer.toView();
    }

    @Transactional(readOnly = true)
    public Approvals.OfferState approvalState(UUID id, CurrentUser user) {
        return approvals.state(view(id, user), user);
    }

    /** Demande la validation d'une offre complète, avant de pouvoir la publier (A2). */
    public Approvals.ApprovalView requestApproval(UUID id, Approvals.RequestInput input, CurrentUser user) {
        OfferView offer = require(id).toView();
        if (offer.status() == OfferStatus.PUBLISHED) {
            throw ApiException.conflict("offer.already_published", "L'offre est déjà publiée");
        }
        if (offer.status() == OfferStatus.ARCHIVED) {
            throw ApiException.conflict("offer.archived", "Une offre archivée n'est plus modifiable");
        }
        requirePublishable(offer);
        return approvals.request(offer, input, user);
    }

    public void cancelApproval(UUID id) {
        approvals.cancel(require(id).getId());
    }

    public OfferView close(UUID id) {
        Offer offer = require(id);
        if (offer.getStatus() != OfferStatus.PUBLISHED) {
            throw ApiException.conflict("offer.not_published", "Seule une offre publiée peut être clôturée");
        }
        offer.close(clock.instant());
        offers.flush();
        audit.record("offer.closed", "offer", id);
        openOffersChanged();
        return offer.toView();
    }

    public OfferView archive(UUID id) {
        Offer offer = require(id);
        if (offer.getStatus() == OfferStatus.PUBLISHED) {
            throw ApiException.conflict("offer.published", "Clôturez l'offre avant de l'archiver");
        }
        offer.archive(clock.instant());
        offers.flush();
        audit.record("offer.archived", "offer", id);
        openOffersChanged();
        return offer.toView();
    }

    /** Copie en brouillon, avec le même pipeline (A5). */
    public OfferView duplicate(UUID id, CurrentUser user) {
        OfferView source = require(id).toView();
        String title = source.title().length() > 140 ? source.title() : source.title() + " (copie)";
        OfferData data = new OfferData(title, source.summary(), source.description(), source.language(),
                source.translations(), source.department(), source.city(), source.country(), source.workMode(),
                source.contractType(), source.durationMonths(), source.salaryMin(), source.salaryMax(),
                source.salaryCurrency(), source.salaryPeriod(), source.salaryPublic(), source.minExperienceYears(),
                source.educationLevel(), source.skills(), source.languages(), source.questions(), null,
                user.userId(), source.managerId(), source.clientId(), null);
        Offer copy = new Offer(uniqueSlug(title));
        copy.write(data, clock.instant());
        offers.saveAndFlush(copy);
        audit.record("offer.duplicated", "offer", copy.getId(), Map.of("from", id.toString()));
        events.publishEvent(new OfferCreated(copy.getId(), id));
        return copy.toView();
    }

    /** Seuls les brouillons jamais publiés se suppriment ; les autres s'archivent. */
    public void delete(UUID id) {
        Offer offer = require(id);
        if (offer.getStatus() != OfferStatus.DRAFT || offer.getPublishedAt() != null) {
            throw ApiException.conflict("offer.not_draft", "Seul un brouillon peut être supprimé");
        }
        events.publishEvent(new OfferDeleting(id));
        offers.delete(offer);
        audit.record("offer.deleted", "offer", id);
    }

    @EventListener
    void on(AgencyClientDeleting event) {
        if (offers.existsByClientId(event.clientId())) {
            throw ApiException.conflict("client.in_use", "Des offres sont rattachées à ce client");
        }
    }

    private void requireClient(UUID clientId) {
        if (clientId != null && !agencyClients.names(List.of(clientId)).containsKey(clientId)) {
            throw ApiException.badRequest("offer.unknown_client", "Ce client n'est pas dans votre carnet");
        }
    }

    /** Clôture des offres dont la date est dépassée (worker, A5). */
    void closeExpired() {
        LocalDate today = today();
        for (Offer offer : offers.findByStatusAndClosesOnBefore(OfferStatus.PUBLISHED, today)) {
            offer.close(clock.instant());
            audit.record("offer.closed_automatically", "offer", offer.getId());
            openOffersChanged();
        }
    }

    private void openOffersChanged() {
        events.publishEvent(new OpenOffersChanged(TenantContext.require()));
    }

    private void requirePublishable(OfferView offer) {
        if (offer.description() == null || offer.description().isBlank()) {
            throw ApiException.badRequest("offer.description_required", "Ajoutez une description avant de publier");
        }
        if (offer.workMode() != WorkMode.REMOTE && (offer.city() == null || offer.city().isBlank())) {
            throw ApiException.badRequest("offer.city_required", "Indiquez la ville, sauf pour un poste à distance");
        }
        if (offer.closesOn() != null && offer.closesOn().isBefore(today())) {
            throw ApiException.badRequest("offer.closing_date_past", "La date de clôture est dépassée");
        }
    }

    private OfferData normalize(OfferData data, UUID recruiterId) {
        if (data.salaryMin() != null && data.salaryMax() != null && data.salaryMin() > data.salaryMax()) {
            throw ApiException.badRequest("offer.salary_range", "Le salaire minimum dépasse le maximum");
        }
        requireActiveMember(recruiterId);
        requireActiveMember(data.managerId());
        requireClient(data.clientId());

        Map<String, Translation> translations = new LinkedHashMap<>();
        if (data.translations() != null) {
            data.translations().forEach((locale, text) -> {
                if (!locale.equals(data.language()) && text != null) {
                    translations.put(locale, new Translation(text.title().strip(), blankToNull(text.summary()),
                            text.description().strip()));
                }
            });
        }
        List<Skill> skills = new ArrayList<>();
        Set<String> names = new HashSet<>();
        for (Skill skill : Objects.requireNonNullElse(data.skills(), List.<Skill>of())) {
            String name = skill.name().strip().replaceAll("\\s+", " ");
            rejectSensitive(name);
            if (names.add(name.toLowerCase(Locale.ROOT))) {
                skills.add(new Skill(name, skill.weight(), skill.required()));
            }
        }
        return new OfferData(data.title().strip(), blankToNull(data.summary()),
                Objects.requireNonNullElse(data.description(), "").strip(), data.language(), translations,
                blankToNull(data.department()), blankToNull(data.city()),
                Objects.requireNonNullElse(data.country(), "MA"), data.workMode(), data.contractType(),
                data.durationMonths(), data.salaryMin(), data.salaryMax(),
                Objects.requireNonNullElse(data.salaryCurrency(), "MAD"),
                Objects.requireNonNullElse(data.salaryPeriod(), SalaryPeriod.MONTH), data.salaryPublic(),
                data.minExperienceYears(), Objects.requireNonNullElse(data.educationLevel(), EducationLevel.NONE),
                skills, List.copyOf(Objects.requireNonNullElse(data.languages(), List.of())),
                normalizeQuestions(Objects.requireNonNullElse(data.questions(), List.of())), data.closesOn(),
                recruiterId, data.managerId(), data.clientId(), data.version());
    }

    private static List<ScreeningQuestion> normalizeQuestions(List<ScreeningQuestion> questions) {
        List<ScreeningQuestion> result = new ArrayList<>();
        Set<UUID> ids = new HashSet<>();
        for (ScreeningQuestion question : questions) {
            UUID id = question.id() != null && !ids.contains(question.id()) ? question.id() : Ids.next();
            ids.add(id);
            List<String> options = question.type() == QuestionType.CHOICE && question.options() != null
                    ? question.options().stream().map(String::strip).distinct().toList()
                    : List.of();
            if (question.type() == QuestionType.CHOICE && options.size() < 2) {
                throw ApiException.badRequest("offer.question_options",
                        "Une question à choix a au moins deux options");
            }
            rejectSensitive(question.label());
            options.forEach(OfferService::rejectSensitive);
            boolean eliminatory = question.eliminatory() && question.type() != QuestionType.TEXT;
            List<String> accepted = List.of();
            if (eliminatory && question.type() != QuestionType.NUMBER) {
                Set<String> allowed = question.type() == QuestionType.YES_NO
                        ? Set.of("yes", "no")
                        : Set.copyOf(options);
                accepted = question.acceptedAnswers() == null
                        ? List.of()
                        : question.acceptedAnswers().stream().map(String::strip).filter(allowed::contains).toList();
                if (accepted.isEmpty()) {
                    throw ApiException.badRequest("offer.question_accepted",
                            "Indiquez la réponse attendue des questions éliminatoires");
                }
            }
            if (eliminatory && question.type() == QuestionType.NUMBER && question.minimum() == null) {
                throw ApiException.badRequest("offer.question_minimum",
                        "Indiquez le minimum attendu des questions éliminatoires");
            }
            result.add(new ScreeningQuestion(id, question.label().strip(), question.type(), options,
                    question.required() || eliminatory, eliminatory, accepted,
                    eliminatory && question.type() == QuestionType.NUMBER ? question.minimum() : null));
        }
        return result;
    }

    /** Ni le score ni le tri éliminatoire ne portent sur un critère sensible (C6). */
    private static void rejectSensitive(String criterion) {
        SensitiveCriteria.find(criterion).ifPresent(category -> {
            throw ApiException.badRequest("offer.sensitive_" + category.name().toLowerCase(Locale.ROOT),
                    "Ce critère porte sur une information personnelle sensible : il ne peut pas servir à sélectionner")
                    .with("item", criterion.strip());
        });
    }

    private void requireActiveMember(UUID userId) {
        if (userId == null) {
            return;
        }
        var user = users.byIds(List.of(userId)).get(userId);
        if (user == null || !user.active()) {
            throw ApiException.badRequest("offer.unknown_member", "Personne introuvable dans l'équipe");
        }
    }

    private String uniqueSlug(String title) {
        String base = Slugs.slugify(title, "offre");
        if (base.length() > 120) {
            base = base.substring(0, 120).replaceAll("-+$", "");
        }
        String slug = base;
        for (int n = 2; offers.existsBySlug(slug); n++) {
            slug = base + "-" + n;
        }
        return slug;
    }

    private boolean isOpen(Offer offer, LocalDate today) {
        return offer.getStatus() == OfferStatus.PUBLISHED
                && (offer.getClosesOn() == null || !offer.getClosesOn().isBefore(today));
    }

    /** « Aujourd'hui » dans le fuseau de l'entreprise : la clôture suit sa journée. */
    private LocalDate today() {
        String zone = companies.get(TenantContext.require()).timezone();
        return LocalDate.ofInstant(clock.instant(), ZoneId.of(zone));
    }

    private Offer require(UUID id) {
        return offers.findById(id).orElseThrow(OfferService::notFound);
    }

    private static UUID managerFilter(CurrentUser user) {
        return user.role() == Role.HIRING_MANAGER ? user.userId() : null;
    }

    private static ApiException notFound() {
        return ApiException.notFound("offer.not_found", "Offre introuvable");
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
