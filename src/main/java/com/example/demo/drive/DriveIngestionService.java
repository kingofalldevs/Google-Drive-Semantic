package com.example.demo.drive;

import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Walks a Drive folder tree, extracts text from supported files, chunks it
 * and indexes the chunks into the vector store.
 */
@Service
@ConditionalOnProperty(name = "drive.enabled", havingValue = "true")
public class DriveIngestionService {

    private final DriveClient driveClient;
    private final TextExtractor textExtractor;
    private final Chunker chunker;
    private final VectorStore vectorStore;

    public DriveIngestionService(
            DriveClient driveClient,
            TextExtractor textExtractor,
            Chunker chunker,
            VectorStore vectorStore) {
        this.driveClient = driveClient;
        this.textExtractor = textExtractor;
        this.chunker = chunker;
        this.vectorStore = vectorStore;
    }

    public IngestResult ingestFolder(String folderId, boolean recursive) throws IOException {
        List<DriveFile> files = collectFiles(folderId, recursive);
        List<Document> documents = new ArrayList<>();
        List<SkippedFile> skipped = new ArrayList<>();
        int indexedFiles = 0;

        for (DriveFile file : files) {
            if (file.isFolder()) {
                continue;
            }
            try {
                Optional<String> text = textExtractor.extract(file);
                if (text == null || text.isEmpty()) {
                    skipped.add(new SkippedFile(file.id(), file.name(), SkippedFile.UNSUPPORTED_MIME));
                    continue;
                }
                List<String> pieces = chunker.chunk(text.get());
                if (pieces.isEmpty()) {
                    skipped.add(new SkippedFile(file.id(), file.name(), SkippedFile.EMPTY_TEXT));
                    continue;
                }
                documents.addAll(toDocuments(file, pieces));
                indexedFiles++;
            } catch (Exception e) {
                skipped.add(new SkippedFile(file.id(), file.name(), SkippedFile.ERROR + ": " + e.getMessage()));
            }
        }

        for (int i = 0; i < documents.size(); i += 32) {
            vectorStore.add(documents.subList(i, Math.min(i + 32, documents.size())));
        }

        return new IngestResult(indexedFiles, documents.size(), skipped);
    }

    private List<DriveFile> collectFiles(String rootFolderId, boolean recursive) throws IOException {
        List<DriveFile> files = new ArrayList<>();
        Set<String> visitedFolders = new HashSet<>();
        Deque<String> queue = new ArrayDeque<>();
        queue.add(rootFolderId);

        while (!queue.isEmpty()) {
            String folderId = queue.poll();
            if (!visitedFolders.add(folderId)) {
                continue;
            }
            for (DriveFile child : driveClient.listChildren(folderId)) {
                files.add(child);
                if (recursive && child.isFolder()) {
                    queue.add(child.id());
                }
            }
        }
        return files;
    }

    private static List<Document> toDocuments(DriveFile file, List<String> pieces) {
        List<Document> documents = new ArrayList<>(pieces.size());
        for (int i = 0; i < pieces.size(); i++) {
            Map<String, Object> metadata = new HashMap<>();
            metadata.put("source", "google-drive");
            metadata.put("fileId", file.id());
            metadata.put("fileName", file.name() == null ? "" : file.name());
            metadata.put("mimeType", file.mimeType() == null ? "" : file.mimeType());
            metadata.put("webViewLink", file.webViewLink() == null ? "" : file.webViewLink());
            metadata.put("modifiedTime", file.modifiedTime() == null ? "" : file.modifiedTime());
            metadata.put("chunkIndex", i);
            metadata.put("chunkCount", pieces.size());

            String id = UUID.nameUUIDFromBytes(
                    (file.id() + ":" + i).getBytes(StandardCharsets.UTF_8)).toString();
            documents.add(new Document(id, pieces.get(i), metadata));
        }
        return documents;
    }
}
