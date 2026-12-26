package com.smart.product.controller.admin;

import com.smart.common.api.ApiResponse;
import com.smart.product.controller.admin.response.ImageUploadResponse;
import com.smart.product.service.ObjectStorageService;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/admin/files/images")
public class ImageAdminController {

    private final ObjectStorageService objectStorageService;

    public ImageAdminController(ObjectStorageService objectStorageService) {
        this.objectStorageService = objectStorageService;
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ApiResponse<ImageUploadResponse> upload(
            @RequestPart("file") MultipartFile file,
            @RequestParam(required = false) Long spuId
    ) {
        return ApiResponse.success(objectStorageService.uploadImage(file, spuId));
    }
}
