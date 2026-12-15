package com.assistant.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** Object storage settings, bound from {@code storage.*}. */
@Getter
@Setter
@ConfigurationProperties(prefix = "storage")
public class StorageProperties {

    /** S3 API endpoint. Set for SeaweedFS/MinIO; leave blank to use real AWS S3. */
    private String endpoint;

    private String bucket = "assistant-documents";

    private String region = "ap-south-1";

    /**
     * Static keys for local S3-compatible storage. Leave both blank on AWS, where the
     * default credential chain picks up the service's IAM role (including web identity tokens).
     */
    private String accessKey;

    private String secretKey;

    /** Create the bucket at startup if it is missing. On for local storage, off on AWS. */
    private boolean createBucket = true;
}
