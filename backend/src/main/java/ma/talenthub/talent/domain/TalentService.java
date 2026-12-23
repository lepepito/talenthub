package ma.talenthub.talent.domain;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import ma.talenthub.applications.Applications;
import ma.talenthub.applications.Candidacy;
import ma.talenthub.candidates.CandidateView;
import ma.talenthub.candidates.Candidates;
import ma.talenthub.compliance.ConsentPurpose;
import ma.talenthub.compliance.Consents;
import ma.talenthub.identity.UserDirectory;
import ma.talenthub.identity.UserView;
import ma.talenthub.messaging.MessageView;
import ma.talenthub.messaging.Messaging;
import ma.talenthub.offers.OfferCatalog;
import ma.talenthub.offers.OfferView;
import ma.talenthub.shared.audit.AuditTrail;
import ma.talenthub.shared.security.CurrentUser;
import ma.talenthub.shared.web.ApiException;
import ma.talenthub.shared.web.PageResponse;
import ma.talenthub.talent.CandidateLabelsChanged;
import ma.talenthub.talent.TalentDirectory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Étiquettes et viviers (B6). */
@Service
@Transactional
public class TalentService implements TalentDirectory {

    private static final int MAX_TAGS = 20;
    private static final int MAX_TAG_LENGTH = 40;
    /** Une même personne n'est pas relancée sur son accord plus d'une fois par quinzaine. */
    private static final Duration ASK_AGAIN_AFTER = Duration.ofDays(14);

    public record TagCount(String label, long candidates) {
    }

    public record PoolView(UUID id, String name, String description, long members) {
    }

    public record PoolRef(UUID id, String name) {
    }

    public record MemberView(UUID candidateId, String name, String email, String city, List<String> tags,
            UUID applicationId, UUID offerId, String offerTitle, Instant lastAppliedAt, String addedByName,
            Instant addedAt) {
    }

    /** @param withoutConsent noms des personnes laissées de côté faute d'accord */
    public record AddResult(int added, int alreadyThere, List<String> withoutConsent) {
    }

    public record CandidateTalent(List<String> tags, List<PoolRef> pools, boolean consented,
            Instant consentRequestedAt) {
    }

    private final CandidateTagRepository tags;
    private final TalentPoolRepository pools;
    private final TalentPoolMemberRepository members;
    private final Candidates candidates;
    private final Applications applications;
    private final OfferCatalog offers;
    private final Consents consents;
    private final Messaging messaging;
    private final UserDirectory users;
    private final AuditTrail audit;
    private final ApplicationEventPublisher publisher;
    private final Clock clock;

    TalentService(CandidateTagRepository tags, TalentPoolRepository pools, TalentPoolMemberRepository members,
            Candidates candidates, Applications applications, OfferCatalog offers, Consents consents,
            Messaging messaging, UserDirectory users, AuditTrail audit, ApplicationEventPublisher publisher,
            Clock clock) {
        this.tags = tags;
        this.pools = pools;
        this.members = members;
        this.candidates = candidates;
        this.applications = applications;
        this.offers = offers;
        this.consents = consents;
        this.messaging = messaging;
        this.users = users;
        this.audit = audit;
        this.publisher = publisher;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<TagCount> tags() {
        return tags.counts().stream().map(t -> new TagCount(t.getLabel(), t.getCandidates())).toList();
    }

    public List<String> setTags(UUID candidateId, List<String> labels) {
        requirePerson(candidateId);
        Map<String, String> wanted = normalize(labels);
        if (wanted.size() > MAX_TAGS) {
            throw ApiException.badRequest("tag.too_many", "Vingt étiquettes au maximum par candidat");
        }
        List<CandidateTag> current = tags.findByCandidateIdIn(List.of(candidateId));
        Set<String> kept = current.stream().map(t -> key(t.label())).collect(Collectors.toSet());
        tags.deleteAll(current.stream().filter(t -> !wanted.containsKey(key(t.label()))).toList());
        wanted.forEach((key, label) -> {
            if (!kept.contains(key)) {
                tags.save(new CandidateTag(candidateId, label));
            }
        });
        publisher.publishEvent(new CandidateLabelsChanged(candidateId));
        return wanted.values().stream().sorted(String.CASE_INSENSITIVE_ORDER).toList();
    }

    /** Ajoute les mêmes étiquettes à plusieurs candidats ; les fiches effacées sont ignorées. */
    public int addTags(Collection<UUID> candidateIds, List<String> labels) {
        Map<String, String> wanted = normalize(labels);
        if (wanted.isEmpty()) {
            throw ApiException.badRequest("tag.empty", "Indiquez au moins une étiquette");
        }
        List<CandidateView> people = people(candidateIds);
        Map<UUID, List<CandidateTag>> current = tags.findByCandidateIdIn(people.stream().map(CandidateView::id).toList())
                .stream()
                .collect(Collectors.groupingBy(CandidateTag::candidateId));
        int updated = 0;
        for (CandidateView person : people) {
            Set<String> has = current.getOrDefault(person.id(), List.of()).stream()
                    .map(t -> key(t.label()))
                    .collect(Collectors.toSet());
            List<String> missing = wanted.entrySet().stream()
                    .filter(e -> !has.contains(e.getKey()))
                    .map(Map.Entry::getValue)
                    .limit(Math.max(0, MAX_TAGS - has.size()))
                    .toList();
            if (!missing.isEmpty()) {
                missing.forEach(label -> tags.save(new CandidateTag(person.id(), label)));
                publisher.publishEvent(new CandidateLabelsChanged(person.id()));
                updated++;
            }
        }
        return updated;
    }

    @Transactional(readOnly = true)
    public List<PoolView> pools() {
        Map<UUID, Long> sizes = members.sizes().stream()
                .collect(Collectors.toMap(TalentPoolMemberRepository.PoolSize::getPoolId,
                        TalentPoolMemberRepository.PoolSize::getMembers));
        return pools.findAllByOrderByNameAsc().stream()
                .map(p -> view(p, sizes.getOrDefault(p.getId(), 0L)))
                .toList();
    }

    @Transactional(readOnly = true)
    public PoolView pool(UUID id) {
        TalentPool pool = requirePool(id);
        return view(pool, members.findByPoolId(id).size());
    }

    public PoolView create(String name, String description, CurrentUser user) {
        String cleaned = name.strip();
        if (pools.existsByNameIgnoreCase(cleaned)) {
            throw ApiException.conflict("pool.name_taken", "Un vivier porte déjà ce nom");
        }
        TalentPool pool = pools.save(new TalentPool(cleaned, blankToNull(description), user.userId()));
        audit.record("pool.created", "talent_pool", pool.getId());
        return view(pool, 0);
    }

    public PoolView update(UUID id, String name, String description) {
        TalentPool pool = requirePool(id);
        String cleaned = name.strip();
        if (!pool.name().equalsIgnoreCase(cleaned) && pools.existsByNameIgnoreCase(cleaned)) {
            throw ApiException.conflict("pool.name_taken", "Un vivier porte déjà ce nom");
        }
        pool.describe(cleaned, blankToNull(description));
        return view(pool, members.findByPoolId(id).size());
    }

    public void delete(UUID id) {
        TalentPool pool = requirePool(id);
        List<UUID> affected = members.findByPoolId(id).stream().map(TalentPoolMember::candidateId).toList();
        // La base retire les membres avec le vivier.
        pools.delete(pool);
        affected.forEach(c -> publisher.publishEvent(new CandidateLabelsChanged(c)));
        audit.record("pool.deleted", "talent_pool", id, Map.of("members", String.valueOf(affected.size())));
    }

    @Transactional(readOnly = true)
    public PageResponse<MemberView> members(UUID poolId, int page, int size) {
        requirePool(poolId);
        Page<TalentPoolMember> found = members.findByPoolIdOrderByCreatedAtDesc(poolId,
                PageResponse.request(page, size, Sort.unsorted()));
        List<UUID> ids = found.getContent().stream().map(TalentPoolMember::candidateId).toList();
        Map<UUID, CandidateView> people = candidates.byIds(ids);
        Map<UUID, List<String>> labels = tagsOf(ids);
        Map<UUID, UserView> adders = users.byIds(found.getContent().stream().map(TalentPoolMember::addedBy).toList());
        Map<UUID, Candidacy> latest = ids.stream()
                .flatMap(id -> applications.history(id).stream().limit(1).map(c -> Map.entry(id, c)))
                .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
        Map<UUID, OfferView> offered = offers.byIds(latest.values().stream().map(Candidacy::offerId).toList());
        return PageResponse.of(found, m -> {
            CandidateView person = people.get(m.candidateId());
            Candidacy candidacy = latest.get(m.candidateId());
            OfferView offer = candidacy == null ? null : offered.get(candidacy.offerId());
            UserView adder = adders.get(m.addedBy());
            return new MemberView(person.id(), name(person), person.email(), person.city(),
                    labels.getOrDefault(person.id(), List.of()), candidacy == null ? null : candidacy.id(),
                    offer == null ? null : offer.id(), offer == null ? null : offer.title(),
                    candidacy == null ? null : candidacy.appliedAt(), adder == null ? null : adder.fullName(),
                    m.getCreatedAt());
        });
    }

    /** Seuls entrent ceux qui ont accepté que leur profil soit gardé ; les autres sont nommés. */
    public AddResult addMembers(UUID poolId, Collection<UUID> candidateIds, CurrentUser user) {
        requirePool(poolId);
        List<CandidateView> people = people(candidateIds);
        List<UUID> ids = people.stream().map(CandidateView::id).toList();
        Set<UUID> consenting = consents.consenting(ids, ConsentPurpose.TALENT_POOL);
        Set<UUID> already = members.findByPoolId(poolId).stream()
                .map(TalentPoolMember::candidateId)
                .collect(Collectors.toSet());
        int added = 0;
        int present = 0;
        List<String> refused = new ArrayList<>();
        for (CandidateView person : people) {
            if (already.contains(person.id())) {
                present++;
            } else if (!consenting.contains(person.id())) {
                refused.add(name(person));
            } else {
                members.save(new TalentPoolMember(poolId, person.id(), user.userId()));
                publisher.publishEvent(new CandidateLabelsChanged(person.id()));
                added++;
            }
        }
        if (added > 0) {
            audit.record("pool.members_added", "talent_pool", poolId, Map.of("count", String.valueOf(added)));
        }
        return new AddResult(added, present, refused);
    }

    public void removeMember(UUID poolId, UUID candidateId) {
        requirePool(poolId);
        List<TalentPoolMember> found = members.findByCandidateIdIn(List.of(candidateId)).stream()
                .filter(m -> m.poolId().equals(poolId))
                .toList();
        members.deleteAll(found);
        if (!found.isEmpty()) {
            publisher.publishEvent(new CandidateLabelsChanged(candidateId));
        }
    }

    @Transactional(readOnly = true)
    public CandidateTalent summary(UUID candidateId) {
        requirePerson(candidateId);
        Map<UUID, String> names = poolNames();
        List<PoolRef> mine = members.findByCandidateIdIn(List.of(candidateId)).stream()
                .map(m -> new PoolRef(m.poolId(), names.get(m.poolId())))
                .sorted((a, b) -> a.name().compareToIgnoreCase(b.name()))
                .toList();
        boolean consented = !consents.consenting(List.of(candidateId), ConsentPurpose.TALENT_POOL).isEmpty();
        return new CandidateTalent(tagsOf(List.of(candidateId)).getOrDefault(candidateId, List.of()), mine, consented,
                consented ? null : lastRequest(candidateId));
    }

    /** Envoie au candidat le lien de sa page de suivi, où il peut accepter que son profil soit gardé. */
    public void requestConsent(UUID candidateId, CurrentUser user) {
        CandidateView person = requirePerson(candidateId);
        if (person.email() == null) {
            throw ApiException.badRequest("candidate.no_email", "Ce candidat n'a pas d'adresse e-mail");
        }
        if (!consents.consenting(List.of(candidateId), ConsentPurpose.TALENT_POOL).isEmpty()) {
            throw ApiException.conflict("consent.already_given", "Ce candidat a déjà donné son accord");
        }
        Instant asked = lastRequest(candidateId);
        if (asked != null && asked.isAfter(clock.instant().minus(ASK_AGAIN_AFTER))) {
            throw ApiException.conflict("consent.already_requested",
                    "Cette personne a été sollicitée il y a moins de deux semaines");
        }
        Candidacy latest = applications.history(candidateId).stream().findFirst()
                .orElseThrow(() -> ApiException.badRequest("consent.no_application",
                        "Ce candidat n'a aucune candidature"));
        String locale = person.locale() == null ? "fr" : person.locale();
        messaging.sendTemplate(Messaging.TALENT_POOL_REQUEST, new Messaging.Envelope(person.email(), name(person),
                locale, latest.id(), person.id(),
                Map.of("candidate.firstName", person.firstName(),
                        "trackingUrl", applications.trackingUrl(latest.id())),
                user.userId()));
        audit.record("consent.requested", "candidate", candidateId, Map.of("purpose", "TALENT_POOL"));
    }

    @Override
    @Transactional(readOnly = true)
    public Map<UUID, Labels> labels(Collection<UUID> candidateIds) {
        Map<UUID, List<String>> labels = tagsOf(candidateIds);
        Map<UUID, List<UUID>> pooled = members.findByCandidateIdIn(candidateIds).stream()
                .collect(Collectors.groupingBy(TalentPoolMember::candidateId,
                        Collectors.mapping(TalentPoolMember::poolId, Collectors.toList())));
        return candidateIds.stream().distinct().collect(Collectors.toMap(Function.identity(),
                id -> new Labels(labels.getOrDefault(id, List.of()), pooled.getOrDefault(id, List.of()))));
    }

    @Override
    @Transactional(readOnly = true)
    public Map<UUID, String> poolNames() {
        return pools.findAll().stream().collect(Collectors.toMap(TalentPool::getId, TalentPool::name));
    }

    private Map<UUID, List<String>> tagsOf(Collection<UUID> candidateIds) {
        return tags.findByCandidateIdIn(candidateIds).stream()
                .collect(Collectors.groupingBy(CandidateTag::candidateId, Collectors.mapping(CandidateTag::label,
                        Collectors.collectingAndThen(Collectors.toList(),
                                list -> list.stream().sorted(String.CASE_INSENSITIVE_ORDER).toList()))));
    }

    private Instant lastRequest(UUID candidateId) {
        List<UUID> ids = applications.history(candidateId).stream().map(Candidacy::id).toList();
        return messaging.history(ids).stream()
                .filter(m -> Messaging.TALENT_POOL_REQUEST.equals(m.templateKey()))
                .map(MessageView::queuedAt)
                .findFirst()
                .orElse(null);
    }

    private CandidateView requirePerson(UUID candidateId) {
        if (!candidates.isSearchable(candidateId)) {
            throw ApiException.notFound("candidate.not_found", "Candidat introuvable");
        }
        return candidates.get(candidateId);
    }

    /** Les fiches désignant encore quelqu'un, dans l'ordre demandé. */
    private List<CandidateView> people(Collection<UUID> candidateIds) {
        Map<UUID, CandidateView> found = candidates.byIds(candidateIds);
        List<CandidateView> people = candidateIds.stream()
                .distinct()
                .map(found::get)
                .filter(c -> c != null && !c.anonymized() && candidates.isSearchable(c.id()))
                .toList();
        if (people.isEmpty()) {
            throw ApiException.notFound("candidate.not_found", "Candidat introuvable");
        }
        return people;
    }

    private TalentPool requirePool(UUID id) {
        return pools.findById(id)
                .orElseThrow(() -> ApiException.notFound("pool.not_found", "Vivier introuvable"));
    }

    private static PoolView view(TalentPool pool, long size) {
        return new PoolView(pool.getId(), pool.name(), pool.description(), size);
    }

    /**
     * Étiquettes nettoyées, sans doublon de casse, dans l'ordre reçu. Une étiquette déjà employée
     * dans l'entreprise garde son écriture : « JAVA » rejoint « Java ».
     */
    private Map<String, String> normalize(List<String> labels) {
        Map<String, String> result = new LinkedHashMap<>();
        for (String raw : labels) {
            String label = raw == null ? "" : raw.strip().replaceAll("\\s+", " ");
            if (label.isEmpty()) {
                continue;
            }
            if (label.length() > MAX_TAG_LENGTH) {
                throw ApiException.badRequest("tag.too_long", "Une étiquette tient en 40 caractères");
            }
            result.putIfAbsent(key(label), label);
        }
        result.replaceAll((key, label) -> tags.findFirstByLabelIgnoreCaseOrderByCreatedAtAsc(label)
                .map(CandidateTag::label)
                .orElse(label));
        return result;
    }

    private static String key(String label) {
        return label.toLowerCase(Locale.ROOT);
    }

    private static String name(CandidateView person) {
        return (person.firstName() + " " + person.lastName()).strip();
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
