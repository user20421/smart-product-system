package com.smart.product.support;

import com.smart.common.test.TestResources;
import com.smart.product.config.ObjectStorageConfiguration;
import com.smart.product.service.ObjectStorageService;
import org.testcontainers.containers.MinIOContainer;
import org.testcontainers.utility.DockerImageName;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.Delete;
import software.amazon.awssdk.services.s3.model.DeleteBucketRequest;
import software.amazon.awssdk.services.s3.model.DeleteObjectsRequest;
import software.amazon.awssdk.services.s3.model.ListObjectsV2Request;
import software.amazon.awssdk.services.s3.model.ListObjectsV2Response;
import software.amazon.awssdk.services.s3.model.NoSuchBucketException;
import software.amazon.awssdk.services.s3.model.ObjectIdentifier;

import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

public final class ObjectStorageFixture implements AutoCloseable {

    private static final String BUCKET_PREFIX = "smart-product-it-";
    private static final AtomicBoolean STALE_CLEANED = new AtomicBoolean();

    private final MinIOContainer container;
    private final S3Client s3Client;
    private final ObjectStorageService storageService;
    private final String endpoint;
    private final String bucket;

    public ObjectStorageFixture() {
        bucket = BUCKET_PREFIX + TestResources.bucketRunId();
        if (TestResources.useTestcontainers()) {
            container = new MinIOContainer(DockerImageName.parse(
                    "cgr.dev/chainguard/minio@sha256:c993248207127cc1e7d551822093bfc1c23b11b23fa27dea9b97544de95571b7"
            ).asCompatibleSubstituteFor("minio/minio"))
                    .withUserName("test_admin")
                    .withPassword("Test@123456")
                    .withLabel("com.smart.test-resource", "integration");
            container.start();
            endpoint = container.getS3URL();
            s3Client = new ObjectStorageConfiguration().s3Client(
                    endpoint, container.getUserName(), container.getPassword()
            );
        } else {
            container = null;
            endpoint = setting("TEST_STORAGE_ENDPOINT", setting("STORAGE_ENDPOINT", "http://127.0.0.1:9000"));
            s3Client = new ObjectStorageConfiguration().s3Client(
                    endpoint,
                    setting("TEST_STORAGE_ACCESS_KEY", setting("STORAGE_ACCESS_KEY", "minio_admin")),
                    setting("TEST_STORAGE_SECRET_KEY", setting("STORAGE_SECRET_KEY", "Minio@123456"))
            );
        }
        storageService = new ObjectStorageService(s3Client, bucket, endpoint + "/" + bucket, true);
    }

    public void initialize() {
        if (container == null) {
            cleanupStaleBuckets();
        }
        storageService.initializeBucket();
    }

    public ObjectStorageService storageService() {
        return storageService;
    }

    public String endpoint() {
        return endpoint;
    }

    public String bucket() {
        return bucket;
    }

    @Override
    public void close() {
        try {
            emptyAndDelete(bucket);
        } finally {
            s3Client.close();
            if (container != null) {
                container.close();
            }
        }
    }

    private void cleanupStaleBuckets() {
        if (!STALE_CLEANED.compareAndSet(false, true)) {
            return;
        }
        try {
            s3Client.listBuckets().buckets().stream()
                    .filter(candidate -> candidate.name().startsWith(BUCKET_PREFIX))
                    .filter(candidate -> TestResources.isStaleRunId(candidate.name().substring(BUCKET_PREFIX.length())))
                    .forEach(candidate -> emptyAndDelete(candidate.name()));
        } catch (RuntimeException exception) {
            STALE_CLEANED.set(false);
            throw exception;
        }
    }

    private void emptyAndDelete(String bucketName) {
        try {
            ListObjectsV2Request request = ListObjectsV2Request.builder().bucket(bucketName).build();
            for (ListObjectsV2Response page : s3Client.listObjectsV2Paginator(request)) {
                List<ObjectIdentifier> objects = page.contents().stream()
                        .map(object -> ObjectIdentifier.builder().key(object.key()).build())
                        .toList();
                if (!objects.isEmpty()) {
                    s3Client.deleteObjects(DeleteObjectsRequest.builder()
                            .bucket(bucketName)
                            .delete(Delete.builder().objects(objects).build())
                            .build());
                }
            }
            s3Client.deleteBucket(DeleteBucketRequest.builder().bucket(bucketName).build());
        } catch (NoSuchBucketException ignored) {
        }
    }

    private static String setting(String name, String defaultValue) {
        String value = System.getProperty(name);
        if (value == null || value.isBlank()) {
            value = System.getenv(name);
        }
        return value == null || value.isBlank() ? defaultValue : value;
    }
}
