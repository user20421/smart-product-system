package com.smart.product.service;

import com.smart.common.exception.BusinessException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

@Component
@ConditionalOnProperty(name = "storage.type", havingValue = "local", matchIfMissing = true)
public class LocalStorageBackend implements StorageBackend {

    private final Path rootDirectory;

    public LocalStorageBackend(@Value("${storage.local-directory}") String rootDirectory) {
        this.rootDirectory = Path.of(rootDirectory).toAbsolutePath().normalize();
    }

    @Override
    public void initialize(String bucket) {
        try {
            Files.createDirectories(rootDirectory.resolve(bucket));
        } catch (IOException | InvalidPathException exception) {
            throw new BusinessException("IMAGE_STORAGE_UNAVAILABLE", "本地图片目录初始化失败", HttpStatus.SERVICE_UNAVAILABLE);
        }
    }

    @Override
    public void putObject(String bucket, String objectKey, byte[] content, String contentType) {
        Path target = resolve(bucket, objectKey);
        try {
            Files.createDirectories(target.getParent());
            Files.write(target, content, StandardOpenOption.CREATE_NEW);
        } catch (IOException exception) {
            throw new BusinessException("IMAGE_STORAGE_UNAVAILABLE", "图片保存失败", HttpStatus.SERVICE_UNAVAILABLE);
        }
    }

    public StoredFile load(String bucket, String objectKey) {
        Path path = resolve(bucket, objectKey);
        if (!Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)) {
            throw new BusinessException("IMAGE_NOT_FOUND", "图片不存在", HttpStatus.NOT_FOUND);
        }
        try {
            String contentType = Files.probeContentType(path);
            return new StoredFile(
                    path,
                    contentType == null ? MediaType.APPLICATION_OCTET_STREAM : MediaType.parseMediaType(contentType),
                    Files.size(path)
            );
        } catch (IOException exception) {
            throw new BusinessException("IMAGE_READ_FAILED", "图片读取失败", HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    private Path resolve(String bucket, String objectKey) {
        try {
            Path bucketRoot = rootDirectory.resolve(bucket).normalize();
            Path target = bucketRoot.resolve(objectKey).normalize();
            if (!target.startsWith(bucketRoot)) {
                throw new BusinessException("IMAGE_PATH_INVALID", "图片路径不合法", HttpStatus.BAD_REQUEST);
            }
            return target;
        } catch (InvalidPathException exception) {
            throw new BusinessException("IMAGE_PATH_INVALID", "图片路径不合法", HttpStatus.BAD_REQUEST);
        }
    }

    public record StoredFile(Path path, MediaType contentType, long size) {
    }
}
