package com.smart.product.service;

import com.smart.common.exception.GlobalExceptionHandler;
import com.smart.common.test.IntegrationTest;
import com.smart.product.config.ObjectStorageConfiguration;
import com.smart.product.controller.admin.ImageAdminController;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.containers.MinIOContainer;
import org.testcontainers.utility.DockerImageName;
import software.amazon.awssdk.services.s3.S3Client;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
class ObjectStorageIntegrationTest {

    private static final String BUCKET = "smart-product-images-test";
    private static final byte[] PNG = Base64.getDecoder().decode(
            "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNk+A8AAQUBAScY42YAAAAASUVORK5CYII="
    );

    @Container
    private static final MinIOContainer MINIO = new MinIOContainer(DockerImageName.parse(
            "cgr.dev/chainguard/minio@sha256:c993248207127cc1e7d551822093bfc1c23b11b23fa27dea9b97544de95571b7"
    ).asCompatibleSubstituteFor("minio/minio"))
            .withUserName("test_admin")
            .withPassword("Test@123456")
            .withLabel("com.smart.test-resource", "integration");

    private static S3Client s3Client;
    private static MockMvc mockMvc;

    @BeforeAll
    static void setUpStorage() {
        s3Client = new ObjectStorageConfiguration().s3Client(
                MINIO.getS3URL(), MINIO.getUserName(), MINIO.getPassword()
        );
        ObjectStorageService storageService = new ObjectStorageService(
                s3Client, BUCKET, MINIO.getS3URL() + "/" + BUCKET
        );
        storageService.initializeBucket();
        mockMvc = MockMvcBuilders
                .standaloneSetup(new ImageAdminController(storageService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @AfterAll
    static void closeStorage() {
        s3Client.close();
    }

    @Test
    void shouldUploadThroughEndpointAndReadPublicImage() throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "pixel.png", "image/png", PNG);

        MvcResult result = mockMvc.perform(multipart("/api/admin/files/images").file(file).param("spuId", "42"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("SUCCESS"))
                .andExpect(jsonPath("$.data.contentType").value("image/png"))
                .andReturn();
        String response = result.getResponse().getContentAsString();
        String objectKey = new com.fasterxml.jackson.databind.ObjectMapper()
                .readTree(response)
                .path("data")
                .path("objectKey")
                .asText();
        String imageUrl = MINIO.getS3URL() + "/" + BUCKET + "/" + objectKey;

        HttpResponse<byte[]> publicResponse = HttpClient.newHttpClient().send(
                HttpRequest.newBuilder(URI.create(imageUrl)).GET().build(),
                HttpResponse.BodyHandlers.ofByteArray()
        );
        assertEquals(200, publicResponse.statusCode());
        assertArrayEquals(PNG, publicResponse.body());
        assertTrue(objectKey.startsWith("products/42/"));
    }

    @Test
    void shouldRejectInvalidAndOversizedImages() throws Exception {
        MockMultipartFile invalid = new MockMultipartFile(
                "file", "fake.png", "image/png", "not an image".getBytes()
        );
        mockMvc.perform(multipart("/api/admin/files/images").file(invalid))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("IMAGE_FORMAT_INVALID"));

        MockMultipartFile oversized = new MockMultipartFile(
                "file", "large.png", "image/png", new byte[5 * 1024 * 1024 + 1]
        );
        mockMvc.perform(multipart("/api/admin/files/images").file(oversized))
                .andExpect(status().isPayloadTooLarge())
                .andExpect(jsonPath("$.code").value("IMAGE_TOO_LARGE"));
    }
}
