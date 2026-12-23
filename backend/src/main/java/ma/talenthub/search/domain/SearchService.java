package ma.talenthub.search.domain;

import co.elastic.clients.elasticsearch._types.ElasticsearchException;
import co.elastic.clients.elasticsearch._types.FieldValue;
import co.elastic.clients.elasticsearch._types.SortOrder;
import co.elastic.clients.elasticsearch._types.aggregations.Aggregate;
import co.elastic.clients.elasticsearch._types.aggregations.Aggregation;
import co.elastic.clients.elasticsearch._types.query_dsl.Operator;
import co.elastic.clients.elasticsearch._types.query_dsl.Query;
import co.elastic.clients.elasticsearch.core.SearchRequest;
import co.elastic.clients.elasticsearch.core.SearchResponse;
import co.elastic.clients.elasticsearch.core.msearch.MultiSearchResponseItem;
import co.elastic.clients.elasticsearch.core.msearch.RequestItem;
import co.elastic.clients.elasticsearch.core.search.HighlightField;
import co.elastic.clients.elasticsearch.core.search.Hit;
import co.elastic.clients.util.NamedValue;
import java.io.IOException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import ma.talenthub.applications.Availability;
import ma.talenthub.candidates.CandidateView;
import ma.talenthub.candidates.Candidates;
import ma.talenthub.offers.EducationLevel;
import ma.talenthub.offers.OfferCatalog;
import ma.talenthub.offers.OfferView;
import ma.talenthub.search.CandidateSearch;
import ma.talenthub.search.CandidateSearch.ExperienceBand;
import ma.talenthub.search.SearchResult;
import ma.talenthub.search.SearchResult.FacetValue;
import ma.talenthub.shared.jobs.JobQueue;
import ma.talenthub.shared.web.ApiException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Recherche et facettes. Dans une facette « au choix » (ville, disponibilité…), les compteurs ignorent
 * sa propre sélection : on voit ce qu'apporterait une valeur de plus.
 */
@Service
public class SearchService {

    private static final Logger log = LoggerFactory.getLogger(SearchService.class);

    private static final List<String> TEXT_FIELDS = List.of("name^4", "email^4", "headline^3", "headline.fr^2",
            "headline.en^2", "headline.ar^2", "skills.text^3", "tags.text^3", "city.text^2", "text", "text.fr",
            "text.en", "text.ar", "letters", "letters.fr", "letters.en", "letters.ar");
    private static final List<String> CV_FIELDS = List.of("text", "text.fr", "text.en", "text.ar");
    private static final List<String> LETTER_FIELDS = List.of("letters", "letters.fr", "letters.en", "letters.ar");
    private static final String MARK_START = "\u0002";
    private static final String MARK_END = "\u0003";
    private static final Pattern SPACES = Pattern.compile("\\s+");
    /** L'opérateur « + » de la requête couperait « C++ » : ces noms sont traduits comme à l'indexation. */
    private static final Map<Pattern, String> TECH_NAMES = Map.of(
            Pattern.compile("(?i)c\\+\\+"), "cplusplus",
            Pattern.compile("(?i)c#"), "csharp",
            Pattern.compile("(?i)\\.net\\b"), "dotnet");

    /** Les facettes, dans l'ordre de la réponse. Les « au choix » ne comptent pas leur propre sélection. */
    private enum Facet {
        skills("skills", 40),
        cities("city", 30),
        availability("availability", 10),
        experience("experienceMonths", 0),
        education("education", 10),
        languages("languages", 10),
        tags("tags", 40),
        pools("pools", 50);

        private final String field;
        private final int size;

        Facet(String field, int size) {
            this.field = field;
            this.size = size;
        }

        /**
         * Sans filtre autour : Elasticsearch compte alors d'après les statistiques de l'index au lieu de
         * parcourir les fiches une par une (15 ms au lieu d'une seconde sur cinq millions).
         */
        Aggregation aggregation() {
            if (this != experience) {
                return Aggregation.of(a -> a.terms(t -> t.field(field).size(size)));
            }
            return Aggregation.of(a -> a.range(r -> {
                r.field(field);
                for (ExperienceBand band : ExperienceBand.values()) {
                    r.ranges(range -> {
                        range.key(band.name()).from((double) band.fromMonths());
                        if (band.toMonths() != null) {
                            range.to((double) band.toMonths());
                        }
                        return range;
                    });
                }
                return r;
            }));
        }
    }

    /** Ce qui est cherché : le texte, les critères tous exigés et les sélections « au choix ». */
    private record Criteria(String text, List<Query> required, Map<Facet, Query> chosen) {

        /** La requête avec toutes les sélections, sauf celle de {@code except}. */
        Query query(Facet except) {
            List<Query> selected = chosen.entrySet().stream()
                    .filter(e -> e.getKey() != except)
                    .map(Map.Entry::getValue)
                    .toList();
            return Query.of(q -> q.bool(b -> b.must(textQuery(text)).filter(required).filter(selected)));
        }
    }

    private final CandidateIndex index;
    private final Candidates candidates;
    private final OfferCatalog offers;
    private final JobQueue jobs;

    SearchService(CandidateIndex index, Candidates candidates, OfferCatalog offers, JobQueue jobs) {
        this.index = index;
        this.candidates = candidates;
        this.offers = offers;
        this.jobs = jobs;
    }

    @Transactional(readOnly = true)
    public SearchResult search(CandidateSearch search) {
        try {
            String name = index.ensure();
            Criteria criteria = criteria(search);
            SearchResponse<Map<String, Object>> response =
                    index.client().search(request(name, search, criteria), document());
            Map<Facet, Aggregate> facets = new EnumMap<>(Facet.class);
            response.aggregations().forEach((facet, aggregate) -> facets.put(Facet.valueOf(facet), aggregate));
            if (!criteria.chosen().isEmpty()) {
                facets.putAll(countWithoutOwnSelection(name, criteria));
            }
            return result(search, response, facets);
        } catch (IOException | ElasticsearchException e) {
            log.warn("Recherche impossible : {}", e.getMessage());
            throw ApiException.unavailable("search.unavailable", "La recherche est momentanément indisponible");
        }
    }

    @SuppressWarnings("unchecked")
    private static Class<Map<String, Object>> document() {
        return (Class<Map<String, Object>>) (Class<?>) Map.class;
    }

    /** Pour chaque sélection « au choix », une recherche sans elle, qui ne fait que compter sa facette. */
    private Map<Facet, Aggregate> countWithoutOwnSelection(String name, Criteria criteria) throws IOException {
        List<Facet> selected = List.copyOf(criteria.chosen().keySet());
        List<RequestItem> searches = selected.stream()
                .map(facet -> RequestItem.of(item -> item
                        .header(h -> h)
                        .body(b -> b.size(0).query(criteria.query(facet))
                                .aggregations(facet.name(), facet.aggregation()))))
                .toList();
        List<MultiSearchResponseItem<Void>> responses =
                index.client().msearch(m -> m.index(name).searches(searches), Void.class).responses();
        Map<Facet, Aggregate> facets = new EnumMap<>(Facet.class);
        for (int i = 0; i < selected.size(); i++) {
            var response = responses.get(i);
            if (response.isFailure()) {
                throw new IOException("Comptage impossible : " + response.failure().error().reason());
            }
            Facet facet = selected.get(i);
            facets.put(facet, response.result().aggregations().get(facet.name()));
        }
        return facets;
    }

    /** Repart d'un index vide et le remplit en tâche de fond. */
    @Transactional
    public void reindex() {
        index.drop();
        index.ensure();
        index.markFilled();
        jobs.enqueue(ReindexJob.TYPE, Map.of());
    }

    private static Criteria criteria(CandidateSearch search) {
        String text = search.q() == null ? "" : search.q().strip();
        List<Query> required = new ArrayList<>();
        search.skills().forEach(s -> required.add(term("skills", s)));
        search.languages().forEach(l -> required.add(term("languages", l)));
        search.tags().forEach(t -> required.add(term("tags", t)));

        Map<Facet, Query> chosen = new EnumMap<>(Facet.class);
        if (!search.cities().isEmpty()) {
            chosen.put(Facet.cities, terms("city", search.cities()));
        }
        if (!search.availability().isEmpty()) {
            chosen.put(Facet.availability,
                    terms("availability", search.availability().stream().map(Availability::name).toList()));
        }
        if (!search.education().isEmpty()) {
            chosen.put(Facet.education,
                    terms("education", search.education().stream().map(EducationLevel::name).toList()));
        }
        if (!search.pools().isEmpty()) {
            chosen.put(Facet.pools, terms("pools", search.pools().stream().map(UUID::toString).toList()));
        }
        if (!search.experience().isEmpty()) {
            chosen.put(Facet.experience, Query.of(q -> q.bool(b -> b
                    .should(search.experience().stream().map(SearchService::band).toList())
                    .minimumShouldMatch("1"))));
        }
        return new Criteria(text, required, chosen);
    }

    private SearchRequest request(String name, CandidateSearch search, Criteria criteria) {
        String text = criteria.text();
        var request = new SearchRequest.Builder()
                .index(name)
                .from(search.page() * search.size())
                .size(search.size())
                .trackTotalHits(t -> t.enabled(true))
                .query(criteria.query(null))
                .source(s -> s.filter(f -> f.excludes("text", "letters")));
        for (Facet facet : Facet.values()) {
            if (!criteria.chosen().containsKey(facet)) {
                request.aggregations(facet.name(), facet.aggregation());
            }
        }
        if (!text.isEmpty()) {
            request.highlight(h -> h
                    .preTags(MARK_START)
                    .postTags(MARK_END)
                    .fields(Stream.concat(CV_FIELDS.stream(), LETTER_FIELDS.stream())
                            .map(field -> NamedValue.of(field,
                                    HighlightField.of(f -> f.fragmentSize(180).numberOfFragments(2))))
                            .toList())
                    .fields(NamedValue.of("skills.text", HighlightField.of(f -> f.numberOfFragments(0)))));
            request.sort(s -> s.score(sc -> sc.order(SortOrder.Desc)));
        }
        request.sort(s -> s.field(f -> f.field("lastAppliedAt").order(SortOrder.Desc)));
        return request.build();
    }

    private static Query textQuery(String text) {
        if (text.isEmpty()) {
            return Query.of(q -> q.matchAll(m -> m));
        }
        String prepared = text;
        for (var tech : TECH_NAMES.entrySet()) {
            prepared = tech.getKey().matcher(prepared).replaceAll(tech.getValue());
        }
        String words = prepared;
        return Query.of(q -> q.bool(b -> b
                .should(s -> s.simpleQueryString(sq -> sq.query(words).fields(TEXT_FIELDS)
                        .defaultOperator(Operator.And)))
                // Un nom tapé à moitié (« Tah ») trouve quand même la personne.
                .should(s -> s.matchPhrasePrefix(m -> m.field("name").query(words).boost(4f)))
                .minimumShouldMatch("1")));
    }

    private static Query term(String field, String value) {
        return Query.of(q -> q.term(t -> t.field(field).value(value)));
    }

    private static Query terms(String field, List<String> values) {
        return Query.of(q -> q.terms(t -> t.field(field)
                .terms(v -> v.value(values.stream().map(FieldValue::of).toList()))));
    }

    private static Query band(ExperienceBand band) {
        return Query.of(q -> q.range(r -> r.number(n -> {
            n.field("experienceMonths").gte((double) band.fromMonths());
            if (band.toMonths() != null) {
                n.lt((double) band.toMonths());
            }
            return n;
        })));
    }

    private SearchResult result(CandidateSearch search, SearchResponse<Map<String, Object>> response,
            Map<Facet, Aggregate> counts) {
        List<Hit<Map<String, Object>>> hits = response.hits().hits();
        // La base fait foi : une personne effacée à l'instant n'apparaît pas, même si l'index la garde
        // encore quelques secondes.
        Map<UUID, CandidateView> views = candidates.byIds(hits.stream().map(h -> UUID.fromString(h.id())).toList());
        Map<UUID, OfferView> byOffer = offers.byIds(hits.stream()
                .map(h -> uuid(h.source().get("offerId")))
                .filter(Objects::nonNull)
                .distinct()
                .toList());
        List<SearchResult.Candidate> found = hits.stream()
                .map(h -> candidate(h, views.get(UUID.fromString(h.id())), byOffer))
                .filter(Objects::nonNull)
                .toList();

        Map<String, List<FacetValue>> facets = new LinkedHashMap<>();
        counts.forEach((facet, aggregate) -> facets.put(facet.name(), values(aggregate)));
        long total = response.hits().total() == null ? found.size() : response.hits().total().value();
        return new SearchResult(total, search.page(), search.size(), found, facets);
    }

    private static List<FacetValue> values(Aggregate aggregate) {
        if (aggregate.isRange()) {
            return aggregate.range().buckets().array().stream()
                    .filter(b -> b.docCount() > 0)
                    .map(b -> new FacetValue(b.key(), b.docCount()))
                    .toList();
        }
        // Un champ jamais rempli donne un résultat « non typé », sans valeurs.
        if (!aggregate.isSterms()) {
            return List.of();
        }
        return aggregate.sterms().buckets().array().stream()
                .map(b -> new FacetValue(b.key().stringValue(), b.docCount()))
                .toList();
    }

    private static SearchResult.Candidate candidate(Hit<Map<String, Object>> hit, CandidateView view,
            Map<UUID, OfferView> byOffer) {
        if (view == null || view.anonymized()) {
            return null;
        }
        Map<String, Object> source = hit.source();
        UUID offerId = uuid(source.get("offerId"));
        OfferView offer = offerId == null ? null : byOffer.get(offerId);
        return new SearchResult.Candidate(view.id(), uuid(source.get("applicationId")), offerId,
                offer == null ? null : offer.title(), view.firstName(), view.lastName(),
                (String) source.get("headline"), (String) source.get("city"),
                (Integer) source.get("experienceMonths"),
                source.get("education") == null ? null : EducationLevel.valueOf((String) source.get("education")),
                source.get("availability") == null ? null : Availability.valueOf((String) source.get("availability")),
                strings(source.get("languages")), strings(source.get("skills")), matchedSkills(hit), excerpts(hit),
                source.get("lastAppliedAt") == null ? null : Instant.parse((String) source.get("lastAppliedAt")),
                (Integer) source.getOrDefault("applications", 0), strings(source.get("tags")));
    }

    private static List<String> matchedSkills(Hit<Map<String, Object>> hit) {
        return hit.highlight().getOrDefault("skills.text", List.of()).stream()
                .map(value -> value.replace(MARK_START, "").replace(MARK_END, ""))
                .toList();
    }

    /** Un extrait du CV et un de la lettre ; la lettre est omise si elle ne fait que répéter le CV. */
    private static List<String> excerpts(Hit<Map<String, Object>> hit) {
        Optional<String> cv = bestFragment(hit, CV_FIELDS);
        Optional<String> letter = bestFragment(hit, LETTER_FIELDS)
                .filter(l -> cv.map(c -> !plain(c).contains(plain(l))).orElse(true));
        return Stream.concat(cv.stream(), letter.stream()).toList();
    }

    /** Parmi les variantes linguistiques d'un texte, celle qui surligne le plus de mots. */
    private static Optional<String> bestFragment(Hit<Map<String, Object>> hit, List<String> fields) {
        return fields.stream()
                .flatMap(field -> hit.highlight().getOrDefault(field, List.of()).stream())
                .map(SearchService::tidy)
                .max(Comparator.comparingLong(f -> f.chars().filter(c -> c == MARK_START.charAt(0)).count()));
    }

    private static String plain(String fragment) {
        return fragment.replace(MARK_START, "").replace(MARK_END, "");
    }

    /**
     * Les retours à la ligne d'un CV n'ont pas de sens dans un extrait, et un extrait peut couper un
     * passage surligné : les marques sont alors refermées.
     */
    static String tidy(String fragment) {
        String text = SPACES.matcher(fragment).replaceAll(" ").strip();
        int start = text.indexOf(MARK_START);
        int end = text.indexOf(MARK_END);
        if (end >= 0 && (start < 0 || end < start)) {
            text = MARK_START + text;
        }
        return text.lastIndexOf(MARK_START) > text.lastIndexOf(MARK_END) ? text + MARK_END : text;
    }

    @SuppressWarnings("unchecked")
    private static List<String> strings(Object value) {
        return value == null ? List.of() : new ArrayList<>(new LinkedHashSet<>((List<String>) value));
    }

    private static UUID uuid(Object value) {
        return value == null ? null : UUID.fromString((String) value);
    }
}
