package com.smart.product.service;

import com.smart.common.exception.BusinessException;
import com.smart.common.exception.GlobalExceptionHandler;
import com.smart.product.controller.admin.response.ImageUploadResponse;
import com.smart.product.controller.open.LocalFileController;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class LocalStorageBackendTest {

    private static final byte[] PNG = Base64.getDecoder().decode(
            "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNk+A8AAQUBAScY42YAAAAASUVORK5CYII="
    );

    @TempDir
    private Path directory;

    private LocalStorageBackend backend;
    private ObjectStorageService storageService;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        backend = new LocalStorageBackend(directory.toString());
        storageService = new ObjectStorageService(backend, "smart-product-images", "/api/open/files", true);
        storageService.initializeBucket();
        mockMvc = MockMvcBuilders
                .standaloneSetup(new LocalFileController(backend, "smart-product-images"))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void shouldUploadReadAndRetainImageAfterRestart() throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "pixel.png", "image/png", PNG);
        ImageUploadResponse response = storageService.uploadImage(file, 42L);

        assertTrue(response.url().startsWith("/api/open/files/products/42/"));
        assertTrue(Files.exists(directory.resolve("smart-product-images").resolve(response.objectKey())));
        LocalStorageBackend restarted = new LocalStorageBackend(directory.toString());
        assertArrayEquals(PNG, Files.readAllBytes(restarted.load("smart-product-images", response.objectKey()).path()));
        mockMvc.perform(get(response.url()))
                .andExpect(status().isOk())
                .andExpect(content().contentType("image/png"))
                .andExpect(content().bytes(PNG));
    }

    @Test
    void shouldRejectMissingImageAndPathTraversal() throws Exception {
        mockMvc.perform(get("/api/open/files/products/missing.png"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("IMAGE_NOT_FOUND"));
        BusinessException exception = assertThrows(
                BusinessException.class, () -> backend.load("smart-product-images", "../secret.txt")
        );
        assertEquals("IMAGE_PATH_INVALID", exception.getCode());
        assertEquals(HttpStatus.BAD_REQUEST, exception.getStatus());
    }
}
