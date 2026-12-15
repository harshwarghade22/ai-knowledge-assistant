package com.assistant.service;

import com.assistant.config.StorageProperties;
import com.assistant.exception.ApiException;
import com.assistant.exception.ErrorCode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.NoSuchBucketException;

import java.io.InputStream;

/** Reads and writes original files in object storage. */
@Slf4j
@Service
@RequiredArgsConstructor
public class StorageService {

    private static final int BUCKET_CHECK_ATTEMPTS = 10;
    private static final long BUCKET_CHECK_DELAY_MS = 1_000;

    private final S3Client s3Client;
    private final StorageProperties properties;

    /** Streams the content to storage. The stream must deliver exactly {@code sizeBytes} bytes. */
    public void put(String key, InputStream content, long sizeBytes, String contentType) {
        try {
            s3Client.putObject(req -> req.bucket(properties.getBucket()).key(key).contentType(contentType),
                    RequestBody.fromInputStream(content, sizeBytes));
        } catch (SdkException ex) {
            log.error("Upload to storage failed for key {}", key, ex);
            throw new ApiException(ErrorCode.STORAGE_UNAVAILABLE);
        }
    }

    public InputStream get(String key) {
        try {
            return s3Client.getObject(req -> req.bucket(properties.getBucket()).key(key));
        } catch (SdkException ex) {
            log.error("Download from storage failed for key {}", key, ex);
            throw new ApiException(ErrorCode.STORAGE_UNAVAILABLE);
        }
    }

    /** Deletes the object; deleting a key that doesn't exist is not an error in S3. */
    public void delete(String key) {
        try {
            s3Client.deleteObject(req -> req.bucket(properties.getBucket()).key(key));
        } catch (SdkException ex) {
            log.error("Delete from storage failed for key {}", key, ex);
            throw new ApiException(ErrorCode.STORAGE_UNAVAILABLE);
        }
    }

    public boolean exists(String key) {
        try {
            s3Client.headObject(req -> req.bucket(properties.getBucket()).key(key));
            return true;
        } catch (software.amazon.awssdk.services.s3.model.NoSuchKeyException ex) {
            return false;
        } catch (software.amazon.awssdk.services.s3.model.S3Exception ex) {
            if (ex.statusCode() == 404) {
                return false;
            }
            throw ex;
        }
    }

    /**
     * Creates the bucket for local S3-compatible storage. Retries for a few seconds, because the
     * storage container can still be starting when the app comes up. Never fails startup.
     */
    @EventListener(ApplicationReadyEvent.class)
    public void ensureBucket() {
        if (!properties.isCreateBucket()) {
            return;
        }
        String bucket = properties.getBucket();
        for (int attempt = 1; attempt <= BUCKET_CHECK_ATTEMPTS; attempt++) {
            try {
                s3Client.headBucket(req -> req.bucket(bucket));
                return;
            } catch (NoSuchBucketException ex) {
                createBucket(bucket);
                return;
            } catch (software.amazon.awssdk.services.s3.model.S3Exception ex) {
                if (ex.statusCode() == 404) {
                    createBucket(bucket);
                    return;
                }
                waitBeforeRetry(bucket, attempt, ex);
            } catch (SdkException ex) {
                waitBeforeRetry(bucket, attempt, ex);
            }
        }
        log.warn("Could not reach storage to check bucket {}; uploads will fail until it is available", bucket);
    }

    private void createBucket(String bucket) {
        s3Client.createBucket(req -> req.bucket(bucket));
        log.info("Created storage bucket {}", bucket);
    }

    private static void waitBeforeRetry(String bucket, int attempt, Exception ex) {
        log.debug("Storage not ready for bucket {} (attempt {}): {}", bucket, attempt, ex.getMessage());
        try {
            Thread.sleep(BUCKET_CHECK_DELAY_MS);
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
        }
    }
}
