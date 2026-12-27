package com.smart.product.service;

import com.smart.common.exception.GlobalExceptionHandler;
import com.smart.common.test.IntegrationTest;
import com.smart.common.test.TestResources;
import com.smart.product.controller.admin.ImageAdminController;
import com.smart.product.support.ObjectStorageFixture;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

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

    private static final byte[] PNG = Base64.getDecoder().decode(
            "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNk+A8AAQUBAScY42YAAAAASUVORK5CYII="
    );

    private static ObjectStorageFixture storage;
    private static MockMvc mockMvc;

    @BeforeAll
    static void setUpStorage() {
        Assumptions.assumeTrue(
                TestResources.storageEnabled(),
                "Start the shared MinIO container with STORAGE_ENABLED=true, or use TEST_RESOURCE_MODE=testcontainers"
        );
        storage = TestResources.manage(new ObjectStorageFixture());
        storage.initialize();
        mockMvc = MockMvcBuilders
                .standaloneSetup(new ImageAdminController(storage.storageService()))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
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
        String imageUrl = storage.endpoint() + "/" + storage.bucket() + "/" + objectKey;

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
