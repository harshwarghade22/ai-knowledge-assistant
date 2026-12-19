package com.assistant.model.dto.question;

import com.assistant.model.Citation;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.UUID;

/** {@code number} is the [n] marker used in the answer text. */
@Getter
@NoArgsConstructor
@AllArgsConstructor
public class CitationResponse {

    private int number;
    private UUID documentId;
    private String fileName;
    private Integer pageNumber;
    private String snippet;

    public static CitationResponse from(Citation citation) {
        return new CitationResponse(citation.getRank(), citation.getDocumentId(), citation.getFileName(),
                citation.getPageNumber(), citation.getSnippet());
    }
}
