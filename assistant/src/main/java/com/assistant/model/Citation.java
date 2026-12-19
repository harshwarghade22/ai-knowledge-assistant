package com.assistant.model;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.UUID;

/**
 * A source an answer used. {@code rank} is its position in the search results, which is also the
 * [n] marker the answer text uses for it.
 */
@Embeddable
@Getter
@NoArgsConstructor
@AllArgsConstructor
public class Citation {

    @Column(nullable = false)
    private int rank;

    @Column(name = "chunk_id")
    private UUID chunkId;

    @Column(name = "document_id")
    private UUID documentId;

    @Column(name = "file_name", nullable = false)
    private String fileName;

    @Column(name = "page_number")
    private Integer pageNumber;

    @Column(nullable = false, columnDefinition = "text")
    private String snippet;
}
