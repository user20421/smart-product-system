package com.smart.product.service;

import com.smart.common.exception.BusinessException;
import com.smart.product.controller.admin.response.ImageUploadResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.web.MockMultipartFile;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;

import java.util.Base64;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

class ObjectStorageServiceTest {

    private static final byte[] PNG = Base64.getDecoder().decode(
            "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNk+A8AAQUBAScY42YAAAAASUVORK5CYII="
    );

    private S3Client s3Client;
    private ObjectStorageService service;

    @BeforeEach
    void setUp() {
        s3Client = mock(S3Client.class);
        service = new ObjectStorageService(
                s3Client, "smart-product-images", "http://localhost:9000/smart-product-images/", true
        );
    }

    @Test
    void shouldNotUseStorageWhenDisabled() {
        ObjectStorageService disabledService = new ObjectStorageService(
                s3Client, "smart-product-images", "http://localhost:9000/smart-product-images", false
        );
        disabledService.initializeBucket();
        MockMultipartFile file = new MockMultipartFile("file", "pixel.png", "image/png", PNG);

        BusinessException exception = assertThrows(
                BusinessException.class, () -> disabledService.uploadImage(file, null)
        );

        assertEquals("IMAGE_STORAGE_DISABLED", exception.getCode());
        verifyNoInteractions(s3Client);
    }

    @Test
    void shouldUploadValidatedPngToObjectStorage() {
        MockMultipartFile file = new MockMultipartFile("file", "pixel.png", "image/png", PNG);

        ImageUploadResponse response = service.uploadImage(file, 42L);

        ArgumentCaptor<PutObjectRequest> captor = ArgumentCaptor.forClass(PutObjectRequest.class);
        verify(s3Client).putObject(captor.capture(), any(RequestBody.class));
        assertEquals("smart-product-images", captor.getValue().bucket());
        assertEquals("image/png", captor.getValue().contentType());
        assertTrue(captor.getValue().key().startsWith("products/42/"));
        assertEquals("http://localhost:9000/smart-product-images/" + response.objectKey(), response.url());
    }

    @Test
    void shouldRejectNonImageContent() {
        MockMultipartFile file = new MockMultipartFile("file", "fake.png", "image/png", "not an image".getBytes());

        BusinessException exception = assertThrows(BusinessException.class, () -> service.uploadImage(file, null));

        assertEquals("IMAGE_FORMAT_INVALID", exception.getCode());
        verifyNoInteractions(s3Client);
    }

    @Test
    void shouldRejectOversizedImage() {
        MockMultipartFile file = new MockMultipartFile("file", "large.png", "image/png", new byte[5 * 1024 * 1024 + 1]);

        BusinessException exception = assertThrows(BusinessException.class, () -> service.uploadImage(file, null));

        assertEquals("IMAGE_TOO_LARGE", exception.getCode());
        verifyNoInteractions(s3Client);
    }
}
