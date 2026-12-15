package com.assistant.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.unit.DataSize;

/** Upload rules, bound from {@code app.documents.*}. */
@Getter
@Setter
@ConfigurationProperties(prefix = "app.documents")
public class DocumentProperties {

    /** Largest file accepted. Keep spring.servlet.multipart.max-file-size at or above this. */
    private DataSize maxFileSize = DataSize.ofMegabytes(25);

    /** Largest page size the list endpoint allows. */
    private int maxPageSize = 100;
}
