package com.assistant.model.dto.question;

import java.util.UUID;

/**
 * A chunk found by hybrid search. {@code distance} is the cosine distance to the question
 * (null if vector search didn't return it); {@code keywordMatch} is true if keyword search did.
 */
public record SearchHit(UUID chunkId, UUID documentId, String fileName, Integer pageNumber, String content,
                        double score, Double distance, boolean keywordMatch) {
}
