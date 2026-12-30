package com.smart.product.controller.open;

import com.smart.product.service.LocalStorageBackend;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.util.UriUtils;

import jakarta.servlet.http.HttpServletRequest;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;

@RestController
@ConditionalOnProperty(name = "storage.type", havingValue = "local", matchIfMissing = true)
public class LocalFileController {

    private final LocalStorageBackend storageBackend;
    private final String bucket;

    public LocalFileController(
            LocalStorageBackend storageBackend,
            @org.springframework.beans.factory.annotation.Value("${storage.bucket}") String bucket
    ) {
        this.storageBackend = storageBackend;
        this.bucket = bucket;
    }

    @GetMapping("/api/open/files/**")
    public ResponseEntity<Resource> get(HttpServletRequest request) {
        String objectKey = UriUtils.decode(
                request.getRequestURI().substring("/api/open/files/".length()),
                StandardCharsets.UTF_8
        );
        LocalStorageBackend.StoredFile file = storageBackend.load(bucket, objectKey);
        return ResponseEntity.ok()
                .contentType(file.contentType())
                .contentLength(file.size())
                .cacheControl(CacheControl.maxAge(1, TimeUnit.HOURS).cachePublic())
                .body(new FileSystemResource(file.path()));
    }
}
