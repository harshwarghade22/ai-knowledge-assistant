package com.assistant.model.dto.document;

/** One piece of a document's text, ready to embed. {@code pageNumber} is null for Markdown. */
public record TextChunk(int index, Integer pageNumber, String content) {
}
