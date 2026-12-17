package com.example.demo.drive;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.Set;

/**
 * Extracts plain text from supported Drive file types. Unsupported types
 * (images, video, archives, ...) return {@link Optional#empty()}.
 */
@Component
@ConditionalOnProperty(name = "drive.enabled", havingValue = "true")
public class TextExtractor {

    private static final Set<String> PLAIN_TEXT_MIME_TYPES = Set.of(
            "text/plain",
            "text/markdown",
            "text/csv",
            "application/json");

    private final DriveClient driveClient;

    public TextExtractor(DriveClient driveClient) {
        this.driveClient = driveClient;
    }

    public Optional<String> extract(DriveFile file) throws IOException {
        String mimeType = file.mimeType() == null ? "" : file.mimeType();

        String text;
        return switch (mimeType) {
            case DriveClient.GOOGLE_DOC_MIME_TYPE ->
                    Optional.ofNullable(clean(driveClient.exportText(file.id(), "text/plain")));
            case DriveClient.GOOGLE_SHEET_MIME_TYPE ->
                    Optional.ofNullable(clean(driveClient.exportText(file.id(), "text/csv")));
            case DriveClient.GOOGLE_SLIDES_MIME_TYPE ->
                    Optional.ofNullable(clean(driveClient.exportText(file.id(), "text/plain")));
            case "application/pdf" ->
                    Optional.ofNullable(clean(pdfText(driveClient.download(file.id()))));
            default -> PLAIN_TEXT_MIME_TYPES.contains(mimeType)
                    ? Optional.ofNullable(clean(new String(driveClient.download(file.id()), StandardCharsets.UTF_8)))
                    : Optional.empty();
        };
    }

    private static String pdfText(byte[] bytes) throws IOException {
        try (PDDocument document = Loader.loadPDF(bytes)) {
            return new PDFTextStripper().getText(document);
        }
    }

    private static String clean(String text) {
        if (text == null) {
            return null;
        }
        String cleaned = text.strip();
        return cleaned.isEmpty() ? null : cleaned;
    }
}
