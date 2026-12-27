package com.smart.product.service;

import com.smart.common.exception.BusinessException;
import com.smart.product.controller.admin.response.ImageUploadResponse;
import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.CreateBucketRequest;
import software.amazon.awssdk.services.s3.model.HeadBucketRequest;
import software.amazon.awssdk.services.s3.model.NoSuchBucketException;
import software.amazon.awssdk.services.s3.model.PutBucketPolicyRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;

import javax.imageio.ImageIO;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

@Service
public class ObjectStorageService {

    private static final long MAX_IMAGE_SIZE = 5L * 1024 * 1024;

    private final S3Client s3Client;
    private final String bucket;
    private final String publicBaseUrl;
    private final boolean enabled;

    public ObjectStorageService(
            S3Client s3Client,
            @Value("${storage.bucket}") String bucket,
            @Value("${storage.public-base-url}") String publicBaseUrl,
            @Value("${storage.enabled}") boolean enabled
    ) {
        this.s3Client = s3Client;
        this.bucket = bucket;
        this.publicBaseUrl = publicBaseUrl.replaceAll("/+$", "");
        this.enabled = enabled;
    }

    @PostConstruct
    public void initializeBucket() {
        if (!enabled) {
            return;
        }
        try {
            s3Client.headBucket(HeadBucketRequest.builder().bucket(bucket).build());
        } catch (NoSuchBucketException exception) {
            s3Client.createBucket(CreateBucketRequest.builder().bucket(bucket).build());
        }
        String policy = """
                {
                  "Version": "2012-10-17",
                  "Statement": [{
                    "Sid": "PublicReadGetObject",
                    "Effect": "Allow",
                    "Principal": "*",
                    "Action": ["s3:GetObject"],
                    "Resource": ["arn:aws:s3:::%s/*"]
                  }]
                }
                """.formatted(bucket);
        s3Client.putBucketPolicy(PutBucketPolicyRequest.builder().bucket(bucket).policy(policy).build());
    }

    public ImageUploadResponse uploadImage(MultipartFile file, Long spuId) {
        if (!enabled) {
            throw new BusinessException("IMAGE_STORAGE_DISABLED", "图片存储未启用", HttpStatus.SERVICE_UNAVAILABLE);
        }
        if (file.isEmpty()) {
            throw new BusinessException("IMAGE_EMPTY", "请选择要上传的图片", HttpStatus.BAD_REQUEST);
        }
        if (file.getSize() > MAX_IMAGE_SIZE) {
            throw new BusinessException("IMAGE_TOO_LARGE", "图片大小不能超过5MB", HttpStatus.PAYLOAD_TOO_LARGE);
        }

        byte[] content;
        try {
            content = file.getBytes();
        } catch (IOException exception) {
            throw new BusinessException("IMAGE_READ_FAILED", "图片读取失败", HttpStatus.BAD_REQUEST);
        }
        ValidatedImage image = validateImage(content);
        String objectKey = "products/" + (spuId == null ? "draft" : spuId) + "/" + UUID.randomUUID() + "." + image.extension();
        PutObjectRequest request = PutObjectRequest.builder()
                .bucket(bucket)
                .key(objectKey)
                .contentType(image.contentType())
                .contentLength((long) content.length)
                .build();
        try {
            s3Client.putObject(request, RequestBody.fromBytes(content));
        } catch (SdkException exception) {
            throw new BusinessException("IMAGE_STORAGE_UNAVAILABLE", "图片存储暂时不可用", HttpStatus.SERVICE_UNAVAILABLE);
        }
        return new ImageUploadResponse(
                objectKey,
                publicBaseUrl + "/" + objectKey,
                file.getOriginalFilename(),
                file.getSize(),
                image.contentType()
        );
    }

    private ValidatedImage validateImage(byte[] content) {
        if (content.length >= 16
                && "RIFF".equals(new String(content, 0, 4, StandardCharsets.US_ASCII))
                && "WEBP".equals(new String(content, 8, 4, StandardCharsets.US_ASCII))) {
            String format = new String(content, 12, 4, StandardCharsets.US_ASCII);
            if (format.equals("VP8 ") || format.equals("VP8L") || format.equals("VP8X")) {
                return new ValidatedImage("webp", "image/webp");
            }
        }
        try {
            if (ImageIO.read(new ByteArrayInputStream(content)) == null) {
                throw new BusinessException("IMAGE_FORMAT_INVALID", "仅支持 JPG、PNG、WebP 图片", HttpStatus.BAD_REQUEST);
            }
        } catch (IOException exception) {
            throw new BusinessException("IMAGE_FORMAT_INVALID", "仅支持 JPG、PNG、WebP 图片", HttpStatus.BAD_REQUEST);
        }
        if (content.length >= 8
                && content[0] == (byte) 0x89
                && content[1] == 0x50
                && content[2] == 0x4E
                && content[3] == 0x47) {
            return new ValidatedImage("png", "image/png");
        }
        if (content.length >= 3
                && content[0] == (byte) 0xFF
                && content[1] == (byte) 0xD8
                && content[2] == (byte) 0xFF) {
            return new ValidatedImage("jpg", "image/jpeg");
        }
        throw new BusinessException("IMAGE_FORMAT_INVALID", "仅支持 JPG、PNG、WebP 图片", HttpStatus.BAD_REQUEST);
    }

    private record ValidatedImage(String extension, String contentType) {
    }
}
