package com.assistant.service;

import com.assistant.IntegrationTest;
import com.assistant.common.enums.DocumentStatus;
import com.assistant.config.FakeEmbeddingConfig;
import com.assistant.listener.IngestionFailureRecoverer;
import com.assistant.model.Document;
import com.assistant.model.dto.document.IngestionMessage;
import com.assistant.repository.DocumentRepository;
import com.assistant.scheduler.StuckDocumentRequeuer;
import com.jayway.jsonpath.JsonPath;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Calls the ingestion service directly; the RabbitMQ listener isn't active in tests. */
class IngestionServiceTests extends IntegrationTest {

    @Autowired
    private IngestionService ingestionService;

    @Autowired
    private IngestionFailureRecoverer failureRecoverer;

    @Autowired
    private StuckDocumentRequeuer stuckDocumentRequeuer;

    @Autowired
    private DocumentRepository documentRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void pdfIsSplitIntoChunksWithPageNumbersEmbeddingsAndKeywords() throws Exception {
        UUID id = uploadDocument(pdf("policy.pdf",
                "Travel reimbursement requests must be filed within 30 days.",
                "Laptops are replaced every three years."));

        ingestionService.ingest(id);

        assertThat(document(id).getStatus()).isEqualTo(DocumentStatus.READY);
        assertThat(jdbcTemplate.queryForList(
                "SELECT page_number FROM document_chunks WHERE document_id = ? ORDER BY chunk_index", Integer.class, id))
                .containsExactly(1, 2);
        assertThat(jdbcTemplate.queryForList(
                "SELECT vector_dims(embedding) FROM document_chunks WHERE document_id = ?", Integer.class, id))
                .containsOnly(FakeEmbeddingConfig.DIMENSIONS);
        assertThat(jdbcTemplate.queryForList("""
                        SELECT page_number FROM document_chunks
                        WHERE document_id = ? AND content_tsv @@ plainto_tsquery('english', 'reimbursements')""",
                Integer.class, id))
                .as("keyword search finds the page, matching word stems").containsExactly(1);
    }

    @Test
    void markdownIsIngestedWithoutPageNumbers() throws Exception {
        UUID id = uploadDocument(markdown("runbook.md", "# Runbook\n\nRestart the worker with `make restart`.\n"));

        ingestionService.ingest(id);

        assertThat(document(id).getStatus()).isEqualTo(DocumentStatus.READY);
        assertThat(jdbcTemplate.queryForList(
                "SELECT page_number FROM document_chunks WHERE document_id = ?", Integer.class, id))
                .hasSize(1).containsOnlyNulls();
    }

    @Test
    void redeliveredMessageReplacesChunksInsteadOfDuplicatingThem() throws Exception {
        UUID id = uploadDocument(pdf("handbook.pdf", "Page one text.", "Page two text.", "Page three text."));
        ingestionService.ingest(id);
        List<String> firstRun = chunkIds(id);

        // A worker crashed mid-way and RabbitMQ redelivered the message
        jdbcTemplate.update("UPDATE documents SET status = 'PROCESSING' WHERE id = ?", id);
        ingestionService.ingest(id);

        assertThat(document(id).getStatus()).isEqualTo(DocumentStatus.READY);
        assertThat(chunkIds(id)).hasSameSizeAs(firstRun).doesNotContainAnyElementsOf(firstRun);
    }

    @Test
    void readyDocumentIsSkipped() throws Exception {
        UUID id = uploadDocument(markdown("faq.md", "# FAQ\n\nAsk in the team channel.\n"));
        ingestionService.ingest(id);
        List<String> chunks = chunkIds(id);

        ingestionService.ingest(id);

        assertThat(chunkIds(id)).isEqualTo(chunks);
    }

    @Test
    void pdfWithoutTextIsMarkedFailed() throws Exception {
        UUID id = uploadDocument(pdf("scan.pdf", ""));

        ingestionService.ingest(id);

        Document document = document(id);
        assertThat(document.getStatus()).isEqualTo(DocumentStatus.FAILED);
        assertThat(document.getFailureReason()).contains("No text found");
        assertThat(chunkIds(id)).isEmpty();
    }

    @Test
    void unreadablePdfThrowsSoTheMessageIsRetried() throws Exception {
        byte[] corrupt = "%PDF-1.7\nthis is not really a pdf".getBytes(StandardCharsets.US_ASCII);
        UUID id = uploadDocument(new MockMultipartFile("file", "broken.pdf", "application/pdf", corrupt));

        assertThatThrownBy(() -> ingestionService.ingest(id)).isInstanceOf(RuntimeException.class);
        assertThat(document(id).getStatus()).isEqualTo(DocumentStatus.PROCESSING);
    }

    @Test
    void afterRetriesTheDocumentIsMarkedFailedAndTheMessageDeadLettered() throws Exception {
        UUID id = uploadDocument(markdown("notes.md", "# Notes\n\nSomething to embed.\n"));
        Message message = rabbitTemplate.getMessageConverter()
                .toMessage(new IngestionMessage(id, document(id).getWorkspaceId()), new MessageProperties());

        assertThatThrownBy(() -> failureRecoverer.recover(message, new IllegalStateException("Ollama is down")))
                .isInstanceOf(AmqpRejectAndDontRequeueException.class);

        Document document = document(id);
        assertThat(document.getStatus()).isEqualTo(DocumentStatus.FAILED);
        assertThat(document.getFailureReason()).contains("Ollama is down");
    }

    @Test
    void documentDeletedBeforeIngestionIsIgnored() {
        assertThatCode(() -> ingestionService.ingest(UUID.randomUUID())).doesNotThrowAnyException();
    }

    @Test
    void documentStuckInQueuedIsSentAgain() throws Exception {
        UUID id = uploadDocument(markdown("stuck.md", "# Stuck\n\nRabbitMQ was down at upload.\n"));
        assertThat(queuedMessageFor(id.toString())).as("message from the upload").isTrue();
        jdbcTemplate.update("UPDATE documents SET updated_at = ? WHERE id = ?",
                Timestamp.from(Instant.now().minus(1, ChronoUnit.HOURS)), id);

        stuckDocumentRequeuer.requeueStuckDocuments();

        assertThat(queuedMessageFor(id.toString())).as("message sent again").isTrue();
        assertThat(document(id).getUpdatedAt()).isAfter(Instant.now().minus(1, ChronoUnit.MINUTES));
    }

    // ---------- helpers ----------

    /** Uploads into a fresh workspace and returns the new document's ID. */
    private UUID uploadDocument(MockMultipartFile file) throws Exception {
        String admin = newUserBearer(uniqueEmail());
        String body = upload(admin, createWorkspace(admin), file)
                .andExpect(status().isAccepted())
                .andReturn().getResponse().getContentAsString();
        return UUID.fromString(JsonPath.read(body, "$.id"));
    }

    private Document document(UUID id) {
        return documentRepository.findById(id).orElseThrow();
    }

    private List<String> chunkIds(UUID documentId) {
        return jdbcTemplate.queryForList(
                "SELECT id::text FROM document_chunks WHERE document_id = ? ORDER BY chunk_index", String.class, documentId);
    }

    /** A real PDF with one page per text; an empty text gives a blank page. */
    private static MockMultipartFile pdf(String name, String... pageTexts) throws IOException {
        try (PDDocument pdf = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PDType1Font font = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
            for (String text : pageTexts) {
                PDPage page = new PDPage();
                pdf.addPage(page);
                if (!text.isEmpty()) {
                    try (PDPageContentStream content = new PDPageContentStream(pdf, page)) {
                        content.beginText();
                        content.setFont(font, 12);
                        content.newLineAtOffset(50, 700);
                        content.showText(text);
                        content.endText();
                    }
                }
            }
            pdf.save(out);
            return new MockMultipartFile("file", name, "application/pdf", out.toByteArray());
        }
    }
}
