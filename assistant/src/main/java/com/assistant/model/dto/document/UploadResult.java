package com.assistant.model.dto.document;

import lombok.AllArgsConstructor;
import lombok.Getter;

/** What an upload produced: the document, and whether it was already in the workspace. */
@Getter
@AllArgsConstructor
public class UploadResult {

    private DocumentResponse document;
    private boolean duplicate;
}
