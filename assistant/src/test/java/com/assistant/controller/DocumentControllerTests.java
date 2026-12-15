package com.assistant.controller;

import com.assistant.IntegrationTest;
import com.assistant.constant.QueueNames;
import com.assistant.service.StorageService;
import com.assistant.repository.DocumentRepository;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.ResultActions;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class DocumentControllerTests extends IntegrationTest {

    @Autowired
    private RabbitTemplate rabbitTemplate;

    @Autowired
    private StorageService storageService;

    @Autowired
    private DocumentRepository documentRepository;

    @Test
    void uploadingPdfStoresItQueuesItAndReturns202() throws Exception {
        String admin = newUserBearer(uniqueEmail());
        String workspaceId = createWorkspace(admin);

        String body = upload(admin, workspaceId, pdf("handbook.pdf"))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.fileName").value("handbook.pdf"))
                .andExpect(jsonPath("$.contentType").value("application/pdf"))
                .andExpect(jsonPath("$.status").value("QUEUED"))
                .andReturn().getResponse().getContentAsString();
        String documentId = JsonPath.read(body, "$.id");

        var document = documentRepository.findById(UUID.fromString(documentId)).orElseThrow();
        assertThat(document.getStorageKey()).startsWith("workspaces/" + workspaceId + "/documents/" + documentId + "/");
        assertThat(storageService.exists(document.getStorageKey())).isTrue();
        assertThat(queuedMessageFor(documentId)).as("ingestion message").isTrue();
    }

    @Test
    void uploadingMarkdownIsAccepted() throws Exception {
        String admin = newUserBearer(uniqueEmail());
        String workspaceId = createWorkspace(admin);

        upload(admin, workspaceId, markdown("notes.md", "# Runbook\n\nRestart the worker with `make restart`.\n"))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.contentType").value("text/markdown"));
    }

    @Test
    void sameContentUnderNewNameReturnsExistingDocumentWith200() throws Exception {
        String admin = newUserBearer(uniqueEmail());
        String workspaceId = createWorkspace(admin);

        String first = upload(admin, workspaceId, pdf("v1.pdf")).andExpect(status().isAccepted())
                .andReturn().getResponse().getContentAsString();

        upload(admin, workspaceId, pdf("renamed-copy.pdf"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value((String) JsonPath.read(first, "$.id")))
                .andExpect(jsonPath("$.fileName").value("v1.pdf"));
    }

    @Test
    void sameFileInAnotherWorkspaceIsANewDocument() throws Exception {
        String admin = newUserBearer(uniqueEmail());
        String first = createWorkspace(admin);
        String second = createWorkspace(admin);

        upload(admin, first, pdf("shared.pdf")).andExpect(status().isAccepted());
        upload(admin, second, pdf("shared.pdf")).andExpect(status().isAccepted());
    }

    @Test
    void fileTypeIsJudgedByContentNotName() throws Exception {
        String admin = newUserBearer(uniqueEmail());
        String workspaceId = createWorkspace(admin);

        // Text renamed to .pdf
        upload(admin, workspaceId, new MockMultipartFile("file", "fake.pdf", "application/pdf",
                "just some text".getBytes(StandardCharsets.UTF_8)))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.code").value("UNSUPPORTED_FILE_TYPE"));
        // Binary renamed to .md
        upload(admin, workspaceId, new MockMultipartFile("file", "image.md", "text/markdown",
                new byte[]{(byte) 0x89, 'P', 'N', 'G', 0, 0, 0, 13}))
                .andExpect(status().isUnsupportedMediaType());
        // Plain text file
        upload(admin, workspaceId, markdown("notes.txt", "hello"))
                .andExpect(status().isUnsupportedMediaType());
    }

    @Test
    void emptyFileIsRejected() throws Exception {
        String admin = newUserBearer(uniqueEmail());
        String workspaceId = createWorkspace(admin);

        upload(admin, workspaceId, new MockMultipartFile("file", "empty.pdf", "application/pdf", new byte[0]))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("EMPTY_FILE"));
    }

    @Test
    void outsiderCannotUploadListOrRead() throws Exception {
        String admin = newUserBearer(uniqueEmail());
        String outsider = newUserBearer(uniqueEmail());
        String workspaceId = createWorkspace(admin);
        String body = upload(admin, workspaceId, pdf("private.pdf")).andReturn().getResponse().getContentAsString();
        String documentId = JsonPath.read(body, "$.id");

        upload(outsider, workspaceId, pdf("intruder.pdf"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("WORKSPACE_NOT_FOUND"));
        mockMvc.perform(get(documentsUrl(workspaceId)).header(HttpHeaders.AUTHORIZATION, outsider))
                .andExpect(status().isNotFound());
        mockMvc.perform(get(documentsUrl(workspaceId) + "/" + documentId).header(HttpHeaders.AUTHORIZATION, outsider))
                .andExpect(status().isNotFound());
    }

    @Test
    void documentIdFromAnotherWorkspaceIsNotFound() throws Exception {
        String admin = newUserBearer(uniqueEmail());
        String workspaceA = createWorkspace(admin);
        String workspaceB = createWorkspace(admin);
        String body = upload(admin, workspaceA, pdf("a.pdf")).andReturn().getResponse().getContentAsString();
        String documentId = JsonPath.read(body, "$.id");

        mockMvc.perform(get(documentsUrl(workspaceB) + "/" + documentId).header(HttpHeaders.AUTHORIZATION, admin))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("DOCUMENT_NOT_FOUND"));
    }

    @Test
    void listIsPagedNewestFirst() throws Exception {
        String admin = newUserBearer(uniqueEmail());
        String workspaceId = createWorkspace(admin);
        upload(admin, workspaceId, pdf("first.pdf")).andExpect(status().isAccepted());
        upload(admin, workspaceId, markdown("second.md", "# Second")).andExpect(status().isAccepted());

        mockMvc.perform(get(documentsUrl(workspaceId)).param("size", "1").header(HttpHeaders.AUTHORIZATION, admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].fileName").value("second.md"))
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.totalPages").value(2));
    }

    @Test
    void onlyAdminsCanDeleteAndDeleteRemovesTheFile() throws Exception {
        String admin = newUserBearer(uniqueEmail());
        String memberEmail = uniqueEmail();
        String member = newUserBearer(memberEmail);
        String workspaceId = createWorkspace(admin);
        mockMvc.perform(post("/api/workspaces/" + workspaceId + "/members")
                        .header(HttpHeaders.AUTHORIZATION, admin)
                        .contentType("application/json")
                        .content("{\"email\": \"" + memberEmail + "\"}"))
                .andExpect(status().isCreated());

        String body = upload(member, workspaceId, pdf("to-delete.pdf")).andExpect(status().isAccepted())
                .andReturn().getResponse().getContentAsString();
        String documentId = JsonPath.read(body, "$.id");
        String storageKey = documentRepository.findById(UUID.fromString(documentId)).orElseThrow().getStorageKey();
        String documentUrl = documentsUrl(workspaceId) + "/" + documentId;

        mockMvc.perform(delete(documentUrl).header(HttpHeaders.AUTHORIZATION, member))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete(documentUrl).header(HttpHeaders.AUTHORIZATION, admin))
                .andExpect(status().isNoContent());

        mockMvc.perform(get(documentUrl).header(HttpHeaders.AUTHORIZATION, admin))
                .andExpect(status().isNotFound());
        assertThat(storageService.exists(storageKey)).isFalse();
    }

    // ---------- helpers ----------

    private ResultActions upload(String bearer, String workspaceId, MockMultipartFile file) throws Exception {
        return mockMvc.perform(multipart(documentsUrl(workspaceId)).file(file)
                .header(HttpHeaders.AUTHORIZATION, bearer));
    }

    private static String documentsUrl(String workspaceId) {
        return "/api/workspaces/" + workspaceId + "/documents";
    }

    private String createWorkspace(String bearer) throws Exception {
        String body = mockMvc.perform(post("/api/workspaces")
                        .header(HttpHeaders.AUTHORIZATION, bearer)
                        .contentType("application/json")
                        .content("{\"name\": \"Docs team\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.id");
    }

    /** A minimal PDF. Every call returns the same bytes whatever the name, so duplicates can be tested. */
    private static MockMultipartFile pdf(String name) {
        byte[] bytes = "%PDF-1.4\n1 0 obj << /Type /Catalog >> endobj\ntrailer << /Root 1 0 R >>\n%%EOF\n"
                .getBytes(StandardCharsets.US_ASCII);
        return new MockMultipartFile("file", name, "application/pdf", bytes);
    }

    private static MockMultipartFile markdown(String name, String text) {
        return new MockMultipartFile("file", name, "text/markdown", text.getBytes(StandardCharsets.UTF_8));
    }

    /**
     * Drains the ingestion queue looking for this document's message. Other tests' messages are
     * consumed along the way, which is fine because nothing else reads the queue in tests.
     */
    private boolean queuedMessageFor(String documentId) {
        for (int i = 0; i < 200; i++) {
            Message message = rabbitTemplate.receive(QueueNames.INGESTION_QUEUE, 2_000);
            if (message == null) {
                return false;
            }
            String json = new String(message.getBody(), StandardCharsets.UTF_8);
            if (documentId.equals(JsonPath.read(json, "$.documentId"))) {
                return true;
            }
        }
        return false;
    }
}
