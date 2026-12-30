package com.smart.product.service;

public interface StorageBackend {

    void initialize(String bucket);

    void putObject(String bucket, String objectKey, byte[] content, String contentType);
}
