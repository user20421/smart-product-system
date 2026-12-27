package com.smart.common.test;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.testcontainers.elasticsearch.ElasticsearchContainer;
import org.testcontainers.utility.DockerImageName;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicBoolean;

public final class ElasticsearchTestResource implements AutoCloseable {

    private static final String INDEX_PREFIX = "products-it-";
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();
    private static final AtomicBoolean STALE_CLEANED = new AtomicBoolean();

    private final ElasticsearchContainer container;
    private final HttpClient httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    private final String uri;
    private final String indexName;

    ElasticsearchTestResource(String runId, boolean isolated) {
        indexName = INDEX_PREFIX + runId;
        if (isolated) {
            container = new ElasticsearchContainer(
                    DockerImageName.parse("docker.elastic.co/elasticsearch/elasticsearch:8.19.26")
            )
                    .withEnv("discovery.type", "single-node")
                    .withEnv("xpack.security.enabled", "false")
                    .withEnv("ES_JAVA_OPTS", "-Xms512m -Xmx512m")
                    .withLabel("com.smart.test-resource", "integration");
            container.start();
            uri = "http://" + container.getHttpHostAddress();
        } else {
            container = null;
            uri = TestResources.config("TEST_ELASTICSEARCH_URI", TestResources.config("ELASTICSEARCH_URI", "http://127.0.0.1:9200"))
                    .replaceAll("/+$", "");
            try {
                cleanupStaleResources();
            } catch (Exception exception) {
                throw new IllegalStateException("Cannot clean stale Elasticsearch test indices", exception);
            }
        }
    }

    public String uri() {
        return uri;
    }

    public String indexName() {
        return indexName;
    }

    @Override
    public void close() throws Exception {
        if (container != null) {
            container.close();
        } else {
            deleteIndex(indexName);
        }
    }

    private void cleanupStaleResources() throws Exception {
        if (!STALE_CLEANED.compareAndSet(false, true)) {
            return;
        }
        try {
            JsonNode indices = OBJECT_MAPPER.readTree(request("GET", "/_cat/indices/" + INDEX_PREFIX + "*?format=json&h=index"));
            for (JsonNode index : indices) {
                String name = index.path("index").asText();
                if (name.startsWith(INDEX_PREFIX)
                        && TestResources.isStaleRunId(name.substring(INDEX_PREFIX.length()))) {
                    deleteIndex(name);
                }
            }
        } catch (Exception exception) {
            STALE_CLEANED.set(false);
            throw exception;
        }
    }

    private void deleteIndex(String name) throws Exception {
        HttpResponse<String> response = httpClient.send(
                HttpRequest.newBuilder(URI.create(uri + "/" + name)).timeout(Duration.ofSeconds(10)).DELETE().build(),
                HttpResponse.BodyHandlers.ofString()
        );
        if (response.statusCode() != 404 && (response.statusCode() < 200 || response.statusCode() >= 300)) {
            throw new IllegalStateException("Cannot delete Elasticsearch test index: " + response.body());
        }
    }

    private String request(String method, String path) throws Exception {
        HttpResponse<String> response = httpClient.send(
                HttpRequest.newBuilder(URI.create(uri + path)).timeout(Duration.ofSeconds(10)).method(method, HttpRequest.BodyPublishers.noBody()).build(),
                HttpResponse.BodyHandlers.ofString()
        );
        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            throw new IllegalStateException("Elasticsearch test request failed: " + response.body());
        }
        return response.body();
    }
}
