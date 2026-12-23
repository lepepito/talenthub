package ma.talenthub.search.domain;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.elasticsearch._types.ElasticsearchException;
import co.elastic.clients.elasticsearch._types.HealthStatus;
import co.elastic.clients.elasticsearch._types.VersionType;
import co.elastic.clients.elasticsearch.core.BulkRequest;
import co.elastic.clients.elasticsearch.core.BulkResponse;
import co.elastic.clients.elasticsearch.core.bulk.BulkResponseItem;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import ma.talenthub.shared.tenant.TenantContext;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

/**
 * Accès à l'index de l'entreprise courante. Le nom de l'index vient toujours du contexte, jamais de la
 * requête : une entreprise ne peut ni lire ni écrire dans l'index d'une autre.
 *
 * <p>Chaque écriture porte comme version l'instant où les données ont été lues : deux tâches qui se
 * croisent ne peuvent pas remettre une ancienne version par-dessus une plus récente.
 */
@Component
class CandidateIndex {

    /** À incrémenter quand le schéma change : un nouvel index est alors créé et rempli. */
    private static final String SCHEMA = "v2";
    private static final String MAPPING = "search/candidates-index.json";

    private final ElasticsearchClient client;
    private final Set<String> known = ConcurrentHashMap.newKeySet();

    CandidateIndex(ElasticsearchClient client) {
        this.client = client;
    }

    String name() {
        return "talenthub-candidats-" + SCHEMA + "-" + TenantContext.require();
    }

    /** Sans le créer. */
    boolean exists() {
        String name = name();
        try {
            return known.contains(name) || client.indices().exists(e -> e.index(name)).value();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Crée l'index s'il n'existe pas. */
    String ensure() {
        String name = name();
        if (!known.contains(name)) {
            try {
                if (!client.indices().exists(e -> e.index(name)).value()) {
                    create(name);
                }
                // Créé à l'instant, peut-être par une autre tâche : on attend qu'il soit interrogeable.
                client.cluster().health(h -> h.index(name).waitForStatus(HealthStatus.Yellow)
                        .timeout(t -> t.time("10s")));
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
            known.add(name);
        }
        return name;
    }

    private void create(String name) throws IOException {
        try (InputStream mapping = new ClassPathResource(MAPPING).getInputStream()) {
            client.indices().create(c -> c.index(name).withJson(mapping));
        } catch (ElasticsearchException e) {
            // Une autre tâche l'a créé entre-temps.
            if (!"resource_already_exists_exception".equals(e.error().type())) {
                throw e;
            }
        }
    }

    /** Vrai si le premier remplissage a déjà été demandé. */
    boolean filled() {
        String name = ensure();
        try {
            var mapping = client.indices().getMapping(g -> g.index(name)).mappings().get(name);
            return mapping != null && mapping.mappings().meta().containsKey("filled");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    void markFilled() {
        String name = ensure();
        try {
            client.indices().putMapping(p -> p.index(name)
                    .meta("filled", co.elastic.clients.json.JsonData.of(true)));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    void put(IndexedCandidate candidate, long version) {
        String name = ensure();
        ignoringStale(() -> client.index(i -> i.index(name)
                .id(candidate.candidateId().toString())
                .version(version)
                .versionType(VersionType.ExternalGte)
                .document(candidate.source())));
    }

    void delete(UUID candidateId, long version) {
        String name = ensure();
        ignoringStale(() -> client.delete(d -> d.index(name)
                .id(candidateId.toString())
                .version(version)
                .versionType(VersionType.ExternalGte)));
    }

    void putAll(List<IndexedCandidate> candidates, long version) {
        if (candidates.isEmpty()) {
            return;
        }
        String name = ensure();
        var bulk = new BulkRequest.Builder();
        for (IndexedCandidate candidate : candidates) {
            bulk.operations(o -> o.index(i -> i.index(name)
                    .id(candidate.candidateId().toString())
                    .version(version)
                    .versionType(VersionType.ExternalGte)
                    .document(candidate.source())));
        }
        try {
            BulkResponse response = client.bulk(bulk.build());
            for (BulkResponseItem item : response.items()) {
                if (item.error() != null && !"version_conflict_engine_exception".equals(item.error().type())) {
                    throw new IllegalStateException("Indexation refusée : " + item.error().reason());
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Supprime l'index : il est recréé vide au prochain accès. */
    void drop() {
        String name = name();
        known.remove(name);
        try {
            client.indices().delete(d -> d.index(name).ignoreUnavailable(true));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    ElasticsearchClient client() {
        return client;
    }

    private interface Write {
        void run() throws IOException;
    }

    private void ignoringStale(Write write) {
        try {
            write.run();
        } catch (ElasticsearchException e) {
            if (!"version_conflict_engine_exception".equals(e.error().type())) {
                // Index supprimé à la main, par exemple : la prochaine tentative le recrée.
                known.clear();
                throw e;
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
