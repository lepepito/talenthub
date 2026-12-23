package ma.talenthub.offers.domain;

import java.time.Duration;
import java.util.List;
import ma.talenthub.offers.OfferView;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.CachingConfigurer;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.interceptor.CacheErrorHandler;
import org.springframework.cache.interceptor.LoggingCacheErrorHandler;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.cache.RedisCacheManager;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.serializer.JacksonJsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializationContext.SerializationPair;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;
import tools.jackson.databind.json.JsonMapper;

/**
 * La liste des offres ouvertes de chaque entreprise est gardée dans Redis : elle est lue à chaque visite de son
 * site carrière et par les sites d'emploi. La clé est l'entreprise, qui ne lit donc jamais la liste d'une autre.
 * Si Redis est indisponible, l'erreur est notée et la liste est lue dans la base.
 */
@Configuration(proxyBeanMethods = false)
@EnableCaching
class OpenOffersCache implements CachingConfigurer {

    static final String NAME = "open-offers";
    static final String KEY = "T(ma.talenthub.shared.tenant.TenantContext).require()";

    @Bean
    CacheManager cacheManager(RedisConnectionFactory redis, JsonMapper json) {
        var offers = new JacksonJsonRedisSerializer<List<OfferView>>(json,
                json.getTypeFactory().constructCollectionType(List.class, OfferView.class));
        return RedisCacheManager.builder(redis)
                // La durée borne le retard des cas rares : clôture à minuit, Redis coupé au moment d'un changement.
                .withCacheConfiguration(NAME, RedisCacheConfiguration.defaultCacheConfig()
                        .entryTtl(Duration.ofMinutes(1))
                        .serializeValuesWith(SerializationPair.fromSerializer(offers)))
                .disableCreateOnMissingCache()
                .build();
    }

    @Override
    public CacheErrorHandler errorHandler() {
        return new LoggingCacheErrorHandler();
    }

    /** Oublie la liste une fois le changement enregistré, pas avant : on remettrait l'ancienne en mémoire. */
    @Component
    static class Eviction {

        @TransactionalEventListener
        @CacheEvict(cacheNames = NAME, key = "#changed.companyId()")
        public void on(OpenOffersChanged changed) {
            // L'annotation fait tout le travail.
        }
    }
}
