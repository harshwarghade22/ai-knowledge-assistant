package com.assistant.helper;

import com.assistant.common.enums.FileType;
import com.assistant.model.dto.document.TextChunk;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.ai.document.Document;
import org.springframework.ai.transformer.splitter.TokenTextSplitter;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Extracts a file's text and splits it into chunks of about 500 tokens, keeping PDF page numbers. */
@Component
public class DocumentChunker {

    private static final String PAGE = "page";

    // shortcut: no overlap between chunks (TokenTextSplitter has none); add overlap if answers miss text cut at chunk edges
    private final TokenTextSplitter splitter = TokenTextSplitter.builder().withChunkSize(500).build();

    public List<TextChunk> chunk(byte[] content, String contentType) {
        List<Document> pieces = splitter.apply(FileType.PDF.getContentType().equals(contentType)
                ? pdfPages(content)
                : markdown(content));

        List<TextChunk> chunks = new ArrayList<>(pieces.size());
        for (Document piece : pieces) {
            chunks.add(new TextChunk(chunks.size(), (Integer) piece.getMetadata().get(PAGE), piece.getText()));
        }
        return chunks;
    }

    /** One Spring AI document per page that has text, so every chunk stays within a single page. */
    private static List<Document> pdfPages(byte[] content) {
        try (PDDocument pdf = Loader.loadPDF(content)) {
            PDFTextStripper stripper = new PDFTextStripper();
            List<Document> pages = new ArrayList<>();
            for (int page = 1; page <= pdf.getNumberOfPages(); page++) {
                stripper.setStartPage(page);
                stripper.setEndPage(page);
                String text = stripper.getText(pdf).strip();
                if (!text.isEmpty()) {
                    pages.add(new Document(text, Map.of(PAGE, page)));
                }
            }
            return pages;
        } catch (IOException ex) {
            throw new UncheckedIOException("Could not read PDF", ex);
        }
    }

    private static List<Document> markdown(byte[] content) {
        String text = new String(content, StandardCharsets.UTF_8).strip();
        return text.isEmpty() ? List.of() : List.of(new Document(text));
    }
}
