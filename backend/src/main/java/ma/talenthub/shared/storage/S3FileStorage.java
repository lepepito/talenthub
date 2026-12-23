package ma.talenthub.shared.storage;

import java.net.URI;
import ma.talenthub.shared.crypto.SecretKeys;
import ma.talenthub.shared.tenant.TenantContext;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.checksums.RequestChecksumCalculation;
import software.amazon.awssdk.core.checksums.ResponseChecksumValidation;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.http.urlconnection.UrlConnectionHttpClient;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.BucketAlreadyOwnedByYouException;
import software.amazon.awssdk.services.s3.model.NoSuchBucketException;

@Component
class S3FileStorage implements FileStorage {

    private final S3Client s3;
    private final String bucket;
    private final FileCipher cipher;

    S3FileStorage(StorageProperties properties, SecretKeys keys) {
        this.s3 = S3Client.builder()
                .endpointOverride(URI.create(properties.endpoint()))
                .region(Region.of(properties.region()))
                .credentialsProvider(StaticCredentialsProvider.create(
                        AwsBasicCredentials.create(properties.accessKey(), properties.secretKey())))
                .httpClientBuilder(UrlConnectionHttpClient.builder())
                .forcePathStyle(true)
                // Les stockages compatibles S3 ne gèrent pas tous les sommes de contrôle récentes d'AWS.
                .requestChecksumCalculation(RequestChecksumCalculation.WHEN_REQUIRED)
                .responseChecksumValidation(ResponseChecksumValidation.WHEN_REQUIRED)
                .build();
        this.bucket = properties.bucket();
        this.cipher = new FileCipher(keys.storage());
    }

    @Override
    public void put(String key, byte[] content) {
        requireOwnKey(key);
        byte[] sealed = cipher.encrypt(content, key);
        try {
            upload(key, sealed);
        } catch (NoSuchBucketException e) {
            createBucket();
            upload(key, sealed);
        }
    }

    @Override
    public byte[] get(String key) {
        requireOwnKey(key);
        byte[] sealed = s3.getObjectAsBytes(request -> request.bucket(bucket).key(key)).asByteArray();
        return cipher.decrypt(sealed, key);
    }

    @Override
    public void delete(String key) {
        requireOwnKey(key);
        s3.deleteObject(request -> request.bucket(bucket).key(key));
    }

    private void upload(String key, byte[] sealed) {
        s3.putObject(request -> request.bucket(bucket).key(key).contentType("application/octet-stream"),
                RequestBody.fromBytes(sealed));
    }

    private void createBucket() {
        try {
            s3.createBucket(request -> request.bucket(bucket));
        } catch (BucketAlreadyOwnedByYouException ignored) {
            // Créé entre-temps par une autre instance.
        }
    }

    private static void requireOwnKey(String key) {
        String prefix = "tenants/" + TenantContext.require() + "/";
        if (!key.startsWith(prefix)) {
            throw new IllegalStateException("Accès au fichier d'une autre entreprise refusé : " + key);
        }
    }
}
