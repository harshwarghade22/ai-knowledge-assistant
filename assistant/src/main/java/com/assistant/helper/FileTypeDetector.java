package com.assistant.helper;

import com.assistant.common.enums.FileType;
import org.springframework.stereotype.Component;

import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.CharsetDecoder;
import java.nio.charset.CoderResult;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Optional;

/**
 * Decides a file's type from its bytes, not from its name or the browser's Content-Type,
 * both of which the uploader controls.
 * <ul>
 *   <li>PDF: the "%PDF-" signature appears in the first 1 KB.</li>
 *   <li>Markdown: named .md or .markdown, and the content is valid UTF-8 text with no NUL bytes.
 *       Markdown has no signature, so the extension is needed to tell it from other text.</li>
 * </ul>
 */
@Component
public class FileTypeDetector {

    /** How many leading bytes callers should pass in. */
    public static final int SAMPLE_SIZE = 8 * 1024;

    private static final byte[] PDF_SIGNATURE = "%PDF-".getBytes(StandardCharsets.US_ASCII);
    private static final int PDF_SIGNATURE_WINDOW = 1024;

    public Optional<FileType> detect(byte[] sample, String fileName) {
        if (startsWithinWindow(sample, PDF_SIGNATURE, PDF_SIGNATURE_WINDOW)) {
            return Optional.of(FileType.PDF);
        }
        if (hasMarkdownExtension(fileName) && isUtf8Text(sample)) {
            return Optional.of(FileType.MARKDOWN);
        }
        return Optional.empty();
    }

    private static boolean startsWithinWindow(byte[] data, byte[] signature, int window) {
        int last = Math.min(data.length - signature.length, window - signature.length);
        for (int start = 0; start <= last; start++) {
            boolean match = true;
            for (int i = 0; i < signature.length; i++) {
                if (data[start + i] != signature[i]) {
                    match = false;
                    break;
                }
            }
            if (match) {
                return true;
            }
        }
        return false;
    }

    private static boolean hasMarkdownExtension(String fileName) {
        if (fileName == null) {
            return false;
        }
        String lower = fileName.toLowerCase(Locale.ROOT);
        return lower.endsWith(".md") || lower.endsWith(".markdown");
    }

    private static boolean isUtf8Text(byte[] sample) {
        for (byte b : sample) {
            if (b == 0) {
                return false;
            }
        }
        CharsetDecoder decoder = StandardCharsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT);
        // endOfInput=false: a multi-byte character cut off at the end of the sample is not an error
        CoderResult result = decoder.decode(ByteBuffer.wrap(sample), CharBuffer.allocate(sample.length), false);
        return !result.isError();
    }
}
