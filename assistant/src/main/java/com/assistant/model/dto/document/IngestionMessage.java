package com.assistant.model.dto.document;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.UUID;

/** The queue message. It carries only IDs, never the file; the worker reads the file from storage. */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class IngestionMessage {

    private UUID documentId;
    private UUID workspaceId;
}
