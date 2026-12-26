package com.smart.product.controller.admin.response;

public record ImageUploadResponse(
        String objectKey,
        String url,
        String originalFilename,
        Long size,
        String contentType
) {
}
