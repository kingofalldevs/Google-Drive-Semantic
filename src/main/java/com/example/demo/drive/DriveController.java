package com.example.demo.drive;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;

@RestController
@RequestMapping("/api/rag/drive")
@ConditionalOnProperty(name = "drive.enabled", havingValue = "true")
public class DriveController {

    private final DriveIngestionService ingestionService;
    private final String rootFolderId;

    public DriveController(
            DriveIngestionService ingestionService,
            @Value("${drive.root-folder-id:}") String rootFolderId) {
        this.ingestionService = ingestionService;
        this.rootFolderId = rootFolderId;
    }

    public record IngestRequest(String folderId, Boolean recursive) {
    }

    public record DriveInfo(String rootFolderId) {
    }

    @GetMapping("/info")
    public DriveInfo info() {
        return new DriveInfo(rootFolderId == null || rootFolderId.isBlank() ? null : rootFolderId);
    }

    @PostMapping("/ingest")
    public IngestResult ingest(@RequestBody(required = false) IngestRequest request) throws IOException {
        String folderId = request == null ? null : DriveFolderId.normalize(request.folderId());
        if (folderId == null || folderId.isBlank()) {
            folderId = DriveFolderId.normalize(rootFolderId);
        }
        if (folderId == null || folderId.isBlank()) {
            throw new IllegalArgumentException(
                    "folderId is required (pass one in the request body or set drive.root-folder-id)");
        }
        boolean recursive = request == null || request.recursive() == null || request.recursive();
        return ingestionService.ingestFolder(folderId, recursive);
    }
}
