package ma.talenthub.shared.storage;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("talenthub.storage")
public record StorageProperties(String endpoint, String region, String bucket, String accessKey, String secretKey) {
}
