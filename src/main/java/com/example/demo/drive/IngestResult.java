package com.example.demo.drive;

import java.util.List;

/**
 * Summary of a Drive folder ingestion run.
 */
public record IngestResult(int indexedFiles, int chunks, List<SkippedFile> skipped) {
}
